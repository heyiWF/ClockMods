import { motionEnabled, toolEasing } from './tool-motion';
import { materialIcon } from './material-icons';
import { t } from '../core/i18n';
import { setAlignedTime } from './clock-face';

export function element<K extends keyof HTMLElementTagNameMap>(
  tag: K,
  className = '',
  text = '',
): HTMLElementTagNameMap[K] {
  const node = document.createElement(tag);
  node.className = className;
  node.textContent = text;
  return node;
}

export function button(label: string, action: () => void, style = 'm3-button m3-button--outlined') {
  const node = element('button', style, label);
  node.type = 'button';
  if (!node.classList.contains('m3-button')) node.classList.add('m3-interactive');
  node.onclick = action;
  return node;
}

const toolIcons = {
  reset: 'tool_ic_reset', skip: 'tool_ic_skip', lap: 'tool_ic_flag',
  play: 'tool_ic_play', pause: 'tool_ic_pause', remove: 'sequence_remove',
  close: 'widget_config_close', drag: 'sequence_drag',
} as const;

export function iconButton(label: string, icon: keyof typeof toolIcons, action: () => void) {
  const node = button('', action, 'tool-icon');
  node.setAttribute('aria-label', label);
  node.title = label;
  node.dataset.icon = icon === 'close' ? 'remove' : icon;
  node.append(materialIcon(toolIcons[icon]));
  return node;
}

export function field(label: string, control: HTMLElement) {
  const wrapper = element('label', 'tool-field');
  wrapper.append(element('span', '', label), control);
  return wrapper;
}

export function toolDialog(title: string, confirm: string, apply: () => boolean | void) {
  const dialog = element('dialog', 'timer-dialog tool-dialog');
  dialog.setAttribute('aria-label', title);
  const body = element('div', 'tool-dialog-body');
  const actions = element('div', 'timer-dialog-actions');
  const save = button(
    confirm,
    () => {
      if (apply() !== false) dialog.close();
    },
    'm3-button m3-button--filled',
  );
  save.dataset.dialogConfirm = '';
  const cancel = button(t('cancel'), () => dialog.close(), 'm3-button m3-button--text');
  const heading = element('h2', '', title);
  actions.append(cancel, save);
  dialog.append(heading, body, actions);
  dialog.addEventListener('close', () => dialog.remove());
  document.body.append(dialog);
  dialog.showModal();
  return { dialog, body, actions, save, cancel, heading };
}

export function workspace(
  root: HTMLElement,
  reset: () => void,
  toggle: () => void,
  extra: () => void,
  extraKey: string,
) {
  root.classList.add('timer-page');
  const layout = element('div', 'tool-workspace');
  const face = element('div', 'tool-face');
  const display = element('div', 'timer-display');
  const phase = element('div', 'timer-phase');
  face.append(phase, display);
  const panel = element('div', 'tool-panel');
  const details = element('div', 'tool-details');
  const actions = element('div', 'timer-actions');
  const resetButton = iconButton(t('timer_reset'), 'reset', reset);
  const play = button('', toggle, 'tool-toggle');
  const playGlyph = materialIcon(toolIcons.play);
  const playLabel = element('span');
  play.append(playGlyph, playLabel);
  const extraButton = iconButton(t(extraKey), extraKey === 'timer_skip' ? 'skip' : 'lap', extra);
  resetButton.dataset.act = 'reset';
  play.dataset.act = 'toggle';
  extraButton.dataset.act = extraKey === 'timer_skip' ? 'skip' : 'lap';
  actions.append(resetButton, play, extraButton);
  panel.append(details, actions);
  layout.append(face, panel);
  root.replaceChildren(layout);
  function update(running: boolean, secondary = true) {
    play.dataset.icon = running ? 'pause' : 'play';
    const label = t(running ? 'timer_pause' : 'timer_start');
    if (playLabel.textContent !== label) {
      playLabel.textContent = label;
      playGlyph.querySelector('use')!.setAttribute('href', './icons/ultimate.svg#' + toolIcons[running ? 'pause' : 'play']);
    }
    resetButton.hidden = extraButton.hidden = !secondary;
    resetButton.inert = extraButton.inert = !secondary;
    for (const [control, label] of [
      [resetButton, 'timer_reset'],
      [extraButton, extraKey],
    ] as const) {
      control.title = t(label);
      control.setAttribute('aria-label', t(label));
    }
  }
  return { display, phase, details, update };
}

export function rollingTime(node: HTMLElement, value: string) {
  if (node.dataset.value === value) return;
  const previous = node.dataset.value;
  node.dataset.value = value;
  if (previous?.length !== value.length) {
    node.replaceChildren(...Array.from(value, () => element('span', 'tool-digit')));
  }
  Array.from(value).forEach((digit, i) => {
    if (previous?.[i] === digit && previous.length === value.length) return;
    const slot = node.children[i] as HTMLElement;
    if (digit === ':') setAlignedTime(slot, digit);
    else {
      const incoming = element('span', '', digit);
      slot.replaceChildren(incoming);
      if (previous?.length === value.length && motionEnabled() && incoming.animate) {
        const old = element('span', 'outgoing-digit');
        old.dataset.digit = previous[i];
        old.setAttribute('aria-hidden', 'true');
        slot.append(old);
        const slide = { duration: 240, easing: toolEasing };
        const fade = { duration: 160, easing: toolEasing };
        incoming.animate([{ transform: 'translateY(100%)' }, { transform: 'none' }], slide);
        incoming.animate([{ opacity: 0 }, { opacity: 1 }], fade);
        old.animate([{ opacity: 1 }, { opacity: 0 }], fade);
        old.animate([{ transform: 'none' }, { transform: 'translateY(-100%)' }], slide)
          .onfinish = () => old.remove();
      }
    }
  });
}

export function readStored<T>(key: string, fallback: T): T {
  try {
    return JSON.parse(localStorage.getItem(key) ?? 'null') ?? fallback;
  } catch {
    return fallback;
  }
}
export function writeStored(key: string, value: unknown) {
  try {
    localStorage.setItem(key, JSON.stringify(value));
  } catch {
    /* Private browsing. */
  }
}
