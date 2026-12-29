import { readFileSync, existsSync } from 'node:fs';
// @ts-expect-error jsdom is a runtime-only test dependency in this repository.
import { JSDOM } from 'jsdom';
import { expect, it } from 'vitest';

const html = readFileSync('index.html', 'utf8');
const script = readFileSync('public/legacy-clock.js', 'utf8');
it('preserves the saved date after invalid final drafts and accepts quoted literals', () => {
  const dom = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' });
  const win = dom.window;
  try {
    win.eval(script);
    const input = win.document.getElementById('pref-date-pattern') as HTMLInputElement;
    const open = win.document.getElementById('settings-button') as HTMLButtonElement;
    const apply = win.document.getElementById('settings-apply') as HTMLButtonElement;
    open.click(); input.value = 'yyyy/MM/dd'; apply.click();
    for (const invalid of ['', 'y', "yyyy 'unfinished", "'literal'", 'z'.repeat(201)]) {
      open.click(); input.value = 'dd-MM-yyyy'; input.dispatchEvent(new win.Event('input'));
      input.value = invalid; apply.click();
      expect(win.localStorage.getItem('clockmods_legacy.date-pattern')).toBe('yyyy/MM/dd');
    }
    open.click(); input.value = "yyyy '' MM 'month'"; apply.click();
    expect(win.localStorage.getItem('clockmods_legacy.date-pattern')).toBe("yyyy '' MM 'month'");
  } finally { win.close(); }
});
it('ships every production asset referenced by the classic-script entry', () => {
  for (const name of ['legacy-clock.css', 'legacy-clock.js', 'legacy-lunar.js', 'legacy-language.js']) {
    expect(html).toContain(name); expect(existsSync('public/' + name)).toBe(true);
  }
  expect(html).not.toContain('type="module"');
  expect(script).not.toMatch(/\b(?:const|let|class|async|await|Promise|fetch|ResizeObserver|Map|Set)\b|=>/);
  expect(readFileSync('public/legacy-clock.css', 'utf8')).not.toMatch(/var\(--|display:\s*grid|\bdvh\b/);
});
it('boots without modern APIs and persists all theme controls', () => {
  const dom = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' });
  const win = dom.window;
  try {
    for (const api of ['Promise', 'fetch', 'ResizeObserver', 'Map', 'Set']) Object.defineProperty(win, api, { value: undefined });
    win.eval(readFileSync('public/legacy-lunar.js', 'utf8')); win.eval(script);
    expect(win.document.getElementById('clock-main')!.textContent).not.toBe('--:--');
    expect(win.document.getElementById('clock-date')!.textContent + win.document.getElementById('clock-lunar')!.textContent).toMatch(/\[[^\]]+\]年/);
    for (const theme of ['classic', 'ultimate.dual_blocks', 'ultimate.orbit', 'ultimate.bubbles', 'ultimate.blend', 'ultimate.ribbon']) {
      (win.document.getElementById('settings-button') as HTMLButtonElement).click();
      expect(win.getComputedStyle(win.document.getElementById('settings-overlay')!).display).not.toBe('none');
      const select = win.document.getElementById('pref-theme') as HTMLSelectElement;
      select.value = theme; select.dispatchEvent(new win.Event('change'));
      (win.document.getElementById('settings-apply') as HTMLButtonElement).click();
      expect(win.localStorage.getItem('clockmods_legacy.theme')).toBe(theme);
      expect(win.document.getElementById('clock-lines')!.className).toContain('theme-' + theme.replace('ultimate.', ''));
      const grouped = ['ultimate.dual_blocks','ultimate.bubbles','ultimate.blend'].includes(theme);
      expect(win.document.querySelectorAll('#clock-main .material-part').length > 0).toBe(grouped);
    }
    (win.document.getElementById('settings-button') as HTMLButtonElement).click();
    (win.document.getElementById('pref-message') as HTMLInputElement).value = '<img src=x onerror=alert(1)>';
    (win.document.getElementById('settings-cancel') as HTMLButtonElement).click();
    expect(win.localStorage.getItem('clockmods_legacy.message')).toBe('');
  } finally { win.close(); }
});

it('reflows immediately on extreme resize and resets matching date and support sizes', () => {
  const dom = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' });
  const win = dom.window;
  try {
    win.eval(readFileSync('public/legacy-lunar.js', 'utf8')); win.eval(script);
    Object.defineProperty(win, 'innerWidth', { value: 240, configurable: true });
    Object.defineProperty(win, 'innerHeight', { value: 1600, configurable: true });
    win.dispatchEvent(new win.Event('resize'));
    expect(win.document.getElementById('clock-time')!.className).toContain('is-stacked');
    Object.defineProperty(win, 'innerWidth', { value: 1600, configurable: true });
    Object.defineProperty(win, 'innerHeight', { value: 240, configurable: true });
    win.dispatchEvent(new win.Event('resize'));
    expect(win.document.getElementById('clock-time')!.className).not.toContain('is-stacked');
    (win.document.getElementById('settings-button') as HTMLButtonElement).click();
    (win.document.getElementById('pref-supporting-scale') as HTMLInputElement).value = '200';
    (win.document.getElementById('settings-apply') as HTMLButtonElement).click();
    (win.document.getElementById('settings-button') as HTMLButtonElement).click();
    (win.document.getElementById('settings-reset') as HTMLButtonElement).click();
    (win.document.getElementById('settings-apply') as HTMLButtonElement).click();
    expect(win.localStorage.getItem('clockmods_legacy.supporting-scale')).toBe('100');
    expect(win.document.getElementById('clock-date')!.style.fontSize)
      .toBe(win.document.getElementById('clock-extra')!.style.fontSize);
  } finally { win.close(); }
});

it('localizes settings and time-zone cities without translating user input',()=>{
 const dom=new JSDOM(html,{url:'https://clock.example/',runScripts:'outside-only'}),win=dom.window;
 try{win.eval(readFileSync('public/legacy-language.js','utf8'));win.eval(script);const el=(id:string)=>win.document.getElementById(id) as HTMLInputElement;
 el('settings-button').click();el('pref-message').value='保留我的留言';el('pref-language').value='en';el('pref-language').dispatchEvent(new win.Event('change'));
 expect(el('settings-title').textContent).toBe('Clock settings');expect(el('pref-timezone').textContent).toContain('New York');expect(el('pref-weather-interval').textContent).toContain('Every 30 minutes');expect(el('pref-message').value).toBe('保留我的留言');
 el('pref-language').value='zh-Hant';el('pref-language').dispatchEvent(new win.Event('change'));expect(el('settings-title').textContent).toBe('時鐘設置');expect(el('pref-timezone').textContent).toContain('紐約');el('settings-cancel').click();expect(el('settings-title').textContent).toBe('时钟设置');
 }finally{win.close();}
});
it('keeps pixel sizes independent and preserves automatic settings on reload',()=>{
 const dom=new JSDOM(html,{url:'https://clock.example/',runScripts:'outside-only'}),win=dom.window;
 try{win.eval(script);const el=(id:string)=>win.document.getElementById(id) as HTMLInputElement;
 el('settings-button').click();el('pref-theme').value='ultimate.bubbles';el('pref-theme').dispatchEvent(new win.Event('change'));el('pref-message').value='辅助文字';el('pref-date-size').value='16';el('pref-support-size').value='16';el('settings-apply').click();const size=el('clock-date').style.fontSize;
 el('settings-button').click();el('pref-support-size').value='80';el('settings-apply').click();expect(el('clock-date').style.fontSize).toBe(size);
 el('settings-button').click();el('pref-date-size').value='0';el('pref-support-size').value='0';el('settings-apply').click();expect(win.localStorage.getItem('clockmods_legacy.date-size')).toBe('0');expect(win.localStorage.getItem('clockmods_legacy.support-size')).toBe('0');
 }finally{win.close();}
});
it('keeps preview changes isolated and closes its frame on cancel',()=>{
 const dom=new JSDOM(html,{url:'https://clock.example/',runScripts:'outside-only'}),win=dom.window;
 try{win.eval(script);const el=(id:string)=>win.document.getElementById(id) as HTMLInputElement;el('settings-button').click();expect(el('settings-preview').querySelector('iframe')!.src).toBe('https://clock.example/?preview=1');el('pref-font-name').value='Microsoft YaHei';el('pref-font-weight').value='600';el('pref-font-weight').dispatchEvent(new win.Event('change'));expect(win.localStorage.getItem('clockmods_legacy.font-weight')).toBeNull();el('settings-cancel').click();expect(el('settings-preview').children).toHaveLength(0);expect(el('clock-lines').style.fontWeight).toBe('400');
 }finally{win.close();}
});

it('keeps one weather attribution at the bottom of the weather section', () => {
  const dom = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' });
  const win = dom.window;
  try {
    win.eval(script);
    const doc = win.document;
    doc.getElementById('settings-button')!.click();
    const weather = doc.querySelector('#settings-panel #pref-weather')!.closest('fieldset')!;
    const badges = doc.querySelectorAll<HTMLElement>('.weather-attribution');
    expect(badges).toHaveLength(1);
    expect(weather.querySelector('legend')?.textContent).toBe('天气');
    expect(weather.querySelector('#pref-network-time')).toBeNull();
    expect(weather.lastElementChild).toBe(badges[0]);
    doc.dispatchEvent(new win.MouseEvent('mousemove'));
    expect(badges[0].hidden).toBe(false);
    expect(badges[0].style.display).not.toBe('none');
    expect(badges[0].textContent).toBe('天气服务由和风天气驱动');
  } finally {
    win.close();
  }
});

it('upgrades an old proxy path and maps Weather v1 without losing zeroes or corrupting the last good cache', () => {
  const dom = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' });
  const win = dom.window;
  try {
    for (const [name, value] of Object.entries({
      weather: 'true', 'weather-custom': 'true', 'weather-url': 'https://proxy.example/v7/weather/now?location={location}',
      'weather-location': '101280601', language: 'zh-Hant',
    })) win.localStorage.setItem('clockmods_legacy.' + name, value);
    let url = '';
    let respond!: (body: unknown) => void;
    win.XMLHttpRequest = class {
      status = 200;
      readyState = 4;
      responseText = '';
      onreadystatechange!: () => void;
      open(_method: string, target: string) { url = target; }
      send() {
        respond = body => { this.responseText = JSON.stringify(body); this.onreadystatechange(); };
      }
      abort() {}
    };
    win.eval(script);
    expect(url).toBe('https://proxy.example/weather?location=101280601&lang=zh-hant');
    respond({ city: '南山', condition: { text: '晴', code: '100' }, temperature: { value: 0 },
      feelsLike: { value: -2.5 }, humidity: 0.72, wind: { direction: { compass: 'se' }, scale: 0 } });
    const saved = () => JSON.parse(win.localStorage.getItem('clockmods_legacy.weather-cache')!);
    expect(saved()).toEqual({ city: '南山', text: '晴', icon: '100', temperature: '0', feelsLike: '-3',
      humidity: '72', windDir: '東南風', windScale: '0' });
    respond({ error: { status: 403 } });
    expect(saved().humidity).toBe('72');
    respond({ data: { city: '北京', temperature: '10', text: '晴' } });
    expect(saved().temperature).toBe('10');
  } finally { win.close(); }
});

it('resolves the city and uses the shared Worker even with a previously saved custom endpoint', () => {
  const dom = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' });
  const win = dom.window;
  try {
    for (const [name, value] of Object.entries({
      weather: 'true', 'weather-url': 'https://proxy.example/v7/weather/now?location={location}',
      'weather-location': '101280601', language: 'zh-Hant',
    })) win.localStorage.setItem('clockmods_legacy.' + name, value);
    let url = '';
    let respond!: (body: unknown) => void;
    win.XMLHttpRequest = class {
      status = 200;
      readyState = 4;
      responseText = '';
      onreadystatechange!: () => void;
      open(_method: string, target: string) { url = target; }
      send() {
        respond = body => { this.responseText = JSON.stringify(body); this.onreadystatechange(); };
      }
      abort() {}
    };
    win.eval(script);
    const base = 'https://weather.greenlandshadow.me';
    expect(url).toBe(base + '/geo/v2/city/lookup?location=101280601&number=1&lang=zh-hant');
    respond({ code: '200', location: [{ id: '101280601', name: '深圳', lat: '22.547', lon: '114.091' }] });
    expect(url).toBe(base + '/weather/v1/current/22.55/114.09?localTime=true&lang=zh-hant');
    respond({ condition: { text: '晴' }, temperature: { value: 0 } });
    expect(JSON.parse(win.localStorage.getItem('clockmods_legacy.weather-cache')!))
      .toMatchObject({ city: '深圳', temperature: '0' });
  } finally { win.close(); }
});

it('fails over city and current GETs once each, ignoring duplicate XHR failure events', () => {
  const win = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' }).window;
  try {
    win.localStorage.setItem('clockmods_legacy.weather', 'true');
    win.localStorage.setItem('clockmods_legacy.weather-location', '北京');
    const primary = 'https://weather.greenlandshadow.me';
    const backup = 'https://clockmods-weather.ibristlecone.workers.dev';
    class Request {
      status = 0;
      readyState = 4;
      responseText = '';
      url = '';
      onreadystatechange!: () => void;
      ontimeout!: () => void;
      open(_method: string, url: string) { this.url = url; }
      send() { calls.push(this); }
      abort() {}
      respond(status: number, body: unknown) {
        this.status = status;
        this.responseText = JSON.stringify(body);
        this.onreadystatechange();
      }
    }
    const calls: Request[] = [];
    win.XMLHttpRequest = Request;
    win.eval(script);
    calls[0].respond(0, {});
    calls[0].ontimeout();
    expect(calls).toHaveLength(2);
    expect(calls[0].url).toContain(primary + '/geo/v2/city/lookup?location=' + encodeURIComponent('北京'));
    expect(calls[1].url).toBe(calls[0].url.replace(primary, backup));
    calls[1].respond(200, { code: '200', location: [{ id: '101010100', name: '北京', lat: '39.9', lon: '116.41' }] });
    calls[2].respond(502, {});
    expect(calls[2].url).toContain(primary + '/weather/v1/current/39.90/116.41?');
    expect(calls[3].url).toBe(calls[2].url.replace(primary, backup));
    calls[3].respond(503, {});
    expect(calls).toHaveLength(4);
  } finally { win.close(); }
});

it.each([[false, 429], [true, 503]] as const)('does not retry custom=%s status=%s', (custom, status) => {
  const win = new JSDOM(html, { url: 'https://clock.example/', runScripts: 'outside-only' }).window;
  try {
    for (const [key, value] of Object.entries({
      weather: 'true', 'weather-location': '北京', 'weather-custom': String(custom),
      'weather-url': 'https://private.example/weather',
    })) win.localStorage.setItem('clockmods_legacy.' + key, value);
    const urls: string[] = [];
    win.XMLHttpRequest = class {
      status = status;
      readyState = 4;
      onreadystatechange!: () => void;
      open(_method: string, url: string) { urls.push(url); }
      send() { this.onreadystatechange(); }
      abort() {}
    };
    win.eval(script);
    expect(urls).toHaveLength(1);
    expect(urls[0]).toContain(custom ? 'https://private.example/' : 'https://weather.greenlandshadow.me/');
  } finally { win.close(); }
});
