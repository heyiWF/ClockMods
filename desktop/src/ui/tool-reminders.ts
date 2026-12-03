import { alarmControls } from './alarm-settings';
import { intlLocale, t } from '../core/i18n';
import { prefs } from '../core/prefs';
import { readAlarmTone } from '../core/background-store';
import { isDesktop, syncTimer, type NativeAlert } from '../desktop/bridge';
import { notify, requestNotificationPermission } from './notifications';
import { primeAudio, vibrate, startAlarmTone } from './sound';
import { button, element } from './tool-controls';

const nativeDeadlines = new Map<string, { deadline: number; fire: () => void }>();
function nativeAlert(event: Event) {
  const alert = (event as CustomEvent<NativeAlert>).detail;
  const saved = nativeDeadlines.get(alert.kind);
  if (saved?.deadline === alert.deadline) {
    nativeDeadlines.delete(alert.kind);
    clearTimeout(deadlines.get(alert.kind));
    deadlines.delete(alert.kind);
    saved.fire();
  }
}

export function enableReminders() {
  primeAudio();
  void requestNotificationPermission();
}

// Rendering stops when navigating away. Deadlines live independently of the visible page.
const deadlines = new Map<string, number>();
export function arm(
  id: string,
  deadline: number,
  fire: () => void,
  now = Date.now,
  confirmed?: (deadline: number) => void,
  description?: { title: string; body: string },
) {
  clearTimeout(deadlines.get(id));
  deadlines.delete(id);
  if (isDesktop()) {
    window.addEventListener('clockmods-alert', nativeAlert);
    const entry = { deadline, fire };
    if (deadline) nativeDeadlines.set(id, entry);
    else nativeDeadlines.delete(id);
    if (!deadline || deadline > now()) {
      void syncTimer(id, deadline || null, description).then((saved) => {
        if (!deadline || nativeDeadlines.get(id) !== entry) return;
        if (typeof saved === 'number') confirmed?.(saved);
        else check(); // IPC failure: keep the in-window reminder alive.
      });
      return;
    }
  } else if (deadline) confirmed?.(deadline);
  if (!deadline) return;
  function check() {
    const delay = deadline - now();
    if (delay <= 0) {
      nativeDeadlines.delete(id);
      deadlines.delete(id);
      if (navigator.locks) void navigator.locks.request('clockmods:' + id, fire);
      else fire();
    } else deadlines.set(id, window.setTimeout(check, Math.min(delay, 2_147_000_000)));
  }
  deadlines.set(
    id,
    window.setTimeout(check, Math.max(0, Math.min(deadline - now(), 2_147_000_000))),
  );
}

interface Reminder {
  id: string;
  title: string;
  detail: string;
  actionLabel?: string;
  action?: () => void;
  vibrate?: boolean;
  tone?: string;
  phase?: string;
  dismissKey?: string;
  expires?: number;
}
const queue: Reminder[] = [];
const notifications = new Map<string, Notification>();
let current: Reminder | undefined;
let stop: (() => void) | undefined;
let timeout = 0;
let updateClock = 0;
let vibrationTick = 0;
let volumeTick = 0;
const sessionKey = 'clockmods.ringing';

function saveRinging() {
  try {
    sessionStorage.setItem(sessionKey, JSON.stringify(current ? [current, ...queue] : queue));
  } catch {
    /* Storage unavailable. */
  }
}

/** A reload must keep the sound, its deadline and its snooze/next-phase action together. */
export function restoreReminders(action: (id: string) => void) {
  let saved: Reminder[] = [];
  try {
    saved = JSON.parse(sessionStorage.getItem(sessionKey) ?? '[]');
  } catch {
    return;
  }
  if (!Array.isArray(saved)) return;
  for (const reminder of saved) {
    if (!reminder || !reminder.expires || reminder.expires <= Date.now()) continue;
    if (reminder.actionLabel) reminder.action = () => action(reminder.id);
    queue.push(reminder);
  }
  showNext();
}

export function dismissReminder(id: string) {
  notifications.get(id)?.close();
  notifications.delete(id);
  for (let i = queue.length - 1; i >= 0; i--) if (queue[i].id === id) queue.splice(i, 1);
  if (current?.id !== id) {
    saveRinging();
    return;
  }
  clearTimeout(timeout);
  clearInterval(updateClock);
  clearInterval(vibrationTick);
  clearInterval(volumeTick);
  stop?.();
  vibrate(0);
  current = undefined;
  const layer = document.getElementById('alarm-layer');
  if (layer) {
    layer.querySelector('dialog')?.close();
    layer.hidden = true;
    layer.replaceChildren();
    window.dispatchEvent(new Event('clockmods-timing-change'));
  }
  saveRinging();
  showNext();
}

export function remind(reminder: Reminder) {
  reminder.expires = Date.now() + 600_000;
  queue.push(reminder);
  saveRinging();
  const notification = isDesktop()
    ? undefined
    : notify(reminder.title, reminder.detail, reminder.id);
  if (notification) {
    notification.onclick = () => window.focus();
    notifications.set(reminder.id, notification);
  }
  showNext();
}

function showNext() {
  if (current || !queue.length) return;
  const reminder = queue.shift()!;
  current = reminder;
  saveRinging();
  const layer = document.getElementById('alarm-layer');
  if (reminder.vibrate !== false) {
    vibrate([500, 500, 500]);
    vibrationTick = window.setInterval(() => vibrate([500, 500, 500]), 2000);
  }
  const settings = alarmControls();
  const alarm = reminder.id.startsWith('alarm-');
  const ramp = alarm && settings.ramp;
  const low = ramp ? settings.low / 100 : 1;
  const high = ramp ? settings.high / 100 : 1;
  stop = undefined;
  if (reminder.tone !== 'silent') {
    if (reminder.tone === 'file') {
      void readAlarmTone(reminder.id)
        .then(async (blob) => {
          if (current !== reminder) return;
          if (!blob) throw new Error('Missing ringtone');
          const url = URL.createObjectURL(blob);
          const audio = new Audio(url);
          audio.loop = true;
          audio.volume = low;
          if (high !== low) {
            const start = performance.now();
            volumeTick = window.setInterval(() => {
              const progress = Math.min(1, (performance.now() - start) / 20_000);
              audio.volume = low + (high - low) * progress;
              if (progress === 1) clearInterval(volumeTick);
            }, 200);
          }
          stop = () => {
            audio.pause();
            URL.revokeObjectURL(url);
          };
          await audio.play();
        })
        .catch(() => {
          if (current === reminder) {
            stop?.();
            stop = startAlarmTone(low, high);
          }
        });
    } else stop = startAlarmTone(low, high);
  }
  timeout = window.setTimeout(
    () => dismissReminder(reminder.id),
    Math.max(0, (reminder.expires ?? Date.now()) - Date.now()),
  );
  if (!layer) return;
  const panel = element('dialog', 'alarm-ringing');
  panel.setAttribute('aria-label', reminder.title);
  panel.oncancel = (e) => {
    e.preventDefault();
    dismissReminder(reminder.id);
  };
  const dismiss = button(
    t(reminder.dismissKey ?? 'alarm_dismiss'),
    () => dismissReminder(reminder.id),
    'm3-button m3-button--filled',
  );
  const center = element('div', 'alert-center');
  const detail = element('div', 'alert-detail', reminder.detail);
  if (reminder.phase) center.append(element('div', 'alert-phase', reminder.phase));
  if (alarm) {
    const formatter = new Intl.DateTimeFormat(intlLocale(), {
      hour: '2-digit',
      minute: '2-digit',
      hour12: !prefs.isUse24Hour(),
    });
    const tick = () => {
      detail.textContent = formatter.format(Date.now());
    };
    tick();
    updateClock = window.setInterval(tick, 1000);
  }
  center.append(detail);
  panel.append(element('h2', '', reminder.title), center);
  const actions = element('div', 'ring-actions');
  if (reminder.action && reminder.actionLabel)
    actions.append(
      button(reminder.actionLabel, () => {
        dismissReminder(reminder.id);
        reminder.action?.();
      }),
    );
  if ((alarm && settings.swap && Math.random() < 0.5) || reminder.id === 'pomodoro')
    actions.prepend(dismiss);
  else actions.append(dismiss);
  if (alarm && settings.swipe && actions.children.length === 2) {
    const [left, right] = Array.from(actions.children) as HTMLButtonElement[];
    const handle = button('◉', () => {}, 'swipe-handle');
    handle.setAttribute('aria-label', t('alarm_swipe_hint'));
    actions.classList.add('swipe-actions');
    actions.insertBefore(handle, right);
    let origin = 0;
    handle.onpointerdown = (e) => {
      origin = e.clientX;
      handle.setPointerCapture(e.pointerId);
    };
    handle.onpointermove = (e) => {
      if (!handle.hasPointerCapture(e.pointerId)) return;
      const max = actions.clientWidth / 3;
      handle.style.transform =
        'translateX(' + Math.max(-max, Math.min(max, e.clientX - origin)) + 'px)';
    };
    handle.onpointerup = (e) => {
      handle.style.transform = '';
      const travel = e.clientX - origin;
      if (Math.abs(travel) > actions.clientWidth * 0.22) (travel < 0 ? left : right).click();
    };
    handle.onpointercancel = () => {
      handle.style.transform = '';
    };
    handle.onkeydown = (e) => {
      if (e.key === 'ArrowLeft') left.click();
      if (e.key === 'ArrowRight') right.click();
    };
  }
  if (alarm && settings.volumeKeys && reminder.action) {
    panel.onkeydown = (event) => {
      if (
        !['AudioVolumeUp', 'AudioVolumeDown', 'AudioVolumeMute'].includes(event.key) ||
        event.repeat
      )
        return;
      event.preventDefault();
      dismissReminder(reminder.id);
      reminder.action?.();
    };
  }
  panel.append(actions);
  layer.replaceChildren(panel);
  layer.hidden = false;
  window.dispatchEvent(new Event('clockmods-timing-change'));
  panel.showModal();
  dismiss.focus();
}
