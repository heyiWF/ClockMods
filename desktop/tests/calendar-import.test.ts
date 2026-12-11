import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { calendarEvents, expandCalendar } from '../src/desktop/ical';
const calendar = (...events: string[]) =>
  ['BEGIN:VCALENDAR', 'VERSION:2.0', ...events, 'END:VCALENDAR'].join('\r\n');
const event = (id: string, ...lines: string[]) =>
  ['BEGIN:VEVENT', 'UID:' + id, 'SUMMARY:' + id, ...lines, 'END:VEVENT'].join('\r\n');
describe('imported calendars', () => {
  it('keeps civil dates, exclusive ends and floating wall time', () => {
    const text = calendar(
      event('holiday', 'DTSTART;VALUE=DATE:20260301', 'DTEND;VALUE=DATE:20260303'),
      event('late', 'DTSTART:20260302T233000', 'DTEND:20260303T010000'),
    );
    const rows = expandCalendar(text, 'sample', '2026-03', 'America/New_York');
    expect(rows['2026-03-01'][0].minutes).toBeNull();
    expect(rows['2026-03-02'].map((x) => x.title)).toEqual(['holiday', 'late']);
    expect(rows['2026-03-03'].map((x) => x.title)).toEqual(['late']);
    expect(rows['2026-03-03'][0].range).toContain('01:00');
  });
  it('expands IANA-zone recurrences across DST, additions, exclusions and moved or cancelled instances', () => {
    const text = calendar(
      event(
        'shift',
        'DTSTART;TZID=America/New_York:20260307T090000',
        'RRULE:FREQ=DAILY;COUNT=5',
        'EXDATE;TZID=America/New_York:20260309T090000',
        'RDATE;TZID=America/New_York:20260315T090000',
      ),
      event(
        'shift',
        'RECURRENCE-ID;TZID=America/New_York:20260310T090000',
        'DTSTART:20260312T160000Z',
      ),
      event('shift', 'RECURRENCE-ID;TZID=America/New_York:20260311T090000', 'STATUS:CANCELLED'),
    );
    const rows = expandCalendar(text, 'Work', '2026-03', 'UTC');
    expect(Object.keys(rows).sort()).toEqual([
      '2026-03-07',
      '2026-03-08',
      '2026-03-12',
      '2026-03-15',
    ]);
    expect(rows['2026-03-07'][0].minutes).toBe(14 * 60);
    expect(rows['2026-03-08'][0].minutes).toBe(13 * 60);
  });
  it('uses the pre-transition offset for skipped and repeated local times', () => {
    const entries = calendar(
      event('spring', 'DTSTART;TZID=America/New_York:20260308T023000'),
      event('fall', 'DTSTART;TZID=America/New_York:20261101T013000'),
    );
    expect(expandCalendar(entries,'Test','2026-03','UTC')['2026-03-08'][0].range).toBe('07:30');
    expect(expandCalendar(entries,'Test','2026-11','UTC')['2026-11-01'][0].range).toBe('05:30');
  });
  it('rejects unknown zones and unsupported recurrence before publishing', () => {
    expect(() =>
      calendarEvents(calendar(event('x', 'DTSTART;TZID=No/Such:20260301T120000'))),
    ).toThrow('timezone');
    expect(() =>
      calendarEvents(calendar(event('x', 'DTSTART:20260301T120000Z', 'RRULE:FREQ=SECONDLY'))),
    ).toThrow('unsupported');
  });
  it.runIf(process.env.CLOCKMODS_TEST_ICS)('reads every event in the private Tyme export', () => {
    const text = readFileSync(process.env.CLOCKMODS_TEST_ICS!, 'utf8');
    expect(calendarEvents(text).size).toBe(317);
    const ids = new Set<string>();
    for (let m = 1; m <= 12; m++)
      for (const rows of Object.values(
        expandCalendar(text, 'Tyme', '2026-' + String(m).padStart(2, '0'), 'Asia/Shanghai'),
      ))
        for (const row of rows) ids.add(row.id);
    expect(ids.size).toBe(317);
  });
});
