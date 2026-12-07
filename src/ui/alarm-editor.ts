import { materialIcon } from './material-icons';
import { t, intlLocale } from '../core/i18n';
import { type Alarm, dayKey, nextDate, nextAlarm, repeatKeys } from '../core/alarm-plan';
import { saveAlarmTone } from '../core/background-store';
import { button, element, field, toolDialog } from './tool-controls';
import { openTimePicker } from './time-picker';

export function alarmTime(minutes: number) {
  return [Math.floor(minutes / 60), minutes % 60].map((n) => String(n).padStart(2, '0')).join(':');
}
export function weekdayName(index: number) {
  return new Intl.DateTimeFormat(intlLocale(), { weekday: 'short' }).format(
    new Date(2024, 0, index + 1),
  );
}
function alarmField(label: string, control: HTMLElement, icon: string) {
  const row = field(label, control);
  row.firstElementChild?.prepend(materialIcon(icon));
  return row;
}

function check(label: string, checked: boolean, change: (v: boolean) => void, icon?: string) {
  const input = element('input');
  input.type = 'checkbox';
  input.checked = checked;
  input.onchange = () => change(input.checked);
  return icon ? alarmField(label, input, icon) : field(label, input);
}
function dateField(label: string, value: string, change: (v: string) => void) {
  const input = element('input');
  input.type = 'date';
  input.required = true;
  input.value = value;
  input.onchange = () => {
    if (input.value) change(input.value);
  };
  return alarmField(t(label), input, 'alarm_ic_calendar');
}
function days(label: string, mask: number, change: (v: number) => void) {
  const group = element('fieldset', 'weekday-picks');
  group.append(element('legend', '', label));
  for (let i = 0; i < 7; i++)
    group.append(
      check(weekdayName(i), !!(mask & (1 << i)), (enabled) => {
        if (enabled) mask |= 1 << i;
        else mask &= ~(1 << i);
        change(mask);
      }),
    );
  return group;
}
function chooseDates(title: string, selected: string[], apply: (dates: string[]) => void) {
  const draft = new Set(selected);
  const month = new Date();
  month.setDate(1);
  const { body } = toolDialog(title, t('apply'), () => apply([...draft].sort()));
  function draw() {
    const move = (delta: number) => {
      month.setMonth(month.getMonth() + delta);
      draw();
    };
    const nav = element('div', 'month-nav');
    const prev = button('', () => move(-1));
    prev.append(materialIcon('alarm_ic_previous'));
    prev.setAttribute('aria-label', t('alarm_previous_month'));
    const next = button('', () => move(1));
    next.append(materialIcon('alarm_ic_next'));
    next.setAttribute('aria-label', t('alarm_next_month'));
    nav.append(
      prev,
      element(
        'strong',
        '',
        month.toLocaleDateString(intlLocale(), { month: 'long', year: 'numeric' }),
      ),
      next,
    );
    const grid = element('div', 'alarm-month');
    for (let i = 0; i < 7; i++) grid.append(element('span', '', weekdayName(i)));
    for (let i = 0; i < (month.getDay() + 6) % 7; i++) grid.append(element('span'));
    const cursor = new Date(month);
    while (cursor.getMonth() === month.getMonth()) {
      const key = dayKey(cursor);
      const b = button(
        String(cursor.getDate()),
        () => {
          if (draft.has(key)) draft.delete(key);
          else draft.add(key);
          draw();
        },
        'day-pick',
      );
      b.classList.toggle('today', key === dayKey(new Date()));
      b.setAttribute('aria-label', key);
      b.setAttribute('aria-pressed', String(draft.has(key)));
      grid.append(b);
      cursor.setDate(cursor.getDate() + 1);
    }
    const chips = element('div', 'date-chips');
    for (const key of [...draft].sort()) {
      const chip = button(key, () => {
        draft.delete(key);
        draw();
      });
      chip.append(materialIcon('widget_config_close'));
      chips.append(chip);
    }
    body.replaceChildren(
      element('p', 'dates-count', t('alarm_date_count', draft.size)),
      nav,
      grid,
      chips,
      button(t('alarm_clear_dates'), () => {
        draft.clear();
        draw();
      }),
    );
  }
  draw();
}

export function editAlarm(
  original: Alarm,
  isNew: boolean,
  now: () => number,
  saveAlarm: (a: Alarm) => void,
  remove: () => void,
) {
  const a = structuredClone(original);
  let toneFile: File | undefined;
  const error = element('p', 'timer-dialog-error');
  const { body, dialog, save, cancel, heading } = toolDialog(
    t(isNew ? 'alarm_add' : 'alarm_edit_title'),
    t('apply'),
    () => {
      for (const input of body.querySelectorAll('input')) if (!input.reportValidity()) return false;
      a.enabled = true;
      a.snoozeAt = 0;
      a.deadline = nextAlarm(a, now());
      if (!a.deadline || (a.repeat === 'alarm_shift' && a.cycle.every((n) => n < 0))) {
        error.textContent = t(
          a.repeat === 'alarm_weekdays' && !a.weekdays ? 'alarm_choose_days' : 'alarm_no_next',
        );
        return false;
      }
      if (toneFile && a.tone === 'file') {
        save.disabled = true;
        void saveAlarmTone(a.id, toneFile)
          .then(() => {
            if (dialog.open) {
              saveAlarm(a);
              dialog.close();
            }
          })
          .catch(() => {
            save.disabled = false;
            error.textContent = t('alarm_ringtone_unavailable');
          });
        return false;
      }
      saveAlarm(a);
    },
  );
  dialog.classList.add('alarm-editor');
  const header = element('header', 'alarm-editor-header');
  cancel.className = 'alarm-editor-back m3-interactive';
  cancel.setAttribute('aria-label', cancel.textContent!);
  cancel.replaceChildren(materialIcon('import_ic_back'));
  header.append(cancel, heading);
  dialog.prepend(header);
  const time = button(
    alarmTime(a.minutes),
    () =>
      openTimePicker(a.minutes, t('alarm_choose_time'), (value) => {
        a.minutes = value;
        time.replaceChildren(alarmTime(value), materialIcon('alarm_ic_edit'));
        if (a.repeat === 'alarm_once') a.once = nextDate(a.minutes, now());
        renderRule();
      }),
    'alarm-editor-time',
  );
  time.append(materialIcon('alarm_ic_edit'));
  const repeat = element('select');
  repeatKeys.forEach((key) => repeat.add(new Option(t(key), key)));
  repeat.value = a.repeat;
  repeat.onchange = () => {
    a.repeat = repeat.value as Alarm['repeat'];
    renderRule();
  };
  const rule = element('div', 'alarm-rule');
  function renderRule() {
    rule.replaceChildren();
    if (a.repeat === 'alarm_once')
      rule.append(
        dateField('alarm_once_date', a.once, (v) => {
          a.once = v;
        }),
      );
    if (a.repeat === 'alarm_weekdays')
      rule.append(
        days(t('alarm_weekdays'), a.weekdays, (v) => {
          a.weekdays = v;
        }),
      );
    if (a.repeat === 'alarm_alternating')
      rule.append(
        dateField('alarm_anchor_week', a.anchor, (v) => {
          a.anchor = v;
        }),
        check(t('alarm_start_big'), a.bigFirst, (v) => {
          a.bigFirst = v;
        }),
        check(t('alarm_rest_mode'), a.rest, (v) => {
          a.rest = v;
        }),
        days(t('alarm_big_days'), a.big, (v) => {
          a.big = v;
        }),
        days(t('alarm_small_days'), a.small, (v) => {
          a.small = v;
        }),
      );
    if (a.repeat === 'alarm_holidays' || a.repeat === 'alarm_workdays')
      rule.append(element('p', 'alarm-note', t('alarm_holiday_coverage')));
    if (a.repeat === 'alarm_shift') {
      const length = element('select');
      for (let n = 2; n <= 62; n++) length.add(new Option(t('alarm_days', n), String(n)));
      length.value = String(a.cycle.length);
      length.onchange = () => {
        const n = Number(length.value);
        while (a.cycle.length < n) a.cycle.push(a.minutes);
        a.cycle.length = n;
        renderRule();
      };
      rule.append(
        dateField('alarm_cycle_start', a.cycleStart, (v) => {
          a.cycleStart = v;
        }),
        alarmField(t('alarm_cycle_length'), length, 'alarm_ic_repeat'),
      );
      a.cycle.forEach((v, i) => {
        const row = element('div', 'shift-day');
        row.append(
          check(t('alarm_cycle_day', i + 1), v >= 0, (on) => {
            a.cycle[i] = on ? a.minutes : -1;
            renderRule();
          }),
        );
        if (v >= 0)
          row.append(
            button(alarmTime(v), () =>
              openTimePicker(v, t('alarm_cycle_day', i + 1), (value) => {
                a.cycle[i] = value;
                renderRule();
              }),
            ),
          );
        else row.append(element('span', '', t('alarm_rest_day')));
        rule.append(row);
      });
    }
  }
  body.append(time, alarmField(t('alarm_repeat'), repeat, 'alarm_ic_repeat'), rule);
  renderRule();
  for (const [key, label] of [
    ['extra', 'alarm_extra_dates'],
    ['excluded', 'alarm_excluded_dates'],
  ] as const) {
    const control = button(t('alarm_date_count', a[key].length), () =>
      chooseDates(t(label), a[key], (dates) => {
        a[key] = dates;
        control.textContent = t('alarm_date_count', dates.length);
      }),
    );
    body.append(alarmField(t(label), control, 'alarm_ic_calendar'));
  }
  const name = element('input');
  name.value = a.label;
  name.oninput = () => {
    a.label = name.value.trim();
  };
  const snooze = element('select');
  for (let n = 1; n <= 60; n++) snooze.add(new Option(t('timer_minutes', n), String(n)));
  snooze.value = String(a.snooze);
  snooze.onchange = () => {
    a.snooze = Number(snooze.value);
  };
  const tone = element('select');
  tone.add(new Option(t('alarm_default_ringtone'), 'default'));
  tone.add(new Option(t('alarm_silent'), 'silent'));
  tone.add(new Option(a.toneName || t('timer_custom'), 'file'));
  tone.value = a.tone;
  const file = element('input');
  file.type = 'file';
  file.accept = 'audio/*';
  file.hidden = a.tone !== 'file';
  file.setAttribute('aria-label', t('alarm_ringtone'));
  file.onchange = () => {
    toneFile = file.files?.[0];
    if (toneFile) a.toneName = toneFile.name;
  };
  tone.onchange = () => {
    a.tone = tone.value;
    file.hidden = a.tone !== 'file';
    file.required = !file.hidden && original.tone !== 'file';
  };
  body.append(
    alarmField(t('alarm_label'), name, 'alarm_ic_label'),
    alarmField(t('alarm_ringtone'), tone, 'alarm_ic_sound'),
    file,
    check(t('alarm_vibrate'), a.vibrate, (v) => {
      a.vibrate = v;
    }, 'alarm_ic_vibrate'),
    alarmField(t('alarm_snooze'), snooze, 'alarm_ic_snooze'),
    error,
  );
  if (!isNew)
    body.append(
      button(
        t('alarm_delete'),
        () => {
          toolDialog(t('alarm_delete_confirm'), t('alarm_delete'), () => {
            remove();
            dialog.close();
          });
        },
        'm3-button m3-button--text danger',
      ),
    );
  body.querySelector('.danger')?.prepend(materialIcon('alarm_ic_delete'));
}
