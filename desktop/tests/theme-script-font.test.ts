/** @vitest-environment jsdom */
import { beforeEach, expect, it } from 'vitest';
import { prefs } from '../src/core/prefs';
import { scriptText } from '../src/format/script-text';
import { chineseFontControls } from '../src/ui/chinese-font-controls';

beforeEach(() => localStorage.clear());

it('keeps ASCII digits and Latin text in the Western face', () => {
  const label = document.createElement('div');
  label.append(scriptText(document, '深圳 24°C，Rain'));
  expect(label.textContent).toBe('深圳 24°C，Rain');
  expect([...label.querySelectorAll('.theme-chinese')].map(span => span.textContent)).toEqual(['深圳', '，']);
});

it('keeps Chinese choices in a draft per theme and language until Apply', () => {
  const controls = chineseFontControls('classic');
  const select = controls.row.querySelector('select')!;
  select.value = 'cjk_serif';
  select.dispatchEvent(new Event('change'));
  controls.select('calendar.agenda', 'zh-Hans');
  expect(select.value).toBe('system');
  controls.select('classic', 'zh-Hant');
  expect(select.value).toBe('system');
  controls.select('classic', 'en');
  expect(controls.row.hidden).toBe(false);
  controls.select('classic', 'zh-Hans');
  expect(select.value).toBe('cjk_serif');
  expect(prefs.getChineseFont('classic','zh-Hans')).toBe('system');
  controls.apply();
  expect(prefs.getChineseFont('classic','zh-Hans')).toBe('cjk_serif');
  expect(prefs.getChineseFont('classic','zh-Hant')).toBe('system');
  expect(prefs.getFontFamily('classic')).toBe('system');
});
