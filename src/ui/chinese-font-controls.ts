import { prefs } from '../core/prefs';
import { element, subLabel } from './controls';
import { fontPicker, setFontSelection } from './font-picker';
import { fontWeightControl } from './font-weight';

/** One draft per theme and interface language. Only Apply persists selections. */
export function chineseFontControls(initialTheme: string) {
  let theme = initialTheme;
  let language = prefs.getClockLanguage();
  let reset = false;
  const drafts = new Map<string, Map<string, {family: string; weight: number}>>();
  const english = prefs.isClockUseEnglish();
  const label = english ? 'Chinese font' : '中文字体';
  const picker = fontPicker(prefs.getChineseFont(theme, language), english, true);
  picker.input.setAttribute('aria-label', label);
  const weight = fontWeightControl(english ? 'Chinese font weight' : '中文字重', picker.input.value, prefs.getChineseWeight(theme, language));
  picker.input.addEventListener('change', () => weight.set(picker.input.value, weight.value()));
  const row = element('div', 'settings-group');
  row.append(subLabel(label), picker.row, weight.row);
  row.hidden = language === 'en';

  function capture() {
    if (language === 'en') return;
    let byLanguage = drafts.get(theme);
    if (!byLanguage) drafts.set(theme, byLanguage = new Map());
    byLanguage.set(language, { family: picker.input.value, weight: weight.value() });
  }

  function load() {
    row.hidden = language === 'en';
    const draft = drafts.get(theme)?.get(language);
    const family = draft?.family ?? (reset ? 'system' : prefs.getChineseFont(theme, language));
    setFontSelection(picker.input, family);
    weight.set(family, draft?.weight ?? (reset ? 400 : prefs.getChineseWeight(theme, language)));
  }

  return {
    row,
    getChineseFont: () => picker.input.value,
    getChineseWeight: () => weight.value(),
    select(nextTheme: string, nextLanguage = language) {
      capture();
      theme = nextTheme;
      language = nextLanguage;
      load();
    },
    apply() {
      capture();
      for (const [id, languages] of drafts) {
        for (const [lang, choice] of languages) prefs.setChineseFont(id, lang, choice.family, choice.weight);
      }
    },
    reset(nextTheme: string, nextLanguage: string) {
      reset = true;
      drafts.clear();
      theme = nextTheme;
      language = nextLanguage;
      load();
    },
  };
}
