import { isDesktop, syncAlarm } from '../desktop/bridge';
import { materialIcon } from '../ui/material-icons';
import { t, intlLocale } from '../core/i18n';
import { prefs } from '../core/prefs';
import { newAlarm, nextDate, nextAlarm, type Alarm } from '../core/alarm-plan';
import { timeSource } from '../core/time-source';
import { alarmTime, editAlarm, weekdayName } from '../ui/alarm-editor';
import { alarmControls } from '../ui/alarm-settings';
import { clearAlarmTone, migrateAlarmTone } from '../core/background-store';
import { button, element, readStored, writeStored } from '../ui/tool-controls';
import { arm, remind, dismissReminder, enableReminders } from '../ui/tool-reminders';
import { setAlignedTime } from '../ui/clock-face';
import { toast } from '../ui/toast';
import type { Page } from '../app/router';

const key = 'pro_alarm.alarms_v2';
function now() {
  return isDesktop() ? Date.now() : timeSource.now();
}
function confirmAlarm(delay: number) {
  const total = Math.floor(delay / 60_000);
  const parts = [
    [Math.floor(total / 1440), 'alarm_duration_day'],
    [Math.floor(total / 60) % 24, 'alarm_duration_hour'],
    [total % 60, 'alarm_duration_minute'],
  ] as const;
  const duration = parts
    .filter(([n]) => n > 0)
    .map(([n, label]) => t(label, n))
    .join(' ');
  toast(duration ? t('alarm_set_in', duration) : t('alarm_within_minute'), 'alarm-confirmation');
}
export class AlarmPage implements Page {
  readonly name = 'alarm';
  readonly immersive = false;
  private alarms: Alarm[];
  private list = element('div', 'alarm-list');
  private add = button('', () => this.edit(newAlarm(now()), true), 'm3-button alarm-add');

  constructor(root: HTMLElement) {
    const saved = readStored<Alarm[] | null>(key, null);
    this.alarms = saved ?? [];
    if (!saved && readStored<boolean | null>('pro_alarm.enabled', null) !== null) {
      const a = newAlarm(now());
      a.minutes = readStored('pro_alarm.hour', 7) * 60 + readStored('pro_alarm.minute', 30);
      a.repeat = 'alarm_weekdays';
      a.weekdays = 127;
      a.enabled = readStored('pro_alarm.enabled', false);
      a.deadline = nextAlarm(a, now());
      this.alarms.push(a);
      this.store();
    }
    if (!saved && isDesktop()) void syncAlarm(0, 0, false);
    for (const a of this.alarms) {
      if(isDesktop() && a.tone==='file')void migrateAlarmTone(a.id).catch(console.error);
      // Keep overdue occurrences for delivery. Re-evaluate future wall times after a time zone change.
      if (a.deadline > now() || (!a.deadline && a.enabled)) a.deadline = nextAlarm(a, now());
      this.schedule(a);
    }
    this.store();
    window.addEventListener('storage', (event) => {
      if (event.key !== key) return;
      const saved = readStored<Alarm[]>(key, []);
      this.alarms.forEach((a) => {
        if (!saved.some((item) => item.id === a.id)) {
          arm(a.id, 0, () => {});
          dismissReminder(a.id);
        }
      });
      this.alarms = saved;
      saved.forEach((a) => this.schedule(a));
      this.render();
    });
    root.classList.add('timer-page');
    root.replaceChildren(this.list, this.add);
    this.refreshSettings();
  }
  private store() {
    writeStored(key, this.alarms);
  }
  private schedule(a: Alarm, confirm = false) {
    const settings = alarmControls();
    arm(
      a.id,
      a.deadline,
      () => this.fire(a),
      now,
      confirm ? (deadline) => confirmAlarm(deadline - now()) : undefined,
      { title: a.label || t('alarm_ringing'), body: alarmTime(a.minutes), ring:{tone:a.tone,low:settings.ramp?settings.low/100:1,high:settings.ramp?settings.high/100:1} },
    );
  }
  private fire(a: Alarm) {
    const saved = readStored<Alarm[]>(key, this.alarms);
    const live = saved.find((item) => item.id === a.id);
    if (!live || live.deadline !== a.deadline) return;
    this.alarms = saved;
    a = live;
    const fired = a.deadline;
    if (a.snoozeAt <= now()) a.snoozeAt = 0;
    a.deadline = nextAlarm(a, Math.max(now(), fired));
    if (!a.deadline && a.repeat === 'alarm_once') a.enabled = false;
    this.store();
    this.schedule(a);
    this.render();
    remind({
      id: a.id,
      title: a.label || t('alarm_ringing'),
      detail: alarmTime(new Date(fired).getHours() * 60 + new Date(fired).getMinutes()),
      tone: a.tone,
      vibrate: a.vibrate,
      snoozeMinutes: a.snooze,
      actionLabel: t('alarm_snooze') + ' · ' + t('timer_minutes', a.snooze),
      action: () => this.snooze(a.id),
    });
  }
  snooze(id: string) {
    const a = this.alarms.find((item) => item.id === id);
    if (!a) return;
    a.snoozeAt = now() + a.snooze * 60_000;
    a.deadline = nextAlarm(a, now());
    this.store();
    this.schedule(a);
    this.render();
  }
  private edit(alarm: Alarm, isNew: boolean) {
    editAlarm(
      alarm,
      isNew,
      now,
      (draft) => {
        enableReminders();
        dismissReminder(alarm.id);
        this.alarms = this.alarms.filter((a) => a.id !== draft.id);
        this.alarms.push(draft);
        this.alarms.sort((a, b) => a.minutes - b.minutes);
        this.store();
        this.schedule(draft, true);
        this.render();
        if (draft.tone !== 'file' && alarm.tone === 'file') void clearAlarmTone(alarm.id);
      },
      () => {
        dismissReminder(alarm.id);
        arm(alarm.id, 0, () => {});
        this.alarms = this.alarms.filter((a) => a.id !== alarm.id);
        this.store();
        this.render();
        void clearAlarmTone(alarm.id);
      },
    );
  }
  private render() {
    this.list.replaceChildren(
      ...this.alarms.map((a) => {
        const card = element('article', 'alarm-card');
        const edit = button('', () => this.edit(a, false), 'alarm-edit');
        const days = Array.from({ length: 7 }, (_, i) => i)
          .filter((i) => a.weekdays & (1 << i))
          .map(weekdayName);
        const repeat = a.repeat === 'alarm_weekdays' ? days.join(' · ') : t(a.repeat);
        const time = element('span', 'alarm-time');
        setAlignedTime(time, alarmTime(a.minutes));
        const nextText = () => a.deadline
          ? t(
              'alarm_next_trigger',
              new Intl.DateTimeFormat(intlLocale(), {
                dateStyle: 'short',
                timeStyle: 'short',
                hour12: !prefs.isUse24Hour(),
              }).format(a.deadline),
            )
          : t(a.enabled ? 'alarm_no_next' : 'alarm_disabled');
        const next = element('span', 'alarm-next', nextText());
        edit.append(
          element('span', '', a.label || repeat),
          time,
          next,
        );
        const toggle = element('input', 'alarm-switch');
        toggle.type = 'checkbox';
        toggle.setAttribute('role', 'switch');
        toggle.checked = a.enabled || !!a.snoozeAt;
        toggle.setAttribute(
          'aria-label',
          (a.label || alarmTime(a.minutes)) + ' · ' + t('alarm_enabled'),
        );
        toggle.onchange = () => {
          dismissReminder(a.id);
          a.enabled = toggle.checked;
          a.snoozeAt = 0;
          a.deadline = nextAlarm(a, now());
          if (a.enabled && !a.deadline && a.repeat === 'alarm_once') {
            a.once = nextDate(a.minutes, now());
            a.deadline = nextAlarm(a, now());
          }
          if (a.enabled && !a.deadline) {
            a.enabled = false;
            toast(t('alarm_no_next'));
          }
          if (a.deadline) enableReminders();
          this.store();
          this.schedule(a, true);
          toggle.checked = a.enabled || !!a.snoozeAt;
          next.textContent = nextText();
        };
        const switchRow = element('label', 'settings-switch alarm-switch-row');
        switchRow.append(toggle);
        card.append(edit, switchRow);
        return card;
      }),
    );
    if (!this.alarms.length) this.list.append(element('p', '', t('alarm_empty')));
    this.list.append(
      element('p', 'alarm-note', t(isDesktop() ? 'alarm_tray_note' : 'alarm_background_note')),
    );
  }
  start() {
    const current = now();
    let changed = false;
    for (const a of this.alarms) {
      if (a.deadline && a.deadline <= current) continue;
      const next = nextAlarm(a, current);
      if (next !== a.deadline) {
        a.deadline = next;
        this.schedule(a);
        changed = true;
      }
    }
    if (changed) this.store();
    this.render();
  }
  stop() {}
  refreshSettings() {
    this.add.replaceChildren(materialIcon('import_ic_add'), t('alarm_add'));
    this.render();
  }
}
