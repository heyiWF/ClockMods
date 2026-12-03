import { toolId } from './tool-id';
import { hasHolidayYear, holidayOn } from '../lunar/holidays';

export const repeatKeys = [
  'alarm_once',
  'alarm_weekdays',
  'alarm_holidays',
  'alarm_workdays',
  'alarm_shift',
  'alarm_alternating',
] as const;
export type Repeat = (typeof repeatKeys)[number];
export interface Alarm {
  id: string;
  minutes: number;
  label: string;
  enabled: boolean;
  repeat: Repeat;
  once: string;
  weekdays: number;
  anchor: string;
  bigFirst: boolean;
  rest: boolean;
  big: number;
  small: number;
  cycleStart: string;
  cycle: number[];
  extra: string[];
  excluded: string[];
  snooze: number;
  snoozeAt: number;
  deadline: number;
  vibrate: boolean;
  tone: string;
  toneName: string;
}
export function dayKey(date: Date) {
  return [
    String(date.getFullYear()).padStart(4, '0'),
    String(date.getMonth() + 1).padStart(2, '0'),
    String(date.getDate()).padStart(2, '0'),
  ].join('-');
}
function ordinal(key: string) {
  return Date.parse(key + 'T00:00:00Z') / 86400_000;
}
function weekday(date: Date) {
  return (date.getDay() + 6) % 7;
}
export function nextDate(minutes: number, now: number) {
  const d = new Date(now);
  d.setHours(Math.floor(minutes / 60), minutes % 60, 0, 0);
  if (+d <= now) d.setDate(d.getDate() + 1);
  return dayKey(d);
}
export function newAlarm(now: number): Alarm {
  const d = new Date(now);
  const today = dayKey(d),
    minutes = d.getHours() * 60 + d.getMinutes();
  return {
    id: toolId('alarm'),
    minutes,
    label: '',
    enabled: true,
    repeat: 'alarm_once',
    once: nextDate(minutes, now),
    weekdays: 31,
    anchor: today,
    bigFirst: true,
    rest: false,
    big: 63,
    small: 31,
    cycleStart: today,
    cycle: [minutes, minutes],
    extra: [],
    excluded: [],
    snooze: 10,
    snoozeAt: 0,
    deadline: 0,
    vibrate: true,
    tone: 'default',
    toneName: '',
  };
}
export function minutesOn(a: Alarm, d: Date): number {
  const key = dayKey(d);
  if (a.excluded.includes(key)) return -1;
  const day = weekday(d);
  let occurs = false;
  switch (a.repeat) {
    case 'alarm_once':
      occurs = key === a.once;
      break;
    case 'alarm_weekdays':
      occurs = !!(a.weekdays & (1 << day));
      break;
    case 'alarm_holidays':
      occurs = holidayOn(key)?.offDay === true;
      break;
    case 'alarm_workdays':
      occurs = hasHolidayYear(d.getFullYear()) && !(holidayOn(key)?.offDay ?? day >= 5);
      break;
    case 'alarm_shift': {
      const delta = ordinal(key) - ordinal(a.cycleStart);
      const minutes = delta >= 0 ? a.cycle[delta % a.cycle.length] : -1;
      if (minutes >= 0) return minutes;
      break;
    }
    case 'alarm_alternating': {
      const first = ordinal(a.anchor) - weekday(new Date(a.anchor + 'T12:00:00'));
      const week = Math.floor((ordinal(key) - first) / 7);
      const mask = (week % 2 === 0) === a.bigFirst ? a.big : a.small;
      occurs = week >= 0 && !!(mask & (1 << day)) !== a.rest;
      break;
    }
  }
  return occurs || a.extra.includes(key) ? a.minutes : -1;
}
export function nextAlarm(a: Alarm, now: number) {
  let next =
    a.snoozeAt > now && !a.excluded.includes(dayKey(new Date(a.snoozeAt))) ? a.snoozeAt : 0;
  if (!a.enabled) return next;
  function consider(d: Date) {
    const minutes = minutesOn(a, d);
    if (minutes < 0) return false;
    const time = new Date(d).setHours(Math.floor(minutes / 60), minutes % 60, 0, 0);
    if (time <= now) return false;
    if (!next || time < next) next = time;
    return true;
  }
  for (const key of a.extra) consider(new Date(key + 'T12:00:00'));
  if (a.repeat === 'alarm_once') consider(new Date(a.once + 'T12:00:00'));
  else {
    const d = new Date(now);
    d.setHours(12, 0, 0, 0);
    if (a.repeat === 'alarm_shift' && dayKey(d) < a.cycleStart)
      d.setTime(+new Date(a.cycleStart + 'T12:00:00'));
    if (a.repeat === 'alarm_alternating') {
      const monday = new Date(a.anchor + 'T12:00:00');
      monday.setDate(monday.getDate() - weekday(monday));
      if (+monday > +d) d.setTime(+monday);
    }
    for (let i = 0; i <= 366 * 5; i++, d.setDate(d.getDate() + 1)) if (consider(d)) break;
  }
  return next;
}
