import { invoke } from '@tauri-apps/api/core';
import { isDesktop } from './bridge';
import { prefs } from '../core/prefs';
import type { MonthRows } from './ical';

export interface CalendarSource {
  id: string;
  name: string;
  url: string;
  enabled: boolean;
  sync: boolean;
  lastSync: number;
  revision: number;
  text: string;
  size: number;
  hash: string;
  error: string;
}
const maxBytes = 8 * 1024 * 1024,
  interval = 6 * 3600000;
let dbPromise: Promise<IDBDatabase> | undefined;
function database() {
  return (dbPromise ??= new Promise<IDBDatabase>((resolve, reject) => {
    const request = indexedDB.open('clockmods.calendar-library', 1);
    request.onupgradeneeded = () => request.result.createObjectStore('sources', { keyPath: 'id' });
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => {
      dbPromise = undefined;
      reject(request.error);
    };
  }));
}
export async function calendarSources(): Promise<CalendarSource[]> {
  const db = await database();
  return new Promise((resolve, reject) => {
    const req = db.transaction('sources').objectStore('sources').getAll();
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}
const cache = new Map<string, MonthRows>();
const pending = new Map<string, Promise<void>>();
let generation = 0;
function invalidate() {
  cache.clear();
  pending.clear();
  generation++;
  window.dispatchEvent(new Event('calendar-library-changed'));
}
async function update(
  action: (sources: CalendarSource[], store: IDBObjectStore) => void,
  refresh = true,
) {
  const db = await database();
  await new Promise<void>((resolve, reject) => {
    const tx = db.transaction('sources', 'readwrite'),
      store = tx.objectStore('sources'),
      all = store.getAll();
    all.onsuccess = () => {
      try {
        action(all.result, store);
      } catch (e) {
        reject(e);
        tx.abort();
      }
    };
    tx.oncomplete = () => resolve();
    tx.onabort = () => reject(tx.error ?? new Error('cancelled'));
  });
  if (refresh) invalidate();
}
function worker<T>(text: string, source = '', month = '', zone = '') {
  return new Promise<T>((resolve, reject) => {
    const job = new Worker(new URL('./calendar-worker.ts', import.meta.url), { type: 'module' });
    const finish = () => {
      clearTimeout(timeout);
      job.terminate();
    };
    const timeout = window.setTimeout(() => {
      finish();
      reject(new Error('limit'));
    }, 20000);
    job.onmessage = ({ data }) => {
      finish();
      if (data.error) reject(new Error(data.error));
      else resolve(data.result);
    };
    job.onerror = (e) => {
      finish();
      reject(new Error(e.message));
    };
    job.postMessage({ text, source, month, zone });
  });
}
export function calendarUrl(input: string) {
  const url = new URL(input.trim().replace(/^webcal:/i, 'https:'));
  if (url.protocol !== 'https:' || url.username || url.password) throw new Error('url');
  url.hash = '';
  return url.href;
}
async function download(url: string) {
  if (isDesktop()) return invoke<string>('calendar_download', { url });
  const r = await fetch(url, { credentials: 'omit', referrerPolicy: 'no-referrer' });
  if (!r.ok || !r.body) throw new Error('network');
  const reader = r.body.getReader(),
    decoder = new TextDecoder('utf-8', { fatal: true });
  let size = 0,
    text = '';
  for (;;) {
    const chunk = await reader.read();
    if (chunk.done) break;
    size += chunk.value.byteLength;
    if (size > maxBytes) {
      await reader.cancel();
      throw new Error('limit');
    }
    text += decoder.decode(chunk.value, { stream: true });
  }
  return text + decoder.decode();
}
async function snapshot(text: string) {
  const bytes = new TextEncoder().encode(text);
  if (bytes.length > maxBytes) throw new Error('limit');
  await worker<number>(text);
  const digest = await crypto.subtle.digest('SHA-256', bytes);
  return {
    text,
    size: bytes.length,
    hash: Array.from(new Uint8Array(digest), (b) => b.toString(16).padStart(2, '0')).join(''),
  };
}
function checkSize(rows: CalendarSource[], size: number, except = '') {
  if (rows.filter((r) => r.id !== except).reduce((sum, r) => sum + r.size, size) > 4 * maxBytes)
    throw new Error('limit');
}
export async function importCalendar(file: File | string, sync = false) {
  const url = typeof file === 'string' ? calendarUrl(file) : '';
  if (typeof file !== 'string' && file.size > maxBytes) throw new Error('limit');
  const data = await snapshot(
    typeof file === 'string'
      ? await download(url)
      : new TextDecoder('utf-8', { fatal: true }).decode(await file.arrayBuffer()),
  );
  const name =
    typeof file === 'string'
      ? new URL(url).pathname.split('/').pop() || new URL(url).hostname
      : file.name;
  await update((rows, store) => {
    if (rows.some((r) => r.hash === data.hash || (!!url && r.url === url)))
      throw new Error('duplicate');
    if (rows.length >= 32) throw new Error('limit');
    checkSize(rows, data.size);
    store.add({
      ...data,
      id: crypto.randomUUID(),
      name,
      url,
      enabled: true,
      sync: !!url && sync,
      lastSync: url ? Date.now() : 0,
      revision: 0,
      error: '',
    });
  });
}
export function editCalendar(
  id: string,
  changes: Partial<Pick<CalendarSource, 'enabled' | 'sync'>> | null,
) {
  return update((rows, store) => {
    const old = rows.find((r) => r.id === id);
    if (!old) return;
    if (changes) store.put({ ...old, ...changes, revision: old.revision + 1 });
    else store.delete(id);
  });
}
const syncing = new Set<string>();
export async function syncCalendar(source: CalendarSource) {
  if (syncing.has(source.id) || !source.enabled || !source.url) return;
  syncing.add(source.id);
  try {
    const data = await snapshot(await download(source.url));
    await update((rows, store) => {
      const old = rows.find((r) => r.id === source.id);
      if (!old || old.revision !== source.revision || !old.enabled) return;
      checkSize(rows, data.size, old.id);
      store.put({ ...old, ...data, lastSync: Date.now(), revision: old.revision + 1, error: '' });
    });
  } catch (error) {
    await update((rows, store) => {
      const old = rows.find((r) => r.id === source.id);
      if (old?.revision === source.revision) store.put({ ...old, error: String(error) });
    }, false);
    throw error;
  } finally {
    syncing.delete(source.id);
  }
}
export function startCalendarSync() {
  const check = async () => {
    for (const s of await calendarSources())
      if (s.sync && s.enabled && Date.now() - s.lastSync >= interval)
        await syncCalendar(s).catch(() => {});
  };
  void check().catch(console.error);
  if (!isDesktop()) window.setInterval(() => void check().catch(console.error), 300000);
  if (isDesktop())
    void import('@tauri-apps/api/event')
      .then(({ listen }) => listen('calendar-sync-check', () => void check().catch(console.error)))
      .catch(console.error);
  window.addEventListener('focus', () => void check().catch(console.error));
}
const keyFor = (month: string) =>
  month + '|' + (prefs.getTimeZoneId() || Intl.DateTimeFormat().resolvedOptions().timeZone);
export function calendarRows(date: string) {
  return cache.get(keyFor(date.slice(0, 7)))?.[date] ?? [];
}
export function loadCalendarMonth(month: string) {
  const key = keyFor(month);
  if (!globalThis.indexedDB || cache.has(key) || pending.has(key)) return;
  const version = generation,
    zone = key.slice(key.indexOf('|') + 1);
  const task = (async () => {
    const rows: MonthRows = {};
    for (const s of await calendarSources())
      if (s.enabled) {
        try {
          const part = await worker<MonthRows>(s.text, s.name, month, zone);
          for (const [date, items] of Object.entries(part)) (rows[date] ??= []).push(...items);
        } catch (error) {
          await update((sources, store) => {
            const old = sources.find((r) => r.id === s.id);
            if (old?.revision === s.revision) store.put({ ...old, error: String(error) });
          }, false);
        }
      }
    if (version !== generation) return;
    if (cache.size >= 12) cache.delete(cache.keys().next().value!);
    cache.set(key, rows);
    if (Object.keys(rows).length)
      window.dispatchEvent(new CustomEvent('calendar-month-loaded', { detail: month }));
  })()
    .catch(console.error)
    .finally(() => {
      if (version === generation) pending.delete(key);
    });
  pending.set(key, task);
}
