import { setAlignedTime } from './clock-face';
import { motionEnabled, toolEasing } from './tool-motion';

// Keep the ticking digits mounted while the hour prefix expands beside them.
export class StopwatchDisplay {
  private hours = document.createElement('span');
  private remainder = document.createElement('span');

  constructor(private display: HTMLElement) {
    this.hours.className = 'stopwatch-hours';
    display.replaceChildren(this.hours, this.remainder);
  }

  update(time: string) {
    const prefix = time.slice(0, -8);
    if (prefix !== this.hours.textContent) {
      const entering = prefix && !this.hours.textContent && this.remainder.textContent &&
        this.display.clientWidth && motionEnabled();
      this.hours.getAnimations?.().forEach((animation) => animation.cancel());
      this.display.style.setProperty('--stopwatch-length', String(time.length));
      setAlignedTime(this.hours, prefix);
      if (entering) {
        const width = this.hours.offsetWidth / parseFloat(getComputedStyle(this.hours).fontSize);
        this.hours.animate?.(
          [{ width: '0em', opacity: 0 }, { width: width + 'em', opacity: 1 }],
          { duration: 360, easing: toolEasing },
        );
      }
    }
    setAlignedTime(this.remainder, time.slice(-8));
  }
}
