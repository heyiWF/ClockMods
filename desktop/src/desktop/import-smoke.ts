import { invoke } from '@tauri-apps/api/core';
import {
  calendarSources,
  importCalendar,
  editCalendar,
  calendarRows,
  loadCalendarMonth,
} from './calendar-library';
import { importFont, deleteFont, refreshFonts } from './font-library';
import {
  requestLocalFonts,
  localFontId,
  loadLocalFont,
  localFontAlias,
  prepareLocalFont,
  readLocalFont,
} from '../core/local-fonts';
import { prefs } from '../core/prefs';
import { openImportManager } from './import-managers';
import { schedulesFor, saveSchedule, removeSchedule } from '../core/schedule-store';

// Assemble a collection from two bundled SFNTs with file-relative table offsets.
function testCollection(faces: ArrayBuffer[]): ArrayBuffer {
  let offset = 12 + 4 * faces.length;
  const starts = faces.map((face) => {
    const start = offset;
    offset += Math.ceil(face.byteLength / 4) * 4;
    return start;
  });
  const out = new Uint8Array(offset),
    view = new DataView(out.buffer);
  view.setUint32(0, 0x74746366);
  view.setUint32(4, 0x10000);
  view.setUint32(8, faces.length);
  for (const [index, face] of faces.entries()) {
    const start = starts[index];
    view.setUint32(12 + index * 4, start);
    out.set(new Uint8Array(face), start);
    for (let i = 0; i < view.getUint16(start + 4); i++) {
      const address = start + 12 + i * 16 + 8;
      view.setUint32(address, start + view.getUint32(address));
    }
  }
  return out.buffer;
}
export async function checkImports(checks: string[]) {
  const require = (condition: unknown, message: string) => {
    if (!condition) throw Error(message);
  };
  const saved = localStorage.getItem('clockmods.smoke.system-font');
  if (saved) {
    const face = readLocalFont(saved);
    require(face, 'Previously selected system font missing');
    await loadLocalFont(saved);
    require(Array.from(document.fonts).some(
      (f) => f.family === localFontAlias(face!) && f.status === 'loaded',
    ), 'System face failed after restart');
    checks.push('restart-system-font');
  }
  const system = await requestLocalFonts();
  require(system.length, 'System font catalog empty');
  const prepared = await prepareLocalFont(
    localFontId(system.find((f) => f.family === 'Arial') ?? system[0]),
  );
  require(readLocalFont(prepared)?.verified, 'Native font metadata missing');
  localStorage.setItem('clockmods.smoke.system-font', prepared);
  checks.push('system-font-enumeration');
  const url = new URL('../assets/fonts/Inter-Variable.ttf', import.meta.url);
  const file = new File([await (await fetch(url)).blob()], 'Test Inter.ttf');
  const library = await importFont(file);
  const imported = library.find((f) => f.name === encodeURIComponent(file.name))!;
  require(imported, 'Font import missing');
  const face = imported.faces[0],
    id = localFontId(face);
  require(face.min < face.max && face.languages?.includes('en'), 'Font axes or coverage missing');
  let duplicate = false;
  try {
    await importFont(new File([file], 'renamed.ttf'));
  } catch (e) {
    duplicate = String(e).includes('duplicate');
  }
  require(duplicate, 'Renamed duplicate accepted');
  await loadLocalFont(id);
  require(Array.from(document.fonts).some(
    (f) => f.family === localFontAlias(face) && f.status === 'loaded',
  ), 'Imported font did not render');
  prefs.setFontFamily(id, 'classic');
  await refreshFonts();
  require(prefs.getFontFamily('classic') === id, 'Saved font lost');
  await deleteFont(imported.id);
  require(prefs.getFontFamily('classic') === 'system', 'Deleted font still selected');
  checks.push('font-import-variable-duplicate-render-delete');
  const faces = await Promise.all(
    [
      new URL('../assets/fonts/Lato-Regular.ttf', import.meta.url),
      new URL('../assets/fonts/Lato-Bold.ttf', import.meta.url),
    ].map(async (url) => (await fetch(url)).arrayBuffer()),
  );
  const collection = (await importFont(new File([testCollection(faces)], 'Test.ttc'))).find(
    (f) => f.name === 'Test.ttc',
  )!;
  require(collection?.faces.length === 2 &&
    collection.faces[0].weight !== collection.faces[1].weight, 'Collection lost a face');
  const black = await (
    await fetch(new URL('../assets/fonts/Lato-Black.ttf', import.meta.url))
  ).blob();
  const single = (await importFont(new File([black], 'Black.ttf'))).find(
    (f) => f.name === 'Black.ttf',
  )!;
  const bold = localFontId(collection.faces[1]);
  prefs.setFontFamily(bold, 'classic');
  await loadLocalFont(bold);
  await deleteFont(collection.id);
  require(readLocalFont(prefs.getFontFamily('classic'))?.file ===
    single.id, 'Remaining family weight was not selected');
  await deleteFont(single.id);
  require(prefs.getFontFamily('classic') ===
    'system', 'Missing fallback after deleting collection family');
  checks.push('collection-multiple-faces-nearest-weight');
  const day = '2033-06-17';
  saveSchedule(day, 'Local appointment', 540);
  const before = schedulesFor(day);
  const text = [
    'BEGIN:VCALENDAR',
    'VERSION:2.0',
    'BEGIN:VEVENT',
    'UID:smoke',
    'DTSTART;VALUE=DATE:20330617',
    'SUMMARY:Imported appointment',
    'END:VEVENT',
    'END:VCALENDAR',
  ].join('\r\n');
  const ics = new File([text], 'Test calendar.ics');
  await importCalendar(ics);
  const source = (await calendarSources()).find((s) => s.name === ics.name)!;
  const wait = async () => {
    loadCalendarMonth(day.slice(0, 7));
    for (let i = 0; i < 100 && !calendarRows(day).length; i++)
      await new Promise((resolve) => setTimeout(resolve, 40));
    require(calendarRows(day)[0]?.title ===
      'Imported appointment', 'Calendar worker produced no event');
  };
  await wait();
  await editCalendar(source.id, { enabled: false });
  require(!calendarRows(day).length, 'Disabled event stayed visible');
  await editCalendar(source.id, { enabled: true });
  await wait();
  openImportManager('calendars');
  const dialog = document.querySelector<HTMLDialogElement>('.library-dialog[open]')!;
  dialog.querySelector<HTMLButtonElement>('.library-fab')!.click();
  require(dialog.classList.contains('menu-open'), 'Import actions failed');
  dialog.close();
  await editCalendar(source.id, null);
  require(schedulesFor(day)[0]?.id === before[0].id, 'Manual appointment lost');
  removeSchedule(day, before[0].id);
  checks.push('calendar-worker-import-enable-delete-manual-preserved');
  require((await invoke<unknown[]>('imported_fonts')).length ===
    library.length - 1, 'Font library deletion not persisted');
}
