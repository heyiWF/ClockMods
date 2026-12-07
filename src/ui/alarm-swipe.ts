import { t } from '../core/i18n';
import { materialIcon } from './material-icons';
import { button, element } from './tool-controls';
import { motionEnabled, toolEasing } from './tool-motion';

function showResult(x: number, y: number, label: string) {
  if (document.querySelector('.alarm-ringing[open]')) return;
  document.querySelector<HTMLDialogElement>('.swipe-result[open]')?.close();
  const result = element('dialog', 'swipe-result');
  const message = element('span', '', label);
  result.setAttribute('aria-label', label);
  message.setAttribute('role', 'status');
  result.addEventListener('close', () => result.remove(), { once: true });
  result.append(message);
  document.body.append(result);
  result.showModal();
  if (motionEnabled()) {
    const radius = Math.hypot(Math.max(x, innerWidth - x), Math.max(y, innerHeight - y));
    const circle = (r: number) => `circle(${r}px at ${x}px ${y}px)`;
    result.animate?.([{clipPath: circle(0)}, {clipPath: circle(radius)}], {duration: 500, easing: toolEasing});
    message.animate?.([{opacity: 0}, {opacity: 1}], {duration: 300, delay: 250, fill: 'backwards', easing: toolEasing});
  }
  window.setTimeout(() => { if (result.open) result.close(); }, 2000);
}

export function bindAlarmSwipe(actions: HTMLElement, dismiss: HTMLButtonElement, minutes?: number) {
  const [left, right] = Array.from(actions.children) as HTMLButtonElement[];
  const handle = button('', () => hintAt(dismiss), 'swipe-handle');
  handle.append(materialIcon('ic_alarm_filled'));
  handle.setAttribute('aria-label', t('alarm_swipe_hint'));
  const hint = element('p', 'swipe-hint', t('alarm_swipe_hint'));
  actions.classList.add('swipe-actions');
  actions.insertBefore(handle, right);
  let pointer: {id: number; x: number; y: number} | undefined;
  let bounce: Animation | undefined;
  const center = (node: HTMLElement) => {
    const rect = node.getBoundingClientRect();
    return rect.left + rect.width / 2;
  };
  function hintAt(target: HTMLButtonElement) {
    hint.classList.add('is-visible');
    bounce?.cancel();
    if (!motionEnabled()) return;
    const offset = .35 * (center(target) - center(handle));
    bounce = handle.animate?.([{translate:'0'}, {translate:offset + 'px'}, {translate:'0'}], {duration:500, easing:'ease-in-out'});
  }
  for (const target of [left, right]) {
    const name = target.textContent!;
    target.setAttribute('aria-label', name);
    for (const child of Array.from(target.childNodes)) {
      if (child.nodeType === Node.TEXT_NODE) child.remove();
    }
    // Physical taps teach the drag. Keyboard and assistive technology can activate directly.
    target.addEventListener('click', event => {
      if (event.detail > 0) {
        event.stopImmediatePropagation();
        hintAt(target);
        return;
      }
      const rect = target.getBoundingClientRect();
      const label = target === dismiss ? t('alarm_swipe_stopped') : minutes ? t('alarm_swipe_snoozed', minutes) : name;
      queueMicrotask(() => showResult(rect.left + rect.width / 2, rect.top + rect.height / 2, label));
    }, {capture:true});
  }
  function reset() {
    const id = pointer?.id;
    pointer = undefined;
    if (id !== undefined && actions.hasPointerCapture(id)) actions.releasePointerCapture(id);
    actions.classList.remove('is-dragging');
    handle.style.scale = '';
    for (const target of [left, right]) {
      target.style.removeProperty('--fraction');
      target.classList.remove('at-target');
    }
  }
  function fractionAt(x: number) {
    const dx = x - pointer!.x;
    const target = dx < 0 ? left : right;
    const distance = Math.abs(center(target) - center(handle)) - target.offsetWidth / 3;
    const fraction = Math.min(1, Math.abs(dx) / Math.max(1, distance));
    return {target, fraction};
  }
  actions.onpointerdown = event => {
    if (pointer) { reset(); return; }
    if (event.button !== 0 || !event.isPrimary || !handle.contains(event.target as Node)) return;
    bounce?.cancel();
    pointer = {id:event.pointerId, x:event.clientX, y:event.clientY};
    actions.setPointerCapture(event.pointerId);
    actions.classList.add('is-dragging');
  };
  actions.onpointermove = event => {
    if (event.pointerId !== pointer?.id) return;
    const {target, fraction} = fractionAt(event.clientX);
    handle.style.scale = String(1 - fraction);
    for (const side of [left, right]) {
      side.style.setProperty('--fraction', String(side === target ? fraction : 0));
      side.classList.toggle('at-target', side === target && fraction > .5);
    }
  };
  actions.onpointerup = event => {
    if (event.pointerId !== pointer?.id) return;
    const {target, fraction} = fractionAt(event.clientX);
    const tap = Math.hypot(event.clientX - pointer.x, event.clientY - pointer.y) < 10;
    const rect = actions.getBoundingClientRect();
    reset();
    if (fraction === 1 && event.clientY >= rect.top && event.clientY <= rect.bottom) target.click();
    else if (tap) hintAt(dismiss);
  };
  actions.onlostpointercapture = actions.onpointercancel = event => {
    if (event.pointerId === pointer?.id) reset();
  };
  handle.onkeydown = event => {
    if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return;
    event.preventDefault();
    (event.key === 'ArrowLeft' ? left : right).click();
  };
  return hint;
}
