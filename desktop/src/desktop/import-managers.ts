import { prefs } from '../core/prefs';
import {
  localFontCatalog,
  localFontId,
  localFontAlias,
  cssString,
  loadLocalFont,
  requestLocalFonts,
} from '../core/local-fonts';
import { traditional } from '../core/ui-language';
import { element } from '../ui/controls';
import { materialIcon } from '../ui/material-icons';
import { isDesktop } from './bridge';
import { importFont, refreshFonts, deleteFont } from './font-library';
import { calendarSources, importCalendar, editCalendar, syncCalendar } from './calendar-library';

function label(zh: string, en: string) {
  return prefs.isClockUseEnglish()
    ? en
    : prefs.getClockLanguage() === 'zh-Hant'
      ? traditional(zh)
      : zh;
}
function action(title: string, fn: () => void, icon?: string) {
  const b = element('button', 'm3-button m3-button--tonal', title);
  b.type = 'button';
  b.onclick = fn;
  if (icon) b.prepend(materialIcon(icon));
  return b;
}
function describe(error: unknown) {
  const reason = String(error).replace(/^Error:\s*/, '');
  const messages: Record<string, [string, string]> = {
    duplicate: ['已导入相同的文件或来源', 'Already imported'],
    limit: ['超出文件或日历展开限制', 'File or expansion limit exceeded'],
    invalid: ['无法解析文件', 'Invalid file'],
    empty: ['没有日历事件', 'No events'],
    language: ['字体不支持所需语言', 'No supported language'],
    unsupported: ['不支持的重复规则', 'Unsupported recurrence'],
    network: ['无法下载日历', 'Download failed'],
  };
  return messages[reason] ? label(...messages[reason]) : reason;
}
function confirmDelete(name: string, remove: () => void) {
  const dialog = element('dialog', 'timer-dialog library-confirm');
  dialog.append(
    element('h2', '', label('删除', 'Delete') + ' ' + name + '?'),
    action(label('取消', 'Cancel'), () => dialog.close()),
    action(label('删除', 'Delete'), () => {
      dialog.close();
      remove();
    }),
  );
  dialog.onclose = () => dialog.remove();
  document.body.append(dialog);
  dialog.showModal();
}
export function openImportManager(kind: 'fonts' | 'calendars') {
  const fonts = kind === 'fonts',
    dlg = element('dialog', 'library-dialog'),
    header = element('header', 'settings-header');
  const title = fonts ? label('字体库', 'Font library') : label('日历文件', 'Calendar files');
  dlg.setAttribute('aria-label', title);
  header.append(
    action(label('返回', 'Back'), () => dlg.close(), 'ultimate_ic_arrow_back'),
    element('h2', 'settings-title', title),
  );
  const list = element('div', 'library-list'),
    status = element('p', 'library-status'),
    menu = element('div', 'library-menu');
  status.setAttribute('role', 'status');
  const fab = action('+', () => setOpen(fab.getAttribute('aria-expanded') !== 'true'));
  fab.replaceChildren(element('span', '', '+'));
  fab.className = 'library-fab';
  fab.setAttribute('aria-label', label('导入', 'Import'));
  const setOpen = (open: boolean) => {
    dlg.classList.toggle('menu-open', open);
    fab.setAttribute('aria-expanded', String(open));
    menu.inert = !open;
  };
  let busy = false;
  const run = async (operation: () => Promise<string | void>) => {
    if (busy) return;
    busy = true;
    setOpen(false);
    list.inert = true;
    fab.disabled = true;
    try {
      status.textContent = (await operation()) || '';
      await render();
    } catch (e) {
      status.textContent = describe(e);
    } finally {
      busy = false;
      list.inert = false;
      fab.disabled = false;
    }
  };
  const picker = element('input');
  picker.type = 'file';
  picker.multiple = true;
  picker.hidden = true;
  picker.accept = fonts ? '.ttf,.otf,.ttc,.otc' : '.ics,text/calendar';
  picker.onchange = () => {
    const selected = Array.from(picker.files ?? []);
    picker.value = '';
    void run(async () => {
      const results: string[] = [];
      for (const file of selected) {
        try {
          if (fonts) await importFont(file);
          else await importCalendar(file);
          results.push(file.name + ' · ' + label('已导入', 'Imported'));
        } catch (e) {
          results.push(file.name + ' · ' + describe(e));
        }
      }
      return results.join('\n');
    });
  };
  const pick = action(
    label('从文件导入', 'Import from file'),
    () => {
      setOpen(false);
      picker.click();
    },
    'ultimate_ic_add',
  );
  if (fonts) {
    if (!isDesktop()) pick.disabled = true;
    menu.append(
      action(
        label('读取本机字体', 'Read installed fonts'),
        () =>
          void run(async () => {
            const faces = await requestLocalFonts();
            return label('已载入字体款式', 'Installed faces loaded') + ' · ' + faces.length;
          }),
      ),
      pick,
    );
  } else
    menu.append(
      action(label('从链接导入', 'Import from link'), () => {
        setOpen(false);
        const dialog = element('dialog', 'timer-dialog library-link');
        const input = element('input');
        input.type = 'text';
        input.placeholder = 'https://…';
        input.setAttribute('aria-label', label('日历链接', 'Calendar URL'));
        const toggle = element('label', 'settings-switch'),
          sync = element('input');
        sync.type = 'checkbox';
        toggle.append(sync, label('自动同步', 'Automatic sync'));
        const submit = action(label('导入', 'Import'), () => {
          if (!input.value.trim()) return;
          dialog.close();
          void run(() => importCalendar(input.value, sync.checked));
        });
        dialog.append(
          element('h2', '', label('从链接导入', 'Import from link')),
          input,
          toggle,
          action(label('取消', 'Cancel'), () => dialog.close()),
          submit,
        );
        dialog.onclose = () => dialog.remove();
        document.body.append(dialog);
        dialog.showModal();
        input.focus();
      }),
      pick,
    );
  const render = async () => {
    const fragment = document.createDocumentFragment();
    if (fonts && isDesktop()) {
      const groups = new Map<string, HTMLElement>();
      for (const file of await refreshFonts()) {
        const name = decodeURIComponent(file.name);
        for (const family of new Set(file.faces.map((f) => f.family))) {
          let card = groups.get(family);
          if (!card) {
            card = element('article', 'settings-card');
            card.append(element('h3', '', family));
            groups.set(family, card);
            fragment.append(card);
          }
          for (const face of file.faces.filter((f) => f.family === family)) {
            const sample = element(
              'p',
              'font-sample',
              face.languages?.includes('en') ? 'ClockMods 12:34' : '时钟 12:34',
            );
            sample.style.fontFamily = cssString(localFontAlias(face));
            sample.style.fontWeight = String(face.weight);
            card.append(
              sample,
              element(
                'small',
                '',
                face.style +
                  ' · ' +
                  face.min +
                  (face.max === face.min ? '' : '–' + face.max) +
                  ' · ' +
                  face.languages?.join(' / '),
              ),
            );
            void loadLocalFont(localFontId(face));
          }
          card.append(
            action(name + ' · ' + label('删除', 'Delete'), () =>
              confirmDelete(
                name,
                () =>
                  void run(async () => {
                    await deleteFont(file.id);
                  }),
              ),
            ),
          );
        }
      }
      const installed=localFontCatalog().filter(face=>!face.file);
      if(installed.length){
        const details=element('details','settings-card');
        details.append(element('summary','',label('本机字体','Installed fonts')+' · '+installed.length));
        const families=new Map<string,string[]>();
        for(const face of installed){
          const styles=families.get(face.family)??[];
          styles.push(face.fullName+' · '+face.weight);
          families.set(face.family,styles);
        }
        for(const [family,styles] of [...families].sort(([a],[b])=>a.localeCompare(b))){
          const group=element('details');
          const sample=element('summary','',family);
          sample.style.fontFamily=cssString(family);
          group.append(sample,element('small','',styles.join(' / ')));
          details.append(group);
        }
        fragment.append(details);
      }
    } else if (!fonts) {
      for (const source of await calendarSources()) {
        const card = element('article', 'settings-card');
        card.append(element('h3', '', source.name));
        const toggle = (
          text: string,
          checked: boolean,
          save: (value: boolean) => Promise<void>,
        ) => {
          const row = element('label', 'settings-switch');
          const input = element('input');
          input.type = 'checkbox';
          input.checked = checked;
          input.onchange = () => void run(() => save(input.checked));
          row.append(input, text);
          card.append(row);
        };
        toggle(label('显示日历', 'Show calendar'), source.enabled, (enabled) =>
          editCalendar(source.id, { enabled }),
        );
        if (source.url) {
          toggle(label('自动同步', 'Automatic sync'), source.sync, (sync) =>
            editCalendar(source.id, { sync }),
          );
          if (source.lastSync)
            card.append(
              element(
                'small',
                '',
                label('上次同步', 'Last sync') + ' · ' + new Date(source.lastSync).toLocaleString(),
              ),
            );
          const sync = action(
            label('立即同步', 'Sync now'),
            () => void run(() => syncCalendar(source)),
          );
          sync.disabled = !source.enabled;
          card.append(sync);
        }
        if (source.error) card.append(element('p', 'schedule-error', describe(source.error)));
        card.append(
          action(label('删除来源', 'Delete source'), () =>
            confirmDelete(source.name, () => void run(() => editCalendar(source.id, null))),
          ),
        );
        fragment.append(card);
      }
    }
    if (!fragment.childNodes.length)
      fragment.append(
        element(
          'p',
          'library-empty',
          fonts
            ? label('尚未导入字体', 'No imported fonts')
            : label('尚未导入日历', 'No imported calendars'),
        ),
      );
    list.replaceChildren(fragment);
  };
  menu.classList.add('library-actions');
  setOpen(false);
  dlg.append(header, list, status, picker, menu, fab);
  dlg.addEventListener(
    'click',
    (e) => {
      if (
        dlg.classList.contains('menu-open') &&
        !menu.contains(e.target as Node) &&
        !fab.contains(e.target as Node)
      ) {
        e.preventDefault();
        e.stopPropagation();
        setOpen(false);
      }
    },
    true,
  );
  dlg.addEventListener('cancel', (e) => {
    if (dlg.classList.contains('menu-open')) {
      e.preventDefault();
      setOpen(false);
    }
  });
  dlg.onclose = () => dlg.remove();
  document.body.append(dlg);
  dlg.showModal();
  void render().catch((e) => {
    status.textContent = describe(e);
  });
}
