/** Compose tween() uses FastOutSlowInEasing. */
export const toolEasing = 'cubic-bezier(.4, 0, .2, 1)';
export const motionEnabled = () => !window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;

export function rowPositions(list: HTMLElement): Map<Element, number> {
  if (!motionEnabled() || !list.clientHeight) return new Map();
  return new Map(Array.from(list.children, row => [row, row.getBoundingClientRect().top]));
}

const placements = new WeakMap<Element, Animation>();

export function animateRows(list: HTMLElement, before: Map<Element, number>, dragged?: Element, duration = 200) {
  for (const row of list.children) {
    const oldTop = before.get(row);
    if (oldTop === undefined || row === dragged) continue;
    placements.get(row)?.cancel();
    const distance = oldTop - row.getBoundingClientRect().top;
    if (Math.abs(distance) < 1 || !row.animate) continue;
    placements.set(row, row.animate(
      [{ transform: 'translateY(' + distance + 'px)' }, { transform: 'none' }],
      { duration, easing: toolEasing },
    ));
  }
}
