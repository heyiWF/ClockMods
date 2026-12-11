import ICAL from 'ical.js';
import { zonedFields } from '../core/zoned-time';

type Time = InstanceType<typeof ICAL.Time>;
type Component = InstanceType<typeof ICAL.Component>;
export interface ImportedRow {
  id: string;
  title: string;
  minutes: number | null;
  range: string;
  source: string;
  location: string;
  description: string;
}
export type MonthRows = Record<string, ImportedRow[]>;
const day = 86400000;
const dateAt = (ms: number) => new Date(ms).toISOString().slice(0, 10);
const civil = (t: Time) => Date.UTC(t.year, t.month - 1, t.day, t.hour, t.minute, t.second);

function registerZone(id: string) {
  if (ICAL.TimezoneService.has(id)) return;
  try {
    new Intl.DateTimeFormat('en', { timeZone: id });
  } catch {
    throw new Error('timezone: ' + id);
  }
  const zone = new ICAL.Timezone({ tzid: id });
  zone.utcOffset = (time) => {
    const wall = civil(time);
    const offsetAt = (ms: number) => {
      const f = zonedFields(ms, id);
      return Date.UTC(f.year, f.month0, f.day, f.hour, f.minute, f.second) - ms;
    };
    const early = offsetAt(wall - day),
      late = offsetAt(wall + day);
    // For an overlap use the first occurrence. A time in a gap uses the
    // offset before the transition, as specified for local times in iCalendar.
    if (early === late || offsetAt(wall - early) === early) return early / 1000;
    return (offsetAt(wall - late) === late ? late : early) / 1000;
  };
  ICAL.TimezoneService.register(zone);
}

export function calendarEvents(text: string) {
  if (!/^BEGIN:VCALENDAR\s*$/im.test(text) || !/^END:VCALENDAR\s*$/im.test(text))
    throw new Error('invalid');
  const calendar = new ICAL.Component(ICAL.parse(text.replace(/^\uFEFF/, '')));
  if (calendar.name !== 'vcalendar') throw new Error('invalid');
  ICAL.TimezoneService.reset();
  for (const zone of calendar.getAllSubcomponents('vtimezone')) ICAL.TimezoneService.register(zone);
  const events = calendar.getAllSubcomponents('vevent');
  if (!events.length) throw new Error('empty');
  if (events.length > 10000) throw new Error('limit');
  const latest = new Map<string, Component>();
  for (const entry of events) {
    for (const prop of entry.getAllProperties()) {
      const zone = prop.getFirstParameter('tzid');
      if (zone) registerZone(String(zone));
      if (prop.name === 'rrule' || prop.name === 'exrule') {
        const rule = prop.getFirstValue();
        if (!(rule instanceof ICAL.Recur) || ['SECONDLY', 'MINUTELY'].includes(rule.freq))
          throw new Error('unsupported: ' + prop.name.toUpperCase() + ' ' + String(rule));
      }
      if (prop.name === 'recurrence-id' && prop.getFirstParameter('range'))
        throw new Error('unsupported: RECURRENCE-ID RANGE=' + prop.getFirstParameter('range'));
    }
    for (const prop of entry.getAllProperties()) {
      if (!['dtstart', 'dtend', 'recurrence-id', 'rdate', 'exdate'].includes(prop.name)) continue;
      for (const raw of prop.toJSON().slice(3)) {
        const parts = Array.isArray(raw) ? raw : [raw];
        for (const part of parts) {
          if (typeof part !== 'string' || part.startsWith('P')) continue;
          const match = /^(\d{4})-(\d{2})-(\d{2})(?:T(\d{2}):(\d{2}):(\d{2})Z?)?$/.exec(part);
          if (!match) throw new Error('invalid');
          const [, y, m, d, h = '0', minute = '0', sec = '0'] = match;
          if (
            +m < 1 ||
            +m > 12 ||
            +d < 1 ||
            +d > new Date(Date.UTC(+y, +m, 0)).getUTCDate() ||
            +h > 23 ||
            +minute > 59 ||
            +sec > 60
          )
            throw new Error('invalid');
        }
      }
    }
    const event = new ICAL.Event(entry, { exceptions: [] });
    if (!event.uid) throw new Error('invalid');
    if (String(entry.getFirstPropertyValue('status')).toUpperCase() !== 'CANCELLED') {
      if (
        entry.hasProperty('duration') &&
        event.startDate.isDate &&
        (event.duration.hours || event.duration.minutes || event.duration.seconds)
      )
        throw new Error('invalid');
      if (
        !entry.hasProperty('dtstart') ||
        !Number.isFinite(civil(event.startDate)) ||
        event.endDate.compare(event.startDate) < 0 ||
        event.startDate.isDate !== event.endDate.isDate
      )
        throw new Error('invalid');
    }
    const key = event.uid + '\0' + (event.recurrenceId?.toICALString() ?? '');
    if (
      !latest.has(key) ||
      Number(entry.getFirstPropertyValue('sequence') || 0) >=
        Number(latest.get(key)!.getFirstPropertyValue('sequence') || 0)
    )
      latest.set(key, entry);
  }
  return latest;
}

export function expandCalendar(
  text: string,
  source: string,
  month: string,
  zone: string,
): MonthRows {
  const entries = calendarEvents(text);
  const displayZone = zone || Intl.DateTimeFormat().resolvedOptions().timeZone;
  registerZone(displayZone);
  const instant = (t: Time) => {
    if (t.isDate) return civil(t);
    if (t.zone !== ICAL.Timezone.localTimezone) return t.toUnixTime() * 1000;
    const local = t.clone();
    local.zone = ICAL.TimezoneService.get(displayZone);
    return local.toUnixTime() * 1000;
  };
  const start = Date.parse(month + '-01T00:00:00Z');
  const next = new Date(start);
  next.setUTCMonth(next.getUTCMonth() + 1);
  const end = next.getTime(),
    result: MonthRows = {};
  let work = 0,
    occurrences = 0;
  const display = (ms: number) => {
    const f = zonedFields(ms, displayZone);
    return Date.UTC(f.year, f.month0, f.day, f.hour, f.minute, f.second);
  };
  const cancelled = (c: Component) =>
    String(c.getFirstPropertyValue('status')).toUpperCase() === 'CANCELLED';
  for (const entry of entries.values()) {
    const event = new ICAL.Event(entry, { exceptions: [] });
    const master = entries.get(event.uid + '\0');
    if (cancelled(entry) || (master && cancelled(master))) continue;
    const seen = new Set<number>(),
      excluded = new Set<number>();
    for (const p of entry.getAllProperties('exdate'))
      for (const value of p.getValues())
        if (value instanceof ICAL.Time) excluded.add(instant(value));
    const walk = (rule: InstanceType<typeof ICAL.Recur>, visit: (t: Time) => void) => {
      const iter = rule.iterator(event.startDate);
      for (let t = iter.next(); t && civil(t) < end + 2 * day; t = iter.next()) {
        if (++work > 1500000) throw new Error('limit');
        visit(t);
      }
    };
    for (const p of entry.getAllProperties('exrule'))
      walk(p.getFirstValue() as InstanceType<typeof ICAL.Recur>, (t) => excluded.add(instant(t)));
    const append = (t: Time, until?: Time) => {
      const ms = instant(t);
      if (
        seen.has(ms) ||
        excluded.has(ms) ||
        (!event.recurrenceId && entries.has(event.uid + '\0' + t.toICALString()))
      )
        return;
      seen.add(ms);
      let finish: number;
      if (until) finish = instant(until);
      else if (entry.hasProperty('duration') || t.isDate) {
        const e = t.clone();
        e.addDuration(event.duration);
        finish = instant(e);
      } else finish = ms + instant(event.endDate) - instant(event.startDate);
      const from = t.isDate ? ms : display(ms),
        last = t.isDate ? Math.max(ms, finish - 1) : display(Math.max(ms, finish - 1));
      if (from >= end || last < start) return;
      if (++occurrences > 10000) throw new Error('limit');
      const date = new Date(from);
      const fmt = (v: number) => new Date(v).toISOString().slice(0, 16).replace('T', ' ');
      const stop = t.isDate ? finish : display(finish);
      const range =
        finish === ms
          ? fmt(from).slice(-5)
          : dateAt(from) === dateAt(stop)
            ? fmt(from).slice(-5) + ' – ' + fmt(stop).slice(-5)
            : fmt(from) + ' – ' + fmt(stop);
      const row: ImportedRow = {
        id: event.uid + '@' + ms,
        title: event.summary || event.uid,
        source,
        range,
        minutes: t.isDate ? null : date.getUTCHours() * 60 + date.getUTCMinutes(),
        location: event.location || '',
        description: event.description || '',
      };
      for (
        let dt = Math.max(start, Math.floor(from / day) * day);
        dt <= last && dt < end;
        dt += day
      )
        (result[dateAt(dt)] ??= []).push(row);
    };
    for (const p of entry.getAllProperties('rdate'))
      for (const value of p.getValues()) {
        if (value instanceof ICAL.Period) append(value.start, value.getEnd());
        else if (value instanceof ICAL.Time) append(value);
      }
    append(event.startDate);
    for (const p of entry.getAllProperties('rrule'))
      walk(p.getFirstValue() as InstanceType<typeof ICAL.Recur>, (t) => append(t));
  }
  return result;
}
