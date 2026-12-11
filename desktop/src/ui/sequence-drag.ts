import { animateRows, motionEnabled, rowPositions, toolEasing } from './tool-motion';

/** Keep the lifted phase under the pointer while its neighbours move to their new slots. */
export function bindSequenceDrag(list: HTMLElement, reorder: (from: number, to: number) => void) {
  let drag: { row: HTMLElement; pointer: number; original: number; grab: number; y: number } | undefined;
  let frame = 0;
  const rows = () => Array.from(list.children) as HTMLElement[];

  function move(row: HTMLElement, target: number) {
    const siblings = rows();
    const from = siblings.indexOf(row);
    if (from < 0 || target < 0 || target >= siblings.length || from === target) return;
    const before = rowPositions(list);
    reorder(from, target);
    list.insertBefore(row, target < from ? siblings[target] : siblings[target].nextElementSibling);
    animateRows(list, before, drag?.row, 170);
  }

  function track() {
    if (!drag) return;
    const { row, y, grab } = drag;
    row.style.transform = '';
    const bounds = row.getBoundingClientRect();
    const center = y - grab + bounds.height / 2;
    const siblings = rows();
    const index = siblings.indexOf(row);
    // Layout positions stay stable while neighbours animate over their new slots.
    const offset = bounds.top - row.offsetTop;
    let target = index;
    for (const [i, sibling] of siblings.entries()) {
      const top = sibling.offsetTop + offset;
      if ((i > index && center >= top) || (i < index && center <= top + sibling.offsetHeight && target === index)) target = i;
    }
    move(row, target);
    row.style.transform = 'translateY(' + (y - grab - row.getBoundingClientRect().top) + 'px)';
  }

  function scrollEdge() {
    if (!drag) return;
    if (!list.isConnected) { finish(true); return; }
    const rect = list.getBoundingClientRect();
    const edge = Math.min(40, rect.height / 4);
    const delta = Math.max(0, drag.y - rect.bottom + edge) - Math.max(0, rect.top + edge - drag.y);
    if (delta) {
      const previous = list.scrollTop;
      list.scrollTop += Math.max(-12, Math.min(12, delta / 3));
      if (list.scrollTop !== previous) track();
    }
    frame = requestAnimationFrame(scrollEdge);
  }

  function finish(cancel: boolean) {
    if (!drag) return;
    cancelAnimationFrame(frame);
    const {row, original, pointer} = drag;
    const top = row.getBoundingClientRect().top;
    if (cancel) move(row, original);
    drag = undefined;
    if (list.hasPointerCapture(pointer)) list.releasePointerCapture(pointer);
    row.classList.remove('is-dragging');
    row.style.transform = '';
    const delta = top - row.getBoundingClientRect().top;
    if (delta && motionEnabled()) row.animate?.(
      [{transform: 'translateY(' + delta + 'px)'}, {transform: 'none'}],
      {duration: 180, easing: toolEasing},
    );
  }

  list.addEventListener('pointerdown', event => {
    const handle = (event.target as Element).closest<HTMLElement>('[data-icon=drag]');
    if (drag || !handle || event.button !== 0 || !event.isPrimary) return;
    const row = handle.closest<HTMLElement>('.sequence-step')!;
    event.preventDefault();
    handle.focus({preventScroll: true});
    const grab = event.clientY - row.getBoundingClientRect().top;
    drag = {row, pointer: event.pointerId, original: rows().indexOf(row), grab, y: event.clientY};
    list.setPointerCapture(event.pointerId);
    row.getAnimations?.().forEach(a => a.cancel());
    row.classList.add('is-dragging');
    track();
    frame = requestAnimationFrame(scrollEdge);
  });
  list.addEventListener('pointermove', event => {
    if (event.pointerId !== drag?.pointer) return;
    drag.y = event.clientY;
    track();
  });
  list.addEventListener('pointerup', event => {
    if (event.pointerId !== drag?.pointer) return;
    drag.y = event.clientY;
    track();
    finish(false);
  });
  list.addEventListener('lostpointercapture', event => { if (event.pointerId === drag?.pointer) finish(true); });
  list.addEventListener('pointercancel', event => { if (event.pointerId === drag?.pointer) finish(true); });
  list.closest('dialog')?.addEventListener('close', () => finish(true));
  list.addEventListener('keydown', event => {
    const handle = (event.target as Element).closest<HTMLElement>('[data-icon=drag]');
    if (event.key === 'Escape' && drag) { event.preventDefault(); finish(true); return; }
    if (!handle || (event.key !== 'ArrowUp' && event.key !== 'ArrowDown')) return;
    const row = handle.closest<HTMLElement>('.sequence-step')!;
    event.preventDefault();
    move(row, rows().indexOf(row) + (event.key === 'ArrowUp' ? -1 : 1));
    handle.focus();
  });
}
