import { motionEnabled, toolEasing } from '../ui/tool-motion';
import type { Page } from '../app/router';
import { t } from '../core/i18n';
import { twoDigits } from '../format/time-formatter';
import { StopwatchDisplay } from '../ui/stopwatch-display';
import { setAlignedTime } from '../ui/clock-face';
import { element, readStored, workspace, writeStored } from '../ui/tool-controls';

function format(ms: number) {
  const cs = Math.floor(ms / 10);
  const hours = Math.floor(cs / 360000);
  return (
    (hours ? hours + ':' : '') +
    twoDigits(Math.floor(cs / 6000) % 60) +
    ':' +
    twoDigits(Math.floor(cs / 100) % 60) +
    '.' +
    twoDigits(cs % 100)
  );
}

const prefix = 'pro_stopwatch.';
export class StopwatchPage implements Page {
  readonly name = 'stopwatch';
  readonly immersive = false;
  private accumulated = Math.max(0, readStored(prefix + 'accumulated', 0));
  private running = readStored(prefix + 'running', false);
  private started = performance.now();
  private laps = readStored<number[]>(prefix + 'laps', []);
  private ticker = 0;
  private ui: ReturnType<typeof workspace>;
  private display: StopwatchDisplay;
  private header = element('div', 'lap-header');
  private list = element('ol', 'stopwatch-laps');

  constructor(root: HTMLElement) {
    if (this.running) {
      const wall = readStored(prefix + 'started_wall', Date.now());
      this.accumulated += Math.max(0, Date.now() - wall);
      this.persist();
    }
    window.addEventListener('storage', (event) => {
      if (!event.key?.startsWith(prefix)) return;
      this.running = readStored(prefix + 'running', false);
      this.accumulated = Math.max(0, readStored(prefix + 'accumulated', 0));
      this.started = performance.now();
      if (this.running)
        this.accumulated += Math.max(
          0,
          Date.now() - readStored(prefix + 'started_wall', Date.now()),
        );
      this.laps = readStored(prefix + 'laps', []);
      this.refreshSettings();
      if (root.classList.contains('is-active')) this.start();
      window.dispatchEvent(new Event('clockmods-timing-change'));
    });
    this.ui = workspace(
      root,
      () => this.reset(),
      () => this.toggle(),
      () => this.lap(),
      'stopwatch_lap',
    );
    this.display = new StopwatchDisplay(this.ui.display);
    this.ui.phase.hidden = true;
    this.ui.details.classList.add('lap-panel');
    this.ui.details.append(this.header, this.list);
    this.refreshSettings();
  }
  get timingActive() {
    return this.running;
  }
  timingStatus() {
    return this.running
      ? [t('pro_page_stopwatch') + ' ' + format(this.elapsed()).split('.')[0]]
      : [];
  }
  private elapsed() {
    return this.accumulated + (this.running ? performance.now() - this.started : 0);
  }
  private persist() {
    writeStored(prefix + 'accumulated', this.elapsed());
    writeStored(prefix + 'running', this.running);
    writeStored(prefix + 'started_wall', this.running ? Date.now() : 0);
    writeStored(prefix + 'laps', this.laps);
    window.dispatchEvent(new Event('clockmods-timing-change'));
  }
  private toggle() {
    if (this.running) this.accumulated = this.elapsed();
    else this.started = performance.now();
    this.running = !this.running;
    this.persist();
    this.render();
    if (this.ticker || this.running) this.start();
  }
  private reset() {
    this.running = false;
    this.accumulated = 0;
    this.laps = [];
    this.list.replaceChildren();
    this.stop();
    this.persist();
    this.render();
  }
  private lap() {
    const elapsed = this.elapsed();
    if (!elapsed) return;
    const animate =
      this.laps.length > 0 &&
      this.list.scrollTop === 0 &&
      motionEnabled();
    this.laps.push(elapsed);
    this.list.prepend(this.row(this.laps.length - 1));
    this.updateSplitColors();
    this.render();
    if (animate) {
      this.list.firstElementChild?.animate?.([{ opacity: 0 }, { opacity: 1 }], { duration: 140, easing: toolEasing });
      const height = this.list.firstElementChild?.getBoundingClientRect().height ?? 0;
      for (const row of Array.from(this.list.children).slice(1)) {
        if ((row as HTMLElement).offsetTop > this.list.offsetTop + this.list.clientHeight + height)
          break;
        row.animate?.([{ transform: 'translateY(-' + height + 'px)' }, { transform: 'none' }], { duration: 200, easing: toolEasing });
      }
    }
    const smooth = this.list.scrollTop > 0 && motionEnabled();
    this.list.scrollTo?.({ top: 0, behavior: smooth ? 'smooth' : 'instant' });
    this.persist();
  }
  private split(index: number) {
    return this.laps[index] - (this.laps[index - 1] ?? 0);
  }
  private updateSplitColors() {
    // Compare at the same precision as the displayed lap times.
    const splits = this.laps.map((_, i) => Math.floor(this.split(i) / 10));
    let fastest = Infinity;
    let slowest = -Infinity;
    for (const split of splits) {
      fastest = Math.min(fastest, split);
      slowest = Math.max(slowest, split);
    }
    this.list.querySelectorAll('.lap-split').forEach((cell, row) => {
      const split = splits[splits.length - 1 - row];
      cell.classList.toggle('is-fastest', fastest < slowest && split === fastest);
      cell.classList.toggle('is-slowest', fastest < slowest && split === slowest);
    });
  }
  private row(index: number) {
    const row = element('li');
    const split = element('span', 'lap-split');
    const total = element('span');
    setAlignedTime(split, format(this.split(index)));
    setAlignedTime(total, format(this.laps[index]));
    row.append(element('span', '', String(index + 1)), split, total);
    return row;
  }
  private renderTime() {
    this.display.update(format(this.elapsed()));
  }
  private render() {
    this.renderTime();
    this.ui.update(this.running, this.running || this.accumulated > 0);
    this.ui.details.classList.toggle('is-expanded', this.laps.length > 0);
    this.ui.details.inert = !this.laps.length;
  }
  start() {
    this.stop();
    if (this.running) this.ticker = window.setInterval(() => this.renderTime(), 32);
    this.render();
  }
  stop() {
    clearInterval(this.ticker);
    this.ticker = 0;
  }
  refreshSettings() {
    this.header.replaceChildren(
      ...['stopwatch_lap', 'stopwatch_split', 'stopwatch_total'].map((key) =>
        element('span', '', t(key)),
      ),
    );
    this.list.replaceChildren(...this.laps.map((_, i) => this.row(i)).reverse());
    this.updateSplitColors();
    this.render();
  }
}
