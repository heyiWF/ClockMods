import { setScriptText } from '../format/script-text';
/**
 * Vertically-sliding label carousel used by the calendar grid cells and the
 * 宜/忌 footer.
 *
 * Ported from com.clockmods.ui.CalendarLabelCarouselView and
 * CalendarFooterCarouselView: each item is held for 3s, then slides up while the
 * next slides in over 200ms. A label wider than its cell pauses for 1s, moves
 * left once at 40px/s, pauses for another second, then advances vertically.
 * Permanent almanac lines instead use AlmanacLineView's repeating text belt.
 *
 * An item may name a `pinnedPrefix` — the 宜/忌 glyph that is the line's identity.
 * It is drawn bold and pinned at the left edge, and only the items after it
 * scroll: the glyph lives outside the strip that clips them, so it never slides
 * away with them. A line that fits keeps the glyph bold but stays centred as a
 * whole, exactly as CalendarFooterCarouselView draws it.
 */

import { pangu } from '../format/text-spacing';

const HOLD_MS = 3000;
const TRANSITION_MS = 200;
const SCROLL_SPEED = 40;
const SCROLL_PAUSE_MS = 1000;
const SCROLL_GAP_PX = 24;


/** Labels of at most this many characters never scroll (MAX_STATIC_CHARS). */
const MAX_STATIC_CHARS = 3;

export interface LabelItem {
  text: string;
  /** CSS colour; the footer colours 宜 green and 忌 red. */
  color?: string;
  /**
   * When set and `text` starts with it, this head is split off as the bold glyph
   * that stays pinned at the left edge while the rest scrolls past it.
   */
  pinnedPrefix?: string;
  /** Permanent almanac lines loop seamlessly; rotating footer items still advance. */
  continuous?: boolean;
}

/** One vertical transition for the visible grid, after every cycling cell has reached its tail. */
export class CalendarLabelTimeline {
  private readonly cells = new Map<LabelCarousel, number[]>();
  private timer?: number;
  private settlingUntil = 0;
  round = 0;

  update(cell: LabelCarousel, holds: number[]): void {
    this.cells.set(cell, holds);
    this.schedule();
  }

  leave(cell: LabelCarousel): void {
    if (!this.cells.delete(cell)) return;
    if (!this.cells.size) {
      this.round = 0;
      this.settlingUntil = 0;
    }
    this.schedule();
  }

  private schedule(): void {
    window.clearTimeout(this.timer);
    if (!this.cells.size) return;
    const hold = Math.max(...Array.from(this.cells.values(), holds => holds[this.round % holds.length]));
    this.timer = window.setTimeout(() => {
      this.round++;
      this.settlingUntil = performance.now() + TRANSITION_MS;
      for (const cell of this.cells.keys()) cell.advance();
      this.schedule();
    }, hold + Math.max(0, this.settlingUntil - performance.now()));
  }
}

export class LabelCarousel {
  private readonly viewport: HTMLElement;
  private readonly track: HTMLElement;
  private items: LabelItem[] = [];
  private index = 0;
  private active = false;
  private phaseHandle: number | null = null;
  private scrollFrame: number | null = null;
  private layoutFrame: number | null = null;
  private loopAnimation: Animation | null = null;
  private loopCopy: HTMLElement | null = null;
  private loopObserver?: ResizeObserver;
  private readonly textWidths = new WeakMap<HTMLElement, number>();

  constructor(viewport: HTMLElement, private readonly timeline?: CalendarLabelTimeline) {
    this.viewport = viewport;
    this.viewport.classList.add('label-carousel');
    this.viewport.classList.add('is-measuring');
    this.track = document.createElement('div');
    this.track.className = 'label-carousel-track';
    this.viewport.replaceChildren(this.track);
  }

  get isActive(): boolean {
    return this.active;
  }

  setItems(items: LabelItem[]): void {
    this.clearCycle();
    this.loopObserver?.disconnect();
    this.items = items;
    if (items.length < 2) this.timeline?.leave(this);
    this.index = 0;
    this.snapTrackToIndex();
    // The repeated first item lets the final item keep sliding in the same
    // direction. Once it arrives, the track snaps invisibly back to item zero.
    const lines = items.map((item) => this.createLine(item));
    if (items.length > 1) {
      const repeatedFirst = this.createLine(items[0]);
      repeatedFirst.setAttribute('aria-hidden', 'true');
      lines.push(repeatedFirst);
    }
    this.track.replaceChildren(...lines);
    if (this.active) this.observeLayout();
    this.viewport.classList.add('is-measuring');
    this.scheduleAfterLayout();
  }

  private observeLayout(): void {
    if (typeof ResizeObserver === 'undefined' || !this.items.length) return;
    this.loopObserver ??= new ResizeObserver(() => this.scheduleAfterLayout());
    this.loopObserver.observe(this.viewport);
    for (const line of Array.from(this.track.children).slice(0, this.items.length)) {
      this.loopObserver.observe(line.querySelector('.label-carousel-text')!);
    }
  }

  setActive(active: boolean): void {
    if (this.active === active) return;
    this.active = active;
    if (active) {
      this.observeLayout();
      this.scheduleAfterLayout();
    } else {
      this.loopObserver?.disconnect();
      this.timeline?.leave(this);
      this.clearCycle();
      this.index %= Math.max(1, this.items.length);
      this.snapTrackToIndex();
      this.resetItemTransforms();
      this.viewport.classList.remove('is-measuring');
    }
  }

  /** Called by the shared ticker; moves to the next item. */
  advance(): void {
    if (this.items.length < 2) return;
    this.clearCycle();
    this.index += 1;
    // A hidden incoming row may still have the alignment measured before a
    // resize, adaptive font sizing or font load. Resolve it before it enters
    // the viewport, including the clone used for the final-to-first slide.
    const incoming = this.track.children[this.index] as HTMLElement | undefined;
    if (incoming) this.measureLine(incoming);
    if (this.index === this.items.length) {
      this.measureLine(this.track.children[0] as HTMLElement);
    }
    this.track.style.transform = `translateY(${-this.index * 100}%)`;
    this.phaseHandle = window.setTimeout(() => {
      this.phaseHandle = null;
      if (this.index >= this.items.length) {
        // The visible clone and the real first item are identical. Flush the
        // transition-free reset before restoring the transition so the browser
        // cannot interpolate it as a downward slide.
        this.index = 0;
        this.snapTrackToIndex();
      }
      this.resetItemTransforms();
      if (this.active) this.scheduleCurrentItem();
    }, TRANSITION_MS);
  }

  destroy(): void {
    this.loopObserver?.disconnect();
    this.setActive(false);
    this.clearCycle();
  }

  private createLine(item: LabelItem): HTMLElement {
    const line = document.createElement('div');
    line.className = 'label-carousel-item';
    if (item.color) line.style.color = item.color;
    const displayText = pangu(item.text);
    const hint = item.pinnedPrefix ?? '';
    const pinned = hint.length > 0 && displayText.startsWith(hint)
      && displayText.length > hint.length;
    // Split, never rewritten: the two halves still read as the original line, so
    // the accessible text and the tests see 宜/忌 followed by its items.
    const body = pinned ? displayText.slice(hint.length) : displayText;
    if (pinned) {
      const pin = document.createElement('strong');
      pin.className = 'label-carousel-pin';
      // The hint's own trailing space collapses away inside the flex item; the
      // gap to the items is CSS, so it survives a hint that has no space at all.
      setScriptText(pin, hint);
      line.appendChild(pin);
    }
    // The strip is what clips the scrolling text; the pinned glyph sits outside
    // it, so a body scrolled to its tail can never slide over the glyph.
    const strip = document.createElement('span');
    strip.className = 'label-carousel-strip';
    const text = document.createElement('span');
    text.className = 'label-carousel-text';
    setScriptText(text, body);
    // Only labels longer than three characters need overflow measurement.
    if (this.timeline || body.trim().length > MAX_STATIC_CHARS) text.classList.add('can-scroll');
    strip.appendChild(text);
    line.appendChild(strip);
    return line;
  }

  private scheduleCurrentItem(): void {
    this.clearCycle();
    const line = this.track.children[this.index] as HTMLElement | undefined;
    if (!line) return;
    const inner = line.querySelector<HTMLElement>('.label-carousel-text');
    if (!inner) return;

    const overflow = this.measureLine(line);
    if (overflow === 0) {
      if (!this.timeline && this.items.length > 1) {
        this.phaseHandle = window.setTimeout(() => this.advance(), HOLD_MS);
      }
      return;
    }

    if (this.items.length === 1 && this.items[0].continuous) {
      this.startContinuousLoop(inner);
      return;
    }
    const scrollMs = Math.ceil((overflow / SCROLL_SPEED) * 1000);
    this.phaseHandle = window.setTimeout(() => {
      this.phaseHandle = null;
      inner.style.transition = `transform ${scrollMs}ms linear`;
      this.scrollFrame = requestAnimationFrame(() => {
        this.scrollFrame = null;
        inner.style.transform = `translateX(${-overflow}px)`;
      });
      // Grid cells keep the final glyph visible until their shared vertical transition.
      if (this.timeline) return;
      this.phaseHandle = window.setTimeout(() => {
        this.phaseHandle = null;
        if (this.items.length > 1) {
          this.advance();
        } else {
          this.resetItemTransforms();
          if (this.active) this.scheduleCurrentItem();
        }
      }, Math.max(HOLD_MS - SCROLL_PAUSE_MS, scrollMs + SCROLL_PAUSE_MS));
    }, SCROLL_PAUSE_MS);
  }

  private startContinuousLoop(inner: HTMLElement): void {
    const width = this.textWidths.get(inner) ?? 0;
    const gap = Math.max(SCROLL_GAP_PX, (parseFloat(getComputedStyle(inner).fontSize) || 16) * 1.5);
    const distance = width + gap;
    const duration = SCROLL_PAUSE_MS + Math.ceil(distance / SCROLL_SPEED * 1000);
    const copy = document.createElement('span');
    copy.className = 'label-carousel-repeat';
    setScriptText(copy, inner.textContent ?? '');
    copy.setAttribute('aria-hidden', 'true');
    copy.style.left = distance + 'px';
    inner.append(copy);
    this.loopCopy = copy;
    // At the iteration boundary the copy is exactly where the original starts.
    // Resetting animation time therefore changes no visible pixels.
    this.loopAnimation = inner.animate([
      { transform: 'translateX(0)', offset: 0 },
      { transform: 'translateX(0)', offset: SCROLL_PAUSE_MS / duration },
      { transform: 'translateX(' + -distance + 'px)', offset: 1 },
    ], { duration, iterations: Infinity, easing: 'linear' });
  }

  private scheduleAfterLayout(): void {
    if (this.layoutFrame !== null) return;
    let completed=false;
    const handle = requestAnimationFrame(() => {
      completed=true;
      this.layoutFrame = null;
      this.clearCycle();
      const lines = [...this.track.querySelectorAll<HTMLElement>('.label-carousel-item')];
      const holds = lines.map(line => Math.max(HOLD_MS, 2 * SCROLL_PAUSE_MS + Math.ceil(this.measureLine(line) * 1000 / SCROLL_SPEED)));
      if (this.active && this.timeline && this.items.length > 1) {
        this.index = this.timeline.round % this.items.length;
        this.timeline.update(this, holds.slice(0, this.items.length));
      } else {
        this.index %= Math.max(1, this.items.length);
      }
      this.snapTrackToIndex();
      this.resetItemTransforms();
      this.viewport.classList.remove('is-measuring');
      if(this.active) this.scheduleCurrentItem();
    });
    this.layoutFrame=completed?null:handle;
  }

  /**
   * How far the body of a line overruns the room it has. The room is the strip
   * rather than the whole line, so a pinned glyph's width is already taken out
   * of it — which is what keeps the glyph on screen once the body starts moving.
   */
  private measureLine(line: HTMLElement): number {
    const strip = line.querySelector<HTMLElement>('.label-carousel-strip');
    const inner = line.querySelector<HTMLElement>('.label-carousel-text');
    if (!strip || !inner) return 0;
    inner.style.paddingInlineEnd = '0px';
    // Measure against the row's full capacity, not the strip's current flex
    // width: that width itself changes when is-scrolling is toggled.
    const pin = line.querySelector<HTMLElement>('.label-carousel-pin');
    const pinWidth = pin ? pin.getBoundingClientRect().width
      + (parseFloat(getComputedStyle(pin).marginInlineEnd) || 0) : 0;
    const available = line.clientWidth > 0 ? Math.max(0, line.clientWidth - pinWidth) : strip.clientWidth;
    this.textWidths.set(inner, inner.getBoundingClientRect().width || inner.scrollWidth);
    const difference = inner.scrollWidth - available;
    // scrollWidth/clientWidth round to integer pixels. Subpixel rounding alone
    // must not switch an otherwise fitting date to left alignment.
    const overflow = inner.classList.contains('can-scroll') && difference > 1 ? difference : 0;
    line.classList.toggle('is-scrolling', overflow > 0);
    if (this.timeline) return overflow;
    if (overflow > 0) inner.style.paddingInlineEnd = SCROLL_GAP_PX + 'px';
    return overflow>0 ? overflow+SCROLL_GAP_PX : 0;
  }

  private snapTrackToIndex(): void {
    this.track.style.transition = 'none';
    this.track.style.transform = this.index ? `translateY(${-this.index * 100}%)` : 'translateY(0)';
    void this.track.offsetHeight;
    this.track.style.transition = '';
  }

  private resetItemTransforms(): void {
    for (const inner of this.track.querySelectorAll<HTMLElement>('.label-carousel-text')) {
      inner.style.transition = 'none';
      inner.style.transform = 'translateX(0)';
    }
    void this.track.offsetHeight;
    for (const inner of this.track.querySelectorAll<HTMLElement>('.label-carousel-text')) {
      inner.style.transition = '';
    }
  }

  private clearCycle(): void {
    this.loopAnimation?.cancel();
    this.loopAnimation = null;
    this.loopCopy?.remove();
    this.loopCopy = null;
    if (this.phaseHandle !== null) {
      clearTimeout(this.phaseHandle);
      this.phaseHandle = null;
    }
    if (this.scrollFrame !== null) {
      cancelAnimationFrame(this.scrollFrame);
      this.scrollFrame = null;
    }
    if (this.layoutFrame !== null) {
      cancelAnimationFrame(this.layoutFrame);
      this.layoutFrame = null;
    }
  }
}

export { TRANSITION_MS as LABEL_TRANSITION_MS, HOLD_MS as LABEL_HOLD_MS };
