/** @vitest-environment jsdom */
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { PomodoroPage } from '../src/pages/timer';
import { CountdownPage } from '../src/pages/countdown';
import { StopwatchPage } from '../src/pages/stopwatch';
import { AlarmPage } from '../src/pages/alarm';
import { newAlarm, nextAlarm } from '../src/core/alarm-plan';
import { setHolidayTable } from '../src/lunar/holidays';
import { dismissReminder, restoreReminders } from '../src/ui/tool-reminders';

let root: HTMLElement;
const click = (selector: string, parent: ParentNode = root) =>
  parent.querySelector<HTMLButtonElement>(selector)!.click();
beforeEach(() => {
  vi.useFakeTimers();
  vi.setSystemTime(new Date(2026, 7, 7, 6, 0));
  HTMLCanvasElement.prototype.getContext = () => null;
  HTMLDialogElement.prototype.showModal = function () {
    this.open = true;
  };
  HTMLDialogElement.prototype.close = function () {
    this.open = false;
    this.dispatchEvent(new Event('close'));
  };
  localStorage.clear();
  sessionStorage.clear();
  document.body.innerHTML = '<section></section><div id="alarm-layer" hidden></div>';
  root = document.querySelector('section')!;
});
afterEach(() => {
  vi.clearAllTimers();
  vi.useRealTimers();
});

describe('Pomodoro', () => {
  it('cycles through four steps, permits repeated focus, and resets', () => {
    new PomodoroPage(root);
    const face = () => root.querySelector('.timer-display')!.textContent;
    for (const expected of ['25:00', '05:00', '25:00', '15:00']) {
      expect(face()).toBe(expected);
      click('[data-act=skip]');
    }
    click('[data-act=skip]');
    click('[data-act=reset]');
    expect(face()).toBe('25:00');
  });
  it('migrates the old long break without replacing an active deadline', () => {
    localStorage.setItem('pro_timers.pomodoro_phase', '2');
    localStorage.setItem('pro_timers.pomodoro_running', 'true');
    localStorage.setItem('pro_timers.pomodoro_deadline', String(Date.now() + 1500));
    const page = new PomodoroPage(root);
    expect(root.querySelector('.timer-phase')!.textContent).toBe('长休息');
    page.stop();
    vi.advanceTimersByTime(1500);
    expect(root.querySelector('.timer-display')!.textContent).toBe('25:00');
    expect(document.getElementById('alarm-layer')!.hidden).toBe(false);
    dismissReminder('pomodoro');
  });
  it('keeps the selected phase and keyboard focus together when moving a step', () => {
    new PomodoroPage(root);
    click('.sequence-chip');
    const row = document.querySelectorAll('.sequence-step')[1];
    const handle = row.querySelector<HTMLButtonElement>('[data-icon=drag]')!;
    handle.focus();
    handle.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowUp', bubbles: true }));
    expect(document.querySelector('.sequence-step')).toBe(row);
    expect(document.activeElement).toBe(handle);
    click('[data-dialog-confirm]', document);
    expect(root.querySelector('.timer-display')!.textContent).toBe('05:00');
  });
  it('only commits sequence changes on apply', () => {
    new PomodoroPage(root);
    click('.sequence-chip');
    const first = document.querySelectorAll<HTMLSelectElement>('.sequence-step select')[1];
    first.value = '42';
    first.dispatchEvent(new Event('change'));
    click('[data-dialog-confirm]', document);
    expect(root.querySelector('.timer-display')!.textContent).toBe('42:00');
    new PomodoroPage(root);
    expect(root.querySelector('.timer-display')!.textContent).toBe('42:00');
  });
});

describe('Countdown', () => {
  it('starts independent presets, extends one and pauses another', () => {
    new CountdownPage(root);
    expect(root.querySelectorAll('.timer-preset')).toHaveLength(6);
    click('.timer-preset');
    click('.timer-preset:nth-child(2)');
    const [second, first] = root.querySelectorAll('.countdown-card');
    expect(second.querySelector('.timer-display')!.textContent).toBe('00:10:00');
    click('[data-act=toggle]', first);
    click('.minute-chip');
    const page = new CountdownPage(root);
    page.start();
    vi.advanceTimersByTime(5000);
    expect([...root.querySelectorAll('.timer-display')].map((n) => n.textContent)).toEqual([
      '00:10:55',
      '00:05:00',
    ]);
    page.stop();
  });
  it('keeps the same countdown controls bound to the latest cross-tab state', () => {
    new CountdownPage(root);
    click('.timer-preset');
    const toggle = root.querySelector<HTMLButtonElement>('[data-act=toggle]')!;
    toggle.focus();
    const key = 'pro_timers.countdowns';
    const [timer] = JSON.parse(localStorage.getItem(key)!);
    localStorage.setItem(key, JSON.stringify([{ ...timer, remaining: 4242, deadline: 0 }]));
    window.dispatchEvent(new StorageEvent('storage', { key }));
    expect(root.querySelector('[data-act=toggle]')).toBe(toggle);
    expect(document.activeElement).toBe(toggle);
    expect(root.querySelector<HTMLButtonElement>('.minute-chip')!.disabled).toBe(true);
    toggle.click();
    expect(JSON.parse(localStorage.getItem(key)!)[0].deadline).toBe(Date.now() + 4242);
  });
  it('restores an overdue legacy countdown and never resurrects a deleted card', () => {
    localStorage.setItem('pro_timers.countdown_duration', '10000');
    localStorage.setItem('pro_timers.countdown_running', 'true');
    localStorage.setItem('pro_timers.countdown_deadline', String(Date.now() - 10));
    new CountdownPage(root);
    vi.advanceTimersByTime(10);
    expect(root.querySelector('.timer-display')!.textContent).toBe('00:00:00');
    click('[data-act=toggle]');
    expect(document.getElementById('alarm-layer')!.hidden).toBe(true);
    click('.countdown-head [data-icon=remove]');
    new CountdownPage(root);
    expect(root.querySelector('.countdown-card')).toBeNull();
  });
  it('delivers simultaneous finishes in order, and dismisses only the selected occurrence', () => {
    const page = new CountdownPage(root);
    click('.timer-preset');
    click('.timer-preset');
    page.stop();
    vi.advanceTimersByTime(300_000);
    const stored = JSON.parse(sessionStorage.getItem('clockmods.ringing')!);
    expect(stored).toHaveLength(2);
    click('.ring-actions button', document);
    expect(document.querySelector('#alarm-layer dialog[open]')).not.toBeNull();
    click('.ring-actions button', document);
    expect(document.getElementById('alarm-layer')!.hidden).toBe(true);
    expect(root.querySelectorAll('.countdown-card')).toHaveLength(2);
  });
  it('restores an unacknowledged reminder and its next-phase action after reload', () => {
    sessionStorage.setItem(
      'clockmods.ringing',
      JSON.stringify([
        {
          id: 'pomodoro',
          title: 'Focus',
          detail: '25:00',
          actionLabel: 'Next',
          expires: Date.now() + 60_000,
        },
      ]),
    );
    const action = vi.fn();
    restoreReminders(action);
    const buttons = document.querySelectorAll<HTMLButtonElement>('.ring-actions button');
    expect(buttons).toHaveLength(2);
    buttons[1].click();
    expect(action).toHaveBeenCalledWith('pomodoro');
    expect(JSON.parse(sessionStorage.getItem('clockmods.ringing')!)).toEqual([]);
  });
  it('allows a named custom countdown and fires after leaving the page', () => {
    const page = new CountdownPage(root);
    click('.custom-preset');
    click('.keypad-button', document);
    document.querySelector<HTMLInputElement>('.keypad-fields input')!.value = 'Tea';
    click('[data-dialog-confirm]', document);
    page.stop();
    vi.advanceTimersByTime(1000);
    expect(document.getElementById('alarm-layer')!.textContent).toContain('Tea');
    click('.countdown-head [data-icon=remove]');
    expect(document.getElementById('alarm-layer')!.hidden).toBe(true);
  });
});

describe('Stopwatch', () => {
  it('adds hours while ticking and keeps accumulating past 24 hours', () => {
    localStorage.setItem('pro_stopwatch.accumulated', '3599999');
    const page = new StopwatchPage(root);
    const display = root.querySelector('.timer-display')!;
    expect(display.textContent).toBe('59:59.99');
    click('[data-act=toggle]');
    page.start();
    vi.advanceTimersByTime(32);
    expect(display.textContent).toBe('1:00:00.03');
    click('[data-act=lap]');
    expect(root.querySelector('.stopwatch-laps li')!.textContent).toContain('1:00:00.03');
    click('[data-act=reset]');
    expect(display.textContent).toBe('00:00.00');
    page.stop();
    localStorage.setItem('pro_stopwatch.accumulated', '443045678');
    new StopwatchPage(root);
    expect(root.querySelector('.timer-display')!.textContent).toBe('123:04:05.67');
  });

  it('updates only the fastest and slowest split cells, including ties and restored laps', () => {
    const page = new StopwatchPage(root);
    const lap = (ms: number) => {
      vi.advanceTimersByTime(ms);
      click('[data-act=lap]');
    };
    const highlighted = () => Array.from(
      root.querySelectorAll('.stopwatch-laps :is(.is-fastest, .is-slowest)'),
      (cell) => {
        expect(cell.matches('li > span:nth-child(2)')).toBe(true);
        return [cell.parentElement!.firstElementChild!.textContent, cell.classList.contains('is-fastest') ? 'fast' : 'slow'];
      },
    );
    click('[data-act=toggle]');
    lap(1000);
    expect(highlighted()).toEqual([]);
    lap(1009);
    expect(highlighted()).toEqual([]);
    lap(2000);
    expect(highlighted()).toEqual([['3', 'slow'], ['2', 'fast'], ['1', 'fast']]);
    lap(500);
    expect(highlighted()).toEqual([['4', 'fast'], ['3', 'slow']]);
    lap(2500);
    expect(highlighted()).toEqual([['5', 'slow'], ['4', 'fast']]);
    page.stop();
    new StopwatchPage(root);
    expect(highlighted()).toEqual([['5', 'slow'], ['4', 'fast']]);
    click('[data-act=reset]');
    click('[data-act=toggle]');
    lap(800);
    expect(highlighted()).toEqual([]);
  });

  it('preserves running time and split/total rows through reload', () => {
    const page = new StopwatchPage(root);
    expect(root.querySelector<HTMLElement>('[data-act=lap]')!.hidden).toBe(true);
    click('[data-act=toggle]');
    vi.advanceTimersByTime(1230);
    click('[data-act=lap]');
    vi.advanceTimersByTime(2000);
    click('[data-act=lap]');
    page.stop();
    vi.advanceTimersByTime(500);
    new StopwatchPage(root);
    expect(root.querySelector('.timer-display')!.textContent).toBe('00:03.73');
    expect(
      [...root.querySelector('.stopwatch-laps li')!.children].map((n) => n.textContent),
    ).toEqual(['2', '00:02.00', '00:03.23']);
    click('[data-act=reset]');
    expect(root.querySelectorAll('.stopwatch-laps li')).toHaveLength(0);
  });
});

describe('Alarm', () => {
  const at = (day: number, hour = 7) => +new Date(2026, 7, day, hour);
  it('keeps a saved daily alarm armed on startup and snoozes independently', () => {
    localStorage.setItem('pro_alarm.enabled', 'true');
    localStorage.setItem('pro_alarm.hour', '6');
    localStorage.setItem('pro_alarm.minute', '1');
    new AlarmPage(root);
    vi.advanceTimersByTime(60_000);
    expect(document.getElementById('alarm-layer')!.hidden).toBe(false);
    click('.ring-actions button', document);
    expect(JSON.parse(localStorage.getItem('pro_alarm.alarms_v2')!)[0].deadline).toBe(
      Date.now() + 600_000,
    );
  });
  it('prioritizes exclusions, individual shift times and distant explicit dates', () => {
    const a = newAlarm(at(7));
    a.minutes = 420;
    a.repeat = 'alarm_shift';
    a.cycleStart = '2026-08-07';
    a.cycle = [480, -1, 510];
    a.excluded = ['2026-08-07'];
    a.extra = ['2026-08-08'];
    expect(nextAlarm(a, at(7))).toBe(at(8));
    expect(nextAlarm(a, at(8))).toBe(at(9, 8) + 30 * 60_000);
    a.repeat = 'alarm_once';
    a.once = '2039-04-05';
    a.extra = [];
    expect(nextAlarm(a, at(7))).toBe(+new Date(2039, 3, 5, 7));
  });
  it('matches alternating week masks and only uses covered years for workdays', () => {
    const a = newAlarm(at(7));
    a.minutes = 420;
    a.repeat = 'alarm_alternating';
    a.anchor = '2026-08-03';
    expect(nextAlarm(a, at(7))).toBe(at(8));
    a.rest = true;
    expect(nextAlarm(a, at(7))).toBe(at(9));
    setHolidayTable(new Map([['2026-08-08', { name: 'work', date: '2026-08-08', offDay: false }]]));
    a.repeat = 'alarm_workdays';
    expect(nextAlarm(a, at(7))).toBe(at(8));
    expect(nextAlarm(a, +new Date(2027, 0, 1))).toBe(0);
  });
});
