import { t } from '../core/i18n';
import { twoDigits } from '../format/time-formatter';
import { arm, dismissReminder, enableReminders, remind } from '../ui/tool-reminders';
import {
  button,
  element,
  iconButton,
  readStored,
  rollingTime,
  toolDialog,
  workspace,
  writeStored,
} from '../ui/tool-controls';
import type { Page } from '../app/router';

interface Step {
  phase: number;
  minutes: number;
}
const labels = ['pomodoro_focus', 'pomodoro_short_break', 'pomodoro_long_break'];
const minutes = [25, 5, 15];
const defaults = () => [0, 1, 0, 2].map((phase) => ({ phase, minutes: minutes[phase] }));
const prefix = 'pro_timers.pomodoro_';

export class PomodoroPage implements Page {
  readonly name = 'pomodoro';
  readonly immersive = false;
  private sequence = readStored<Step[] | null>(prefix + 'sequence', null);
  private index = readStored(prefix + 'phase', 0);
  private duration = readStored(prefix + 'duration', 25 * 60_000);
  private remaining = readStored(prefix + 'remaining', this.duration);
  private deadline = readStored(prefix + 'running', false) ? readStored(prefix + 'deadline', 0) : 0;
  private ticker = 0;
  private ui: ReturnType<typeof workspace>;

  constructor(root: HTMLElement) {
    if (!this.sequence?.length) {
      this.sequence = defaults();
      this.index = this.index === 2 ? 3 : this.index === 1 ? 1 : 0;
    }
    if (!this.sequence[this.index]) this.index = 0;
    this.ui = workspace(
      root,
      () => this.select(0),
      () => this.toggle(),
      () => this.select(this.index + 1),
      'timer_skip',
    );
    this.save();
    window.addEventListener('storage', (event) => {
      if (!event.key?.startsWith(prefix)) return;
      this.sequence = readStored(prefix + 'sequence', this.steps);
      this.index = readStored(prefix + 'phase', 0);
      this.duration = readStored(prefix + 'duration', this.steps[this.index].minutes * 60_000);
      this.remaining = readStored(prefix + 'remaining', this.duration);
      this.deadline = readStored(prefix + 'running', false)
        ? readStored(prefix + 'deadline', 0)
        : 0;
      this.arm();
      this.render();
    });
    this.refreshSettings();
  }

  get timingActive() {
    return this.deadline > Date.now();
  }
  timingStatus() {
    if (!this.timingActive) return [];
    const seconds = Math.ceil((this.deadline - Date.now()) / 1000);
    return [
      t(labels[this.steps[this.index].phase]) +
        ' ' +
        twoDigits(Math.floor(seconds / 60)) +
        ':' +
        twoDigits(seconds % 60),
    ];
  }
  private get steps() {
    return this.sequence!;
  }
  private save() {
    writeStored(prefix + 'sequence', this.steps);
    writeStored(prefix + 'phase', this.index);
    writeStored(prefix + 'remaining', this.remaining);
    writeStored(prefix + 'duration', this.duration);
    writeStored(prefix + 'running', Boolean(this.deadline));
    writeStored(prefix + 'deadline', this.deadline);
    this.arm();
  }
  private arm() {
    window.dispatchEvent(new Event('clockmods-timing-change'));
    const deadline = this.deadline;
    arm(
      this.name,
      deadline,
      () => {
        if (
          !readStored(prefix + 'running', !!this.deadline) ||
          readStored(prefix + 'deadline', this.deadline) !== deadline
        )
          return;
        const label = t(labels[this.steps[this.index].phase]);
        const seconds = Math.ceil(this.duration / 1000);
        this.select(this.index + 1);
        remind({
          id: this.name,
          title: t('pro_page_pomodoro'),
          phase: label,
          detail: twoDigits(Math.floor(seconds / 60)) + ':' + twoDigits(seconds % 60),
          dismissKey: 'pomodoro_dismiss',
          actionLabel: t('pomodoro_next'),
          action: () => this.startNext(),
        });
      },
      Date.now,
      undefined,
      { title: t('pomodoro_complete'), body: t(labels[this.steps[this.index].phase]) },
    );
  }

  private select(index: number) {
    dismissReminder(this.name);
    this.index = index % this.steps.length;
    this.deadline = 0;
    this.duration = this.steps[this.index].minutes * 60_000;
    this.remaining = this.duration;
    this.save();
    this.render();
  }

  startNext() {
    if (!this.deadline) this.toggle();
  }

  private toggle() {
    dismissReminder(this.name);
    if (this.deadline) {
      this.remaining = Math.max(0, this.deadline - Date.now());
      if (!this.remaining) return;
      this.deadline = 0;
    } else if (this.remaining > 0) {
      enableReminders();
      this.deadline = Date.now() + this.remaining;
    }
    this.save();
    this.render();
  }

  private render() {
    const seconds = Math.max(
      0,
      Math.ceil((this.deadline ? this.deadline - Date.now() : this.remaining) / 1000),
    );
    rollingTime(
      this.ui.display,
      twoDigits(Math.floor(seconds / 60)) + ':' + twoDigits(seconds % 60),
    );
    this.ui.phase.textContent = t(labels[this.steps[this.index].phase]);
    this.ui.update(!!this.deadline);
  }
  start() {
    this.stop();
    this.ticker = window.setInterval(() => this.render(), 200);
    this.render();
  }
  stop() {
    clearInterval(this.ticker);
  }
  refreshSettings() {
    this.ui.details.replaceChildren(
      button(t('pomodoro_edit_sequence'), () => this.editSequence(), 'sequence-chip'),
    );
    this.render();
  }

  private editSequence() {
    let draft = this.steps.map((step) => ({ ...step }));
    const { body, actions } = toolDialog(t('pomodoro_edit_sequence'), t('apply'), () => {
      this.sequence = draft;
      this.select(0);
    });
    const add = button(t('pomodoro_add_step'), () => {
      draft.push({ phase: 0, minutes: 25 });
      render();
    });
    actions.prepend(
      add,
      button(t('timer_reset'), () => {
        draft = defaults();
        render();
      }),
    );
    let dragged = -1;
    function move(from: number, to: number) {
      if (from < 0 || to < 0 || to >= draft.length || from === to) return;
      draft.splice(to, 0, draft.splice(from, 1)[0]);
      render();
    }
    function render() {
      add.disabled = draft.length >= 15;
      body.replaceChildren(
        ...draft.map((step, index) => {
          const row = element('div', 'sequence-step');
          row.dataset.phase = String(step.phase);
          const handle = iconButton(t('pomodoro_drag'), 'drag', () => {});
          handle.draggable = true;
          handle.ondragstart = () => {
            dragged = index;
          };
          handle.ondragend = () => {
            dragged = -1;
          };
          row.ondragover = (e) => e.preventDefault();
          row.ondrop = (e) => {
            e.preventDefault();
            move(dragged, index);
            dragged = -1;
          };
          handle.onkeydown = (e) => {
            if (!['ArrowUp', 'ArrowDown'].includes(e.key)) return;
            e.preventDefault();
            const target = Math.min(
              draft.length - 1,
              Math.max(0, index + (e.key === 'ArrowUp' ? -1 : 1)),
            );
            move(index, target);
            body.children[target].querySelector('button')?.focus();
          };
          handle.onpointerdown = (e) => {
            if (e.pointerType === 'mouse') return;
            handle.setPointerCapture(e.pointerId);
            handle.onpointerup = (up) => {
              const target = document
                .elementFromPoint(up.clientX, up.clientY)
                ?.closest('.sequence-step');
              if (target) move(index, Array.from(body.children).indexOf(target));
            };
          };
          const phase = element('select');
          phase.setAttribute('aria-label', t('pro_page_pomodoro'));
          labels.forEach((key, id) => phase.add(new Option(t(key), String(id))));
          phase.value = String(step.phase);
          phase.onchange = () => {
            step.phase = Number(phase.value);
            step.minutes = minutes[step.phase];
            render();
          };
          const duration = element('select');
          duration.setAttribute('aria-label', t('pomodoro_duration'));
          for (let n = 3; n <= 60; n++) duration.add(new Option(t('timer_minutes', n), String(n)));
          duration.value = String(step.minutes);
          duration.onchange = () => {
            step.minutes = Number(duration.value);
          };
          const remove = iconButton(t('pomodoro_remove_step'), 'remove', () => {
            draft.splice(index, 1);
            render();
          });
          remove.disabled = draft.length <= 2;
          row.append(handle, phase, duration, remove);
          return row;
        }),
      );
    }
    render();
  }
}
