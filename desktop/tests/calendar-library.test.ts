/** @vitest-environment jsdom */
import { beforeEach, afterEach, describe, expect, it, vi } from 'vitest';
import { IDBFactory } from 'fake-indexeddb';
import { calendarEvents } from '../src/desktop/ical';

const invoke = vi.hoisted(() => vi.fn());
vi.mock('@tauri-apps/api/core', () => ({ invoke }));
const sourceText = (name: string) =>
  [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'BEGIN:VEVENT',
    'UID:one',
    'DTSTART:20260301T080000Z',
    'SUMMARY:' + name,
    'END:VEVENT',
    'END:VCALENDAR',
  ].join('\r\n');
class ParseWorker {
  onmessage?: (event: { data: unknown }) => void;
  postMessage(data: { text: string }) {
    queueMicrotask(() => {
      try {
        this.onmessage?.({ data: { result: calendarEvents(data.text).size } });
      } catch (e) {
        this.onmessage?.({ data: { error: String(e) } });
      }
    });
  }
  terminate() {}
}
beforeEach(() => {
  vi.resetModules();
  invoke.mockReset();
  vi.stubGlobal('indexedDB', new IDBFactory());
  vi.stubGlobal('Worker', ParseWorker);
  vi.stubGlobal('__TAURI_INTERNALS__', {});
});
afterEach(() => vi.unstubAllGlobals());
describe('calendar subscription snapshots', () => {
  it('retains the last valid snapshot across invalid refreshes and replaces the same source on success', async () => {
    const lib = await import('../src/desktop/calendar-library');
    invoke.mockResolvedValueOnce(sourceText('first'));
    await lib.importCalendar('webcal://example.org/team.ics', true);
    const [original] = await lib.calendarSources();
    expect(original.url).toBe('https://example.org/team.ics');
    invoke.mockResolvedValueOnce('invalid');
    await expect(lib.syncCalendar(original)).rejects.toThrow();
    const [failed] = await lib.calendarSources();
    expect(failed.hash).toBe(original.hash);
    expect(failed.error).toBeTruthy();
    invoke.mockResolvedValueOnce(sourceText('updated'));
    await lib.syncCalendar(failed);
    const next = await lib.calendarSources();
    expect(next).toHaveLength(1);
    expect(next[0].id).toBe(original.id);
    expect(next[0].text).toContain('updated');
    expect(next[0].error).toBe('');
  });
  it('syncs on demand with automatic sync turned off', async () => {
    const lib = await import('../src/desktop/calendar-library');
    invoke.mockResolvedValueOnce(sourceText('first'));
    await lib.importCalendar('https://example.org/team.ics');
    const [source] = await lib.calendarSources();
    expect(source.sync).toBe(false);
    invoke.mockResolvedValueOnce(sourceText('second'));
    await lib.syncCalendar(source);
    const [updated] = await lib.calendarSources();
    expect(updated.text).toContain('second');
    expect(updated.sync).toBe(false);
  });
  it.each(['disable', 'delete'])('discards a stale download after %s', async (action) => {
    const lib = await import('../src/desktop/calendar-library');
    invoke.mockResolvedValueOnce(sourceText('saved'));
    await lib.importCalendar('https://example.org/team.ics', true);
    const [original] = await lib.calendarSources();
    let complete!: (v: string) => void;
    invoke.mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          complete = resolve;
        }),
    );
    const sync = lib.syncCalendar(original);
    await lib.editCalendar(original.id, action === 'delete' ? null : { enabled: false });
    complete(sourceText('stale'));
    await sync;
    const result = await lib.calendarSources();
    if (action === 'delete') expect(result).toEqual([]);
    else expect(result[0]).toMatchObject({ hash: original.hash, enabled: false });
  });
});
