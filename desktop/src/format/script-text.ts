/** Han characters, their variation selectors, and East Asian punctuation use the theme's Chinese face. */
const chineseRun = /([\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Hangul}\u3000-\u303f\uff01-\uff60][\p{Script=Han}\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Hangul}\u3000-\u303f\uff01-\uff60\ufe00-\ufe0f\u{e0100}-\u{e01ef}]*)/u;
export const isChineseGlyph = (text: string): boolean => chineseRun.test(text);

export function scriptText(doc: Document, value: string): Node {
  if (!isChineseGlyph(value)) return doc.createTextNode(value);
  const fragment = doc.createDocumentFragment();
  for (const [i, run] of value.split(chineseRun).entries()) {
    if (!run) continue;
    if (i % 2 === 0) fragment.append(run);
    else {
      const span = doc.createElement('span');
      span.className = 'theme-chinese';
      span.textContent = run;
      fragment.append(span);
    }
  }
  return fragment;
}

export function setScriptText(target: Element, value: string): void {
  target.replaceChildren(scriptText(target.ownerDocument, value));
}
