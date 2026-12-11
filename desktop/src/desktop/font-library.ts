import { invoke } from '@tauri-apps/api/core';
import type { LocalFace } from '../core/local-fonts';

export interface FontFile {
  id: string;
  name: string;
  size: number;
  faces: LocalFace[];
}
let files: FontFile[] = [];
let ready = false;
export const importedFaces = () => files.flatMap((f) => f.faces);
export const familyFaces = (face: LocalFace) =>
  face.file
    ? importedFaces().filter(
        (f) =>
          f.family.toLowerCase() === face.family.toLowerCase() &&
          !!f.style.match(/italic|oblique/i) === !!face.style.match(/italic|oblique/i),
      )
    : [face];
export function importedFamilyKey(face: LocalFace) {
  return (
    face.family +
    '-' +
    familyFaces(face)
      .map((f) => f.file + '-' + f.index)
      .sort()
      .join('.')
  );
}
export async function refreshFonts(broadcast=true) {
  const next = await invoke<FontFile[]>('imported_fonts');
  const changed =
    ready &&
    (next.length !== files.length || next.some((file, index) => file.id !== files[index]?.id));
  files = next;
  ready = true;
  if (changed) {
    if(broadcast)localStorage.setItem('clockmods.font-library.revision',crypto.randomUUID());
    window.dispatchEvent(new Event('font-library-changed'));
  }
  return files;
}
export function resolveImported(face: LocalFace): LocalFace | null {
  if (!face.file || !ready) return face;
  const same = importedFaces().filter(
    (f) => f.family.toLocaleLowerCase() === face.family.toLocaleLowerCase(),
  );
  return (
    same.find((f) => f.file === face.file && f.index === face.index) ??
    same.sort((a, b) => Math.abs(a.weight - face.weight) - Math.abs(b.weight - face.weight))[0] ??
    null
  );
}
export async function importFont(file: File) {
  if (file.size > 32 * 1024 * 1024) throw new Error('limit');
  const bytes = await file.arrayBuffer();
  const view = new DataView(bytes);
  if (bytes.byteLength < 12) throw new Error('invalid');
  const count = view.getUint32(0) === 0x74746366 ? view.getUint32(8) : 1;
  if (!count || count > 1024) throw new Error('invalid');
  for (let i = 0; i < count; i++)
    await new FontFace('ClockModsImportCheck', collectionFace(bytes, i)).load();
  await invoke('import_font', bytes, { headers: { 'x-font-name': encodeURIComponent(file.name) } });
  return refreshFonts();
}
export async function deleteFont(id: string) {
  await invoke('delete_font', { id });
  return refreshFonts();
}

/** A WebView FontFace needs one SFNT, whereas a TTC directory uses file-relative offsets. */
export function collectionFace(bytes: ArrayBuffer, index: number) {
  const src = new DataView(bytes);
  if (src.getUint32(0) !== 0x74746366) return bytes;
  if (index >= src.getUint32(8)) throw new Error('invalid');
  const base = src.getUint32(12 + index * 4),
    count = src.getUint16(base + 4);
  const header = 12 + count * 16,
    records = Array.from({ length: count }, (_, i) => {
      const p = base + 12 + i * 16;
      return { tag: src.getUint32(p), offset: src.getUint32(p + 8), len: src.getUint32(p + 12) };
    }).filter((r) => r.tag !== 0x44534947);
  let pos = 12 + records.length * 16;
  const length = records.reduce((n, r) => n + Math.ceil(r.len / 4) * 4, pos);
  if (header > bytes.byteLength || length > 64 * 1024 * 1024) throw new Error('invalid');
  const out = new Uint8Array(length),
    view = new DataView(out.buffer);
  view.setUint32(0, src.getUint32(base));
  view.setUint16(4, records.length);
  const power = Math.floor(Math.log2(records.length));
  view.setUint16(6, 16 * 2 ** power);
  view.setUint16(8, power);
  view.setUint16(10, 16 * records.length - 16 * 2 ** power);
  let head = 0;
  records.forEach((r, i) => {
    const p = 12 + i * 16;
    view.setUint32(p, r.tag);
    view.setUint32(p + 8, pos);
    view.setUint32(p + 12, r.len);
    out.set(new Uint8Array(bytes, r.offset, r.len), pos);
    if (r.tag === 0x68656164) {
      head = pos;
      view.setUint32(pos + 8, 0);
    }
    let sum = 0;
    const stop = pos + Math.ceil(r.len / 4) * 4;
    while (pos < stop) {
      sum = (sum + view.getUint32(pos)) >>> 0;
      pos += 4;
    }
    view.setUint32(p + 4, sum);
  });
  if (head) {
    let sum = 0;
    for (let i = 0; i < length; i += 4) sum = (sum + view.getUint32(i)) >>> 0;
    view.setUint32(head + 8, (0xb1b0afba - sum) >>> 0);
  }
  return out.buffer;
}
