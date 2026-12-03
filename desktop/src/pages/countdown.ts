import { toolId } from '../core/tool-id';
import type { Page } from '../app/router';
import { t } from '../core/i18n';
import { arm, dismissReminder, enableReminders, remind } from '../ui/tool-reminders';
import {
  button,
  element,
  field,
  iconButton,
  readStored,
  rollingTime,
  toolDialog,
  writeStored,
} from '../ui/tool-controls';

interface Timer {
  id: string;
  number: number;
  label: string;
  duration: number;
  remaining: number;
  deadline: number;
}
const key = 'pro_timers.countdowns';
const presets = [5, 10, 15, 20, 30, 60];

function restore() {
  const saved = readStored<Timer[] | null>(key, null);
  if (saved) return saved;
  const prefix = 'pro_timers.countdown_';
  const legacy = ['duration', 'remaining', 'deadline', 'running'].some(
    (k) => readStored(prefix + k, null) !== null,
  );
  const duration = legacy ? readStored(prefix + 'duration', 600_000) : 0;
  return duration
    ? [
        {
          id: 'countdown',
          number: 1,
          label: '',
          duration,
          remaining: readStored(prefix + 'remaining', duration),
          deadline: readStored(prefix + 'running', false) ? readStored(prefix + 'deadline', 0) : 0,
        },
      ]
    : [];
}
function time(ms: number) {
  const s = Math.ceil(Math.max(0, ms) / 1000);
  return [Math.floor(s / 3600), Math.floor(s / 60) % 60, s % 60]
    .map((n) => String(n).padStart(2, '0'))
    .join(':');
}
export class CountdownPage implements Page {
  readonly name = 'countdown';
  readonly immersive = false;
  private timers = restore();
  private layout = element('div', 'countdown-layout');
  private header = element('div', 'countdown-presets');
  private list = element('div', 'countdown-list');
  private tick = 0;
  constructor(root: HTMLElement) {
    root.classList.add('timer-page');
    root.replaceChildren(this.layout);
    this.layout.append(this.header, this.list);
    this.timers.forEach((timer) => this.arm(timer));
    window.addEventListener('storage', (event) => {
      if (event.key !== key) return;
      const saved = restore();
      this.timers.forEach((timer) => {
        if (!saved.some((item) => item.id === timer.id)) {
          arm(timer.id, 0, () => {});
          dismissReminder(timer.id);
        }
      });
      this.timers = saved;
      window.dispatchEvent(new Event('clockmods-timing-change'));
      this.timers.forEach((timer) => this.arm(timer));
      this.render();
    });
    this.refreshSettings();
  }
  start() {
    this.stop();
    this.tick = window.setInterval(() => this.refreshTimes(), 250);
    this.refreshTimes();
  }
  stop() {
    clearInterval(this.tick);
  }
  get timingActive() {
    return this.timers.some((timer) => timer.deadline > Date.now());
  }
  timingStatus() {
    const now = Date.now();
    return this.timers
      .filter((timer) => timer.deadline > now)
      .map((timer) => this.label(timer) + ' ' + time(timer.deadline - now));
  }
  private save() {
    writeStored(key, this.timers);
    window.dispatchEvent(new Event('clockmods-timing-change'));
  }
  private arm(timer: Timer) {
    const deadline = timer.deadline;
    arm(
      timer.id,
      deadline,
      () => {
        const latest = readStored<Timer[]>(key, this.timers);
        const live = latest.find((item) => item.id === timer.id);
        if (!live || live.deadline !== deadline) return;
        this.timers = latest;
        timer = live;
        timer.deadline = timer.remaining = 0;
        this.save();
        this.render();
        remind({
          id: timer.id,
          title: timer.label || t('pro_page_countdown'),
          detail: time(timer.duration),
          dismissKey: 'countdown_dismiss',
        });
      },
      Date.now,
      undefined,
      { title: timer.label || t('countdown_complete'), body: time(timer.duration) },
    );
  }
  private label(timer: Timer) {
    return timer.label || t('countdown_untitled', timer.number);
  }
  private create(duration: number, label = '') {
    enableReminders();
    const number = this.timers.length
      ? readStored(
          'pro_timers.countdown_next_label',
          Math.max(...this.timers.map((timer) => timer.number)) + 1,
        )
      : 1;
    writeStored('pro_timers.countdown_next_label', number + 1);
    const timer = {
      id: toolId('countdown'),
      number,
      label: label.trim(),
      duration,
      remaining: duration,
      deadline: Date.now() + duration,
    };
    this.timers.unshift(timer);
    this.changed(timer);
    this.list.scrollTop = 0;
  }
  private changed(timer: Timer) {
    this.save();
    this.arm(timer);
    this.render();
  }
  private toggle(timer: Timer) {
    if (timer.deadline) {
      timer.remaining = Math.max(0, timer.deadline - Date.now());
      if (!timer.remaining) return;
      timer.deadline = 0;
    } else {
      dismissReminder(timer.id);
      enableReminders();
      timer.deadline = Date.now() + (timer.remaining || timer.duration);
    }
    this.changed(timer);
  }
  refreshSettings() {
    const choices = element('div', 'preset-choices no-page-swipe');
    for (const n of presets) {
      const preset = button('', () => this.create(n * 60_000), 'timer-preset');
      preset.setAttribute('aria-label', t('timer_minutes', n));
      preset.append(element('strong', '', String(n)), element('span', '', t('timer_minutes_unit')));
      choices.append(preset);
    }
    this.header.replaceChildren(
      choices,
      button(
        '+ ' + t('timer_custom'),
        () => this.custom(),
        'm3-button m3-button--filled custom-preset',
      ),
    );
    this.render();
  }
  private render() {
    this.layout.classList.toggle('empty', !this.timers.length);
    this.list.replaceChildren(
      ...this.timers.map((timer) => {
        const card = element('article', 'countdown-card');
        const head = element('div', 'countdown-head');
        const rename = button(
          this.label(timer),
          () => {
            const input = element('input');
            input.value = timer.label;
            const { body } = toolDialog(t('countdown_label'), t('apply'), () => {
              timer.label = input.value.trim();
              this.changed(timer);
            });
            body.append(field(t('countdown_label'), input));
            input.focus();
          },
          'countdown-name',
        );
        const remove = iconButton(t('countdown_delete'), 'remove', () => {
          dismissReminder(timer.id);
          arm(timer.id, 0, () => {});
          this.timers = this.timers.filter((item) => item !== timer);
          this.save();
          this.render();
        });
        head.append(rename, remove);
        const display = element('div', 'timer-display');
        const actions = element('div', 'card-actions');
        const reset = iconButton(t('timer_reset'), 'reset', () => {
          dismissReminder(timer.id);
          timer.deadline = 0;
          timer.remaining = timer.duration;
          this.changed(timer);
        });
        reset.dataset.act = 'reset';
        const ring = element('div', 'countdown-ring');
        const play = iconButton(
          t(timer.deadline ? 'timer_pause' : 'timer_start'),
          timer.deadline ? 'pause' : 'play',
          () => this.toggle(timer),
        );
        play.dataset.act = 'toggle';
        ring.append(play);
        actions.append(reset, ring);
        if (timer.deadline)
          actions.append(
            button(
              t('countdown_minute'),
              () => {
                if (timer.deadline <= Date.now()) return;
                timer.duration += 60_000;
                timer.deadline += 60_000;
                this.changed(timer);
              },
              'minute-chip',
            ),
          );
        card.append(head, display, actions);
        return card;
      }),
    );
    this.refreshTimes();
  }
  private refreshTimes() {
    Array.from(this.list.children).forEach((card, i) => {
      const timer = this.timers[i];
      const left = timer.deadline ? Math.max(0, timer.deadline - Date.now()) : timer.remaining;
      rollingTime(card.querySelector('.timer-display')!, time(left));
      card
        .querySelector<HTMLElement>('.countdown-ring')!
        .style.setProperty('--progress', (360 * left) / timer.duration + 'deg');
    });
  }
  private custom() {
    let digits = '';
    const input = element('input');
    const display = element('output', 'keypad-display');
    const { body, dialog, save } = toolDialog(t('countdown_new'), t('timer_start'), () => {
      const n = Number(digits);
      if (!n) return false;
      this.create(
        (Math.floor(n / 10000) * 3600 + (Math.floor(n / 100) % 100) * 60 + (n % 100)) * 1000,
        input.value,
      );
    });
    function key(key: string) {
      digits = key === '⌫' ? digits.slice(0, -1) : (digits + key).replace(/^0+/, '').slice(0, 6);
      display.textContent = digits.padStart(6, '0').match(/../g)!.join(':');
      save.disabled = !Number(digits);
    }
    key('');
    const fields = element('div', 'keypad-fields');
    fields.append(display, field(t('countdown_label'), input));
    const pad = element('div', 'countdown-keypad');
    for (const value of ['1', '2', '3', '4', '5', '6', '7', '8', '9', '00', '0', '⌫']) {
      const b = button(value, () => key(value), 'keypad-button');
      if (value === '⌫') {
        b.setAttribute('aria-label', t('countdown_backspace'));
        let hold = 0;
        b.onpointerdown = () => {
          hold = window.setTimeout(() => {
            digits = '';
            key('');
          }, 500);
        };
        b.onpointerup = b.onpointercancel = b.onpointerleave = () => clearTimeout(hold);
      }
      pad.append(b);
    }
    body.classList.add('keypad-body');
    body.append(fields, pad);
    dialog.onkeydown = (event) => {
      if (event.target === input || event.ctrlKey || event.metaKey) return;
      if (/^\d$/.test(event.key) || event.key === 'Backspace') {
        event.preventDefault();
        key(event.key === 'Backspace' ? '⌫' : event.key);
      }
    };
  }
}
