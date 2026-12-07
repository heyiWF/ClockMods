import { scriptText, setScriptText } from '../format/script-text';
/** Keep the provider mark beside its name, within the localized sentence. */
export function renderWeatherAttribution(badge: HTMLElement, text: string): void {
  badge.setAttribute('aria-label', text);
  const label = badge.querySelector<HTMLElement>('.weather-attribution-label');
  const logo = badge.querySelector('img');
  if (!label || !logo) return;
  const brand = /QWeather|和风天气|和風天氣/i.exec(text);
  if (!brand) { setScriptText(label, text); return; }
  const provider = document.createElement('span');
  provider.className = 'weather-provider';
  provider.append(logo, scriptText(badge.ownerDocument, brand[0]));
  label.replaceChildren(scriptText(badge.ownerDocument, text.slice(0, brand.index).trim() + ' '), provider,
    scriptText(badge.ownerDocument, ' ' + text.slice(brand.index + brand[0].length).trim()));
}

/** A small source badge, visible only during mouse activity and its 3s grace period. */
export class WeatherAttribution {
  private enabled = false;
  private active = false;
  private timer: ReturnType<typeof setTimeout> | undefined;
  private readonly onMove = (event: PointerEvent): void => {
    if (!this.enabled || event.pointerType !== 'mouse') return;
    this.badge.hidden = false;
    clearTimeout(this.timer);
    this.timer = setTimeout(() => this.hide(), 3000);
  };

  constructor(root: HTMLElement, private readonly badge: HTMLElement) {
    // Calendar attribution must float over the page, not occupy a forecast-card row.
    root.append(badge);
    this.badge.hidden = true;
  }

  setEnabled(enabled: boolean): void {
    this.enabled = enabled;
    if (!enabled) this.hide();
  }

  start(): void {
    if (this.active) return;
    this.active = true;
    this.badge.ownerDocument.addEventListener('pointermove', this.onMove, {passive:true});
  }

  stop(): void {
    this.active = false;
    this.badge.ownerDocument.removeEventListener('pointermove', this.onMove);
    this.hide();
  }

  private hide(): void {
    clearTimeout(this.timer);
    this.timer = undefined;
    this.badge.hidden = true;
  }
}
