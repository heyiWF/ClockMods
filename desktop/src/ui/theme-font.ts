import { chineseFontStack, ensureFontLoaded } from '../core/fonts';
import type { prefs } from '../core/prefs';

export function chineseFont(settings: typeof prefs, id: string) {
  if (settings.isClockUseEnglish() && settings.getChineseFont(id)==='system') return undefined;
  return { family: chineseFontStack(settings.getChineseFont(id)), weight: settings.getChineseWeight(id) };
}

/** CSS and canvas measurement share the same family and weight, including in preview documents. */
export function applyChineseFont(root: HTMLElement, settings: typeof prefs, id: string): Promise<void> {
  const font = chineseFont(settings, id);
  root.style.setProperty('--theme-chinese-font', font?.family ?? 'inherit');
  root.style.setProperty('--theme-chinese-weight', font ? String(font.weight) : 'inherit');
  if (!font) return Promise.resolve();
  return ensureFontLoaded(settings.getChineseFont(id), font.weight, root.ownerDocument);
}
