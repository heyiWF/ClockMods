/* ClockMods Legacy. ES5, IE11/Trident; no module or modern browser bootstrap. */
(function () {
  'use strict';
  var isPreview = /[?&]preview=1(?:&|$)/.test(window.location.search), previewFrame = null, cursorTimer = null;
  var doc = document, win = window, memory = {}, prefs = {}, image = '', draftImage = '', weather = null;
  var weatherTimer = null, syncTimer = null, request = null, generation = 0, offset = 0, lastChime = '', tickTimer = null;
  var themes = {
    classic: ['#101418', '#1d2631', '#a8c7fa'],
    'ultimate.dual_blocks': ['#eef3fa', '#dce7f7', '#435f91'],
    'ultimate.orbit': ['#141b24', '#233044', '#a8c7fa'],
    'ultimate.bubbles': ['#faf0f6', '#efd9e6', '#864e78'],
    'ultimate.blend': ['#eef5ed', '#d7e8d4', '#41683b'],
    'ultimate.ribbon': ['#faf2e7', '#efddc4', '#7f5830']
  };
  var defaults = {
    'hour-format': '24', timezone: 'local', 'show-seconds': true, 'small-seconds': false,
    'blink-colon': false, animate: true, stacked: false, lunar: true, 'dual-line': false,
    bold: false, 'hourly-chime': true, 'chime-quiet': true, 'chime-start': '22:00', 'chime-end': '07:00',
    transition: 'fade', font: 'system', language: 'zh-Hans', 'date-pattern': 'yyyy年M月d日 EEEE',
    message: '', 'time-scale': '88', 'date-scale': '55', 'time-color': '#ffffff', 'date-color': '#ffffff',
    'background-color': '#101418', 'use-image': false, dim: false, 'schedule-dim': false,
    'dim-start': '22:00', 'dim-end': '06:00', weather: false, 'weather-custom': false, 'weather-url': '', 'weather-location': '',
    'weather-interval': '30', 'network-time': false, 'time-url': '', 'sync-interval': '60',
    theme: 'classic', 'panel-color': '#1d2631', 'accent-color': '#a8c7fa', 'card-shadow': true, 'auto-ink': true,
    'weather-transition': 'fade', 'supporting-scale': '100', 'temperature-unit': 'celsius', 'date-size':'0', 'support-size':'0', 'font-name':'', 'font-weight':'auto'
  };
  function node(id) { return doc.getElementById(id); }
  function own(object, key) { return Object.prototype.hasOwnProperty.call(object, key); }
  function read(key) {
    if (own(memory, key)) return memory[key];
    try { return win.localStorage.getItem('clockmods_legacy.' + key); } catch (ignore) { return null; }
  }
  function write(key, value) {
    memory[key] = value;
    try { win.localStorage.setItem('clockmods_legacy.' + key, value); } catch (ignore) { /* session still works */ }
  }
  function text(element, value) { if (element.textContent !== value) element.textContent = value; }
  function show(element, visible) {
    if (visible) element.removeAttribute('hidden');
    element.style.display = visible ? '' : 'none';
  }
  function status(message) { text(node('clock-status'), win.LegacyText ? win.LegacyText(prefs.language,message) : message); }
  function pad(value) { return value < 10 ? '0' + value : String(value); }
  function finite(value, fallback, min, max) {
    value = Number(value); return isFinite(value) ? Math.max(min, Math.min(max, value)) : fallback;
  }
  function minutes(value) { var parts = String(value).split(':'); return Number(parts[0]) * 60 + Number(parts[1]); }
  function within(current, start, end) { return start === end || (start < end ? current >= start && current < end : current >= start || current < end); }
  function color(value, fallback) { return /^#[0-9a-f]{6}$/i.test(value) ? value : fallback; }
  function ink(value) {
    var n = parseInt(value.substring(1), 16);
    return ((n >> 16) * 299 + ((n >> 8) & 255) * 587 + (n & 255) * 114) / 1000 > 150 ? '#17212c' : '#f4f7fc';
  }
  function migration(key) {
    var keys = { 'hour-format': 'use_24_hour', 'show-seconds': 'show_seconds', 'small-seconds': 'small_seconds',
      'blink-colon': 'blink_colon', animate: 'animate_time_changes', stacked: 'portrait_stacked', lunar: 'show_lunar',
      bold: 'bold_text', language: 'clock_language', message: 'custom_message', font: 'font_family' };
    try {
      var value = keys[key] ? win.localStorage.getItem('clock_prefs.' + keys[key]) : null;
      if (key === 'hour-format' && value !== null) return value === 'true' ? '24' : '12';
      return value;
    } catch (ignore) { return null; }
  }
  function load() {
    var key, value;
    for (key in defaults) if (own(defaults, key)) {
      value = read(key); if (value === null) value = migration(key);
      prefs[key] = value === null ? defaults[key] : typeof defaults[key] === 'boolean' ? value === 'true' : value;
    }
    image = read('background-image') || '';
    try { weather = JSON.parse(read('weather-cache') || 'null'); } catch (ignore) { weather = null; }
    if (!own(themes, prefs.theme)) prefs.theme = 'classic';
  }
  function fill(values) {
    var key, element;
    for (key in defaults) if (own(defaults, key)) {
      element = node('pref-' + key); if (!element) continue;
      if (element.type === 'checkbox') element.checked = values[key]; else element.value = values[key];
    }
    updateRange();
    updateInkControls();
    updateSizeControls();
  }
  function updateInkControls() {
    var automatic = node('pref-theme').value !== 'classic' && node('pref-auto-ink').checked;
    node('pref-time-color').disabled = automatic; node('pref-date-color').disabled = automatic;
  }
  function updateRange() {
    text(node('pref-time-scale-value'), node('pref-time-scale').value + '%');
    text(node('pref-date-scale-value'), node('pref-date-scale').value + '%');
  }
  function updateSizeControls(){var classic=node('pref-theme').value==='classic';show(node('pixel-size-rows'),!classic);show(node('date-scale-row'),classic);show(node('support-scale-row'),classic);}
  function revealCursor(){doc.documentElement.className=doc.documentElement.className.replace(/ ?is-cursor-idle/g,'');win.clearTimeout(cursorTimer);if(node('settings-overlay').style.display==='none')cursorTimer=win.setTimeout(function(){doc.documentElement.className+=' is-cursor-idle';},3000);}
  function close() { show(node('settings-overlay'), false);if(previewFrame){previewFrame.parentNode.removeChild(previewFrame);previewFrame=null;}localize(prefs.language);revealCursor();node('settings-button').focus(); }
  function draft(){var values={},key,element;for(key in defaults)if(own(defaults,key)){element=node('pref-'+key);values[key]=element?(element.type==='checkbox'?element.checked:element.value):prefs[key];}return values;}
  function preview(){if(previewFrame&&previewFrame.contentWindow)previewFrame.contentWindow.postMessage({clockmodsPreview:true,prefs:draft(),image:draftImage,weather:weather},win.location.origin||'*');}
  function fitPreview(){if(!previewFrame)return;var host=node('settings-preview'),scale=Math.min(host.clientWidth/960,host.clientHeight/540);previewFrame.style.width='960px';previewFrame.style.height='540px';previewFrame.style.transform='scale('+scale+')';previewFrame.style.left=Math.max(0,(host.clientWidth-960*scale)/2)+'px';}
  function previewOpen(){if(isPreview)return;previewFrame=doc.createElement('iframe');previewFrame.title='Clock preview';previewFrame.setAttribute('tabindex','-1');previewFrame.src=win.location.pathname+'?preview=1';previewFrame.onload=preview;node('settings-preview').appendChild(previewFrame);fitPreview();}
  var uiText=[];
  function collectUi(element){var child;for(child=element.firstChild;child;child=child.nextSibling){if(child.nodeType===3&&child.nodeValue.replace(/\s/g,''))uiText.push({node:child,source:child.nodeValue});else if(child.nodeType===1&&child.tagName!=='SCRIPT'&&child.tagName!=='IFRAME')collectUi(child);}}
  function localize(language){var i,item,elements=doc.querySelectorAll('[title],[aria-label],[placeholder]');for(i=0;i<uiText.length;i++){item=uiText[i];item.node.nodeValue=win.LegacyText?win.LegacyText(language,item.source):item.source;}for(i=0;i<elements.length;i++){var el=elements[i],names=['title','aria-label','placeholder'],j;for(j=0;j<names.length;j++){var a=names[j],value=el.getAttribute('data-source-'+a)||el.getAttribute(a);if(value){el.setAttribute('data-source-'+a,value);el.setAttribute(a,win.LegacyText?win.LegacyText(language,value):value);}}}fullscreenLabel(language);}

  function open() {
    fill(prefs); draftImage = image; show(node('settings-overlay'), true);localize(prefs.language);revealCursor();previewOpen();node('settings-close').focus();
  }
  function validDatePattern(pattern) {
    if (!pattern || pattern.length > 200) return false;
    var quoted = false, tokens = false, i, character;
    for (i = 0; i < pattern.length; i++) {
      character = pattern.charAt(i);
      if (character === "'") {
        if (pattern.charAt(i + 1) === "'") i++;
        else quoted = !quoted;
      } else if (!quoted && (/[MdE]/.test(character) || (character === 'y' && pattern.charAt(i + 1) === 'y'))) tokens = true;
    }
    return !quoted && tokens;
  }
  function apply() {
    var key, element, value;
    for (key in defaults) if (own(defaults, key)) {
      element = node('pref-' + key); if (!element) continue;
      value = element.type === 'checkbox' ? element.checked : element.value;
        if (key === 'date-pattern' && !validDatePattern(value)) continue;
      if (key === 'message') value = String(value).substring(0, 200);
      if (key.indexOf('color') >= 0) value = color(value, defaults[key]);
      prefs[key] = value; write(key, String(value));
    }
    prefs.message = String(prefs.message).substring(0, 200);
    image = draftImage; write('background-image', image);
    close(); configure(); render();
  }
  function nthSunday(year, month, nth) { return 1 + ((7 - new Date(Date.UTC(year, month, 1)).getUTCDay()) % 7) + (nth - 1) * 7; }
  function lastSunday(year, month) { var day = new Date(Date.UTC(year, month + 1, 0)); return day.getUTCDate() - day.getUTCDay(); }
  function clockDate(now) {
    var zone = prefs.timezone, hours = 0, year = new Date(now).getUTCFullYear();
    if (zone === 'local') return new Date(now);
    if (zone === 'asia-shanghai') hours = 8;
    if (zone === 'asia-tokyo') hours = 9;
    if (zone === 'america-new-york') {
      hours = now >= Date.UTC(year, 2, nthSunday(year, 2, 2), 7) && now < Date.UTC(year, 10, nthSunday(year, 10, 1), 6) ? -4 : -5;
    }
    if (zone === 'europe-london') hours = now >= Date.UTC(year, 2, lastSunday(year, 2), 1) && now < Date.UTC(year, 9, lastSunday(year, 9), 1) ? 1 : 0;
    var shifted = new Date(now + hours * 3600000);
    return new Date(shifted.getUTCFullYear(), shifted.getUTCMonth(), shifted.getUTCDate(), shifted.getUTCHours(), shifted.getUTCMinutes(), shifted.getUTCSeconds());
  }
  function dateText(date) {
    var en = prefs.language === 'en', cn = ['日','一','二','三','四','五','六'], english = ['Sunday','Monday','Tuesday','Wednesday','Thursday','Friday','Saturday'];
    var pattern = prefs['date-pattern'];
    return pattern.replace(/''|'((?:[^']|'')*)'|yyyy|yy|MMMM|MMM|MM|M|dd|d|EEEE|EEE|E/g, function (token, literal) {
      if (token === "''") return "'";
      if (literal !== undefined) return literal.replace(/''/g, "'");
      if (token === 'yyyy') return String(date.getFullYear());
      if (token === 'yy') return pad(date.getFullYear() % 100);
      if (token === 'MM') return pad(date.getMonth() + 1);
      if (token === 'M') return String(date.getMonth() + 1);
      if (token === 'dd') return pad(date.getDate());
      if (token === 'd') return String(date.getDate());
      if (token === 'MMM' || token === 'MMMM') {
        var months = ['January','February','March','April','May','June','July','August','September','October','November','December'];
        return en ? (token === 'MMM' ? months[date.getMonth()].substring(0,3) : months[date.getMonth()]) : String(date.getMonth()+1)+'月';
      }
      return en ? (token === 'EEEE' ? english[date.getDay()] : english[date.getDay()].substring(0,3)) : '星期'+cn[date.getDay()];
    });
  }
  function lunarText(date) {
    if (!prefs.lunar || !win.Solar) return '';
    try {
      var lunar = win.Solar.fromDate(date).getLunar();
      if (prefs.language === 'en') return 'Lunar ' + lunar.getMonth() + '/' + lunar.getDay();
      var result = lunar.getYearInGanZhi() + '[' + lunar.getYearShengXiao() + ']年' + lunar.getMonthInChinese() + '月' + lunar.getDayInChinese();
      if (prefs.language === 'zh-Hant') result = result.replace(/[马龙鸡猪闰]/g,function(character){return {'马':'馬','龙':'龍','鸡':'雞','猪':'豬','闰':'閏'}[character];});
      return result;
    } catch (ignore) { return ''; }
  }
  function temperature(value) {
    var n = Number(value); return prefs['temperature-unit'] === 'fahrenheit' && isFinite(n) ? Math.round(n * 9/5 + 32) + '℉' : value + '℃';
  }
  var carouselItems = [], carouselIndex = 0, carouselStart = 0, track;
  function supportingItems() {
    var items = [], detail;
    if (prefs.weather && weather) {
      items.push((weather.city || '') + ' ' + (weather.text || '') + ' ' + temperature(weather.temperature || weather.temp || '--'));
      detail = weather.detail || weather;
      if (detail.feelsLike) items.push((prefs.language === 'en' ? 'Feels like ' : prefs.language==='zh-Hant'?'體感 ':'体感 ') + temperature(detail.feelsLike));
      if (detail.humidity) items.push((prefs.language === 'en' ? 'Humidity ' : prefs.language==='zh-Hant'?'濕度 ':'湿度 ') + detail.humidity + '%');
      if (detail.windDir) items.push(detail.windDir + ' ' + (detail.windScale || ''));
      if (detail.warning) items.push(detail.warning);
    }
    if (prefs.message) items.push(prefs.message);
    if (items.join('\u0000') !== carouselItems.join('\u0000')) { carouselItems = items; carouselIndex = 0; carouselStart = 0; }
    show(node('clock-extra'), items.length > 0);
  }
  function carousel(now) {
    if (!carouselItems.length) return;
    if (!carouselStart) carouselStart = now;
    text(track, carouselItems[carouselIndex]);
    var viewport = node('clock-weather'), overflow = Math.max(0, track.scrollWidth - viewport.clientWidth);
    var distance = overflow > 0 ? overflow + 24 : 0, scrollMs = distance / 40 * 1000;
    var hold = Math.max(3000, 2000 + scrollMs), elapsed = now - carouselStart, phase = 0;
    var shift = -distance * Math.max(0, Math.min(1, (elapsed - 1000) / (scrollMs || 1))), opacity = 1;
    if (carouselItems.length > 1 && elapsed >= hold) {
      if (elapsed < hold + 200) { phase = (elapsed-hold)/200; opacity = 1-phase; }
      else if (elapsed < hold + 400) { text(track, carouselItems[(carouselIndex+1)%carouselItems.length]); shift = 0; phase = -(1-(elapsed-hold-200)/200); opacity = 1+phase; }
      else { carouselIndex = (carouselIndex+1)%carouselItems.length; carouselStart = now; shift = 0; text(track, carouselItems[carouselIndex]); }
    } else if (carouselItems.length === 1 && elapsed >= hold) carouselStart = now;
    var transform = 'translateX('+shift+'px)', type = prefs['weather-transition'];
    if (type === 'slide_up') transform += ' translateY('+(-phase*0.6)+'em)';
    if (type === 'slide_down') transform += ' translateY('+(phase*0.6)+'em)';
    if (type === 'slide_right') transform += ' translateX('+(phase*viewport.clientWidth)+'px)';
    if (type === 'scale') transform += ' scale('+(1-Math.abs(phase)*0.12)+')';
    if (type === 'flip') transform += ' scaleY('+Math.max(0.05, 1-Math.abs(phase))+')';
    track.style.transform = transform; track.style.opacity = String(opacity);
  }
  var colonMetrics = {};
  function colonShift(element) {
    var style = win.getComputedStyle ? win.getComputedStyle(element) : element.currentStyle;
    var family = style.fontFamily || 'sans-serif', weight = style.fontWeight || '400', key = family+'|'+weight;
    if (colonMetrics[key] !== undefined) return colonMetrics[key];
    var canvas = doc.createElement('canvas'), paint;
    if (!canvas.getContext) return 0;
    try { paint = canvas.getContext('2d'); } catch (ignored) { return 0; }
    if (!paint) return 0;
    canvas.width = 220; canvas.height = 200; paint.font = weight+' 100px '+family;
    function bounds(glyph) {
      var measured = paint.measureText(glyph);
      if (isFinite(measured.actualBoundingBoxAscent) && isFinite(measured.actualBoundingBoxDescent))
        return [-measured.actualBoundingBoxAscent, measured.actualBoundingBoxDescent];
      // IE canvas lacks ink metrics; scan the rendered glyph once per font instead.
      paint.clearRect(0,0,220,200); paint.fillText(glyph,10,140);
      var pixels = paint.getImageData(0,0,220,200).data, top=200, bottom=-1, x, y;
      for(y=0;y<200;y++) for(x=0;x<220;x++) if(pixels[(y*220+x)*4+3]) {top=Math.min(top,y);bottom=Math.max(bottom,y);}
      return bottom<top ? [0,0] : [top-140,bottom+1-140];
    }
    var digit=bounds('0'), colon=bounds(':'), shift=(digit[0]+digit[1]-colon[0]-colon[1])/200;
    colonMetrics[key] = shift; return shift;
  }
  function alignedTime(element,value) {
    if(element.getAttribute('data-aligned-time') !== value || element.textContent !== value) {
      while(element.firstChild)element.removeChild(element.firstChild);
      var parts=value.split(':'), i, separator;
      for(i=0;i<parts.length;i++) {
        if(i) { separator=doc.createElement('span');separator.className='time-colon';text(separator,':');element.appendChild(separator); }
        element.appendChild(doc.createTextNode(parts[i]));
      }
      element.setAttribute('data-aligned-time',value);
    }
    var separators=element.querySelectorAll('.time-colon'), shift=colonShift(element), index;
    for(index=0;index<separators.length;index++)separators[index].style.top=shift+'em';
  }
  if(doc.fonts && doc.fonts.addEventListener)doc.fonts.addEventListener('loadingdone',function(){colonMetrics={};render();});
  function render() {
    win.clearTimeout(tickTimer);
    var now = Date.now()+offset, date = clockDate(now), hour = date.getHours(), second = date.getSeconds(), current = hour*60+date.getMinutes();
    var twelve = prefs['hour-format'] === '12', displayHour = twelve ? hour%12 || 12 : hour;
    var colon = prefs['blink-colon'] && second%2 ? '\u00a0' : ':';
    var stacked = (prefs.stacked && win.innerHeight >= win.innerWidth) || win.innerWidth < win.innerHeight * .4;
    if (stacked) colon = '\n';
    var value = pad(displayHour)+colon+pad(date.getMinutes());
    if (prefs['show-seconds'] && !prefs['small-seconds']) value += colon+pad(second);
    var main = node('clock-main'), changed = main.textContent !== value;
    if (stacked) main.style.color = prefs['auto-ink'] && prefs.theme !== 'classic' ? ink(color(prefs['panel-color'],themes[prefs.theme][1])) : '';
    var grouped = !stacked && (prefs.theme === 'ultimate.dual_blocks' || prefs.theme === 'ultimate.bubbles' || prefs.theme === 'ultimate.blend');
    var groupKey=prefs.theme+'|'+prefs['panel-color']+'|'+prefs['accent-color']+'|'+prefs['auto-ink']+'|'+prefs['time-color']+'|'+value;
    if (grouped && main.getAttribute('data-groups')!==groupKey) {
      main.setAttribute('data-groups',groupKey);
      main.className = 'material-main';
      while(main.firstChild)main.removeChild(main.firstChild);
      var values=[pad(displayHour),pad(date.getMinutes())], group, index, automatic=prefs['auto-ink'];
      if(prefs['show-seconds'] && !prefs['small-seconds'])values.push(pad(second));
      for(index=0;index<values.length;index++) {
        if(index) {var separator=doc.createElement('span');separator.className='material-separator';text(separator,colon);main.appendChild(separator);}
        group=doc.createElement('span');group.className='material-part material-'+(index===0?'hours':index===1?'minutes':'seconds');text(group,values[index]);
        var fill=index===1?color(prefs['accent-color'],themes[prefs.theme][2]):color(prefs['background-color'],themes[prefs.theme][0]);
        group.style.backgroundColor=fill;group.style.color=automatic?ink(fill):color(prefs['time-color'],'#ffffff');main.appendChild(group);
      }
    } else if(!grouped) {
      if(main.getAttribute('data-groups')!==null) {while(main.firstChild)main.removeChild(main.firstChild);main.className='';}
      main.removeAttribute('data-groups');alignedTime(main,value);
    }
    text(node('clock-small-seconds'), prefs['show-seconds'] && prefs['small-seconds'] ? pad(second) : '');
    text(node('clock-period'), twelve ? (prefs.language === 'en' ? hour<12?'AM':'PM' : hour<12?'上午':'下午') : '');
    var lunar=lunarText(date), separate=prefs['dual-line'] || win.innerHeight >= win.innerWidth;
    text(node('clock-date'), dateText(date)+(lunar && !separate?' '+lunar:'')); text(node('clock-lunar'), separate?lunar:'');
    show(node('clock-lunar'), prefs.lunar && separate); node('clock-time').className = 'clock-time' + (stacked ? ' is-stacked' : '');
    if (changed && prefs.animate) {
      main.className = (grouped?'material-main ':'')+'digit-change transition-'+prefs.transition;
      win.setTimeout(function () { main.className = grouped?'material-main':''; },300);
    }
    var dim = prefs['use-image'] && (prefs.dim || prefs['schedule-dim'] && within(current,minutes(prefs['dim-start']),minutes(prefs['dim-end'])));
    show(node('clock-dim'), dim);
    supportingItems(); fit();
    if (!grouped) alignedTime(main,value);
    if (prefs['hourly-chime'] && date.getMinutes() === 0 && second === 0 && lastChime !== date.toString() &&
        !(prefs['chime-quiet'] && within(current,minutes(prefs['chime-start']),minutes(prefs['chime-end'])))) {
      lastChime = date.toString(); node('clock-face').className = 'clock-face is-chiming';
      win.setTimeout(function () { node('clock-face').className = 'clock-face'; },1200);
    }
    tickTimer = win.setTimeout(render,1000-((Date.now()+offset)%1000));
  }
  var layoutSignature = '';
  function fit() {
    var width = node('clock-face').clientWidth || win.innerWidth || 800;
    var height = node('clock-face').clientHeight || win.innerHeight || 600;
    var date = node('clock-date'), lunar = node('clock-lunar'), extra = node('clock-extra');
    var signature = [width,height,prefs.theme,prefs['time-scale'],prefs['date-scale'],prefs['supporting-scale'],
      prefs.font,prefs['font-name'],prefs['font-weight'],prefs['date-size'],prefs['support-size'],prefs.bold,prefs['show-seconds'],prefs['small-seconds'],prefs['hour-format'],prefs.stacked,
      date.textContent,lunar.textContent,(lunar.style.display === 'none'),(extra.style.display === 'none')].join('|');
    if (signature === layoutSignature) return;
    layoutSignature = signature;
    var lines = node('clock-lines'), time = node('clock-time');
    var compact = width < height*.4 || width > height*2.8 || Math.min(width,height) < 240;
    var orbit = prefs.theme === 'ultimate.orbit' && !compact;
    var diameter = Math.min(width,height)*.8;
    var padding = orbit ? diameter*.12 : Math.min(24,Math.min(width,height)*.03);
    lines.style.width = orbit ? diameter+'px' : '96%';
    lines.style.height = orbit ? diameter+'px' : '';
    lines.style.padding = padding+'px';
    lines.style.borderRadius = compact ? Math.min(width,height)*.06+'px' : '';
    var available = Math.max(1,(lines.clientWidth || width*.96)-padding*2-6);
    var usableHeight = Math.max(1,(orbit ? diameter : height*.92)-padding*2-6);
    var stacked = time.className.indexOf('is-stacked') >= 0;
    var count = stacked ? (prefs['show-seconds'] && !prefs['small-seconds'] ? 3 : 2) : 1;
    var limit=Math.min(available/(stacked?1.4:(prefs['show-seconds']?5.4:3.6)),usableHeight*.62/count);
    var size=Math.min(limit,limit*.75*finite(prefs['time-scale'],88,20,150)/88);
    time.style.fontSize = size+'px';
    time.style.margin = '0';
    var primaryHeight = time.offsetHeight || size*count*1.2;
    var shrink = Math.min(1,available/Math.max(available,time.scrollWidth),usableHeight*.74/Math.max(1,primaryHeight));
    size *= shrink; primaryHeight *= shrink; time.style.fontSize = size+'px';
    var baseSize=Math.min(available*.55/18,usableHeight*.085);
    var dateSize=prefs.theme==='classic'?Math.min(available*finite(prefs['date-scale'],55,20,200)/100/18,usableHeight*.085):(Number(prefs['date-size'])?finite(prefs['date-size'],24,8,80):Math.min(available*.035,usableHeight*.07));
    date.style.fontSize = dateSize+'px'; lunar.style.fontSize = dateSize+'px';
    // Fit long date formats before allocating remaining vertical space.
    function contentWidth(element){var range=doc.createRange();range.selectNodeContents(element);return range.getBoundingClientRect?range.getBoundingClientRect().width:element.scrollWidth;}
    dateSize *= Math.min(1,available/Math.max(available,contentWidth(date),(lunar.style.display === 'none')?0:contentWidth(lunar)));
    var supportSize=prefs.theme==='classic'?baseSize*finite(prefs['supporting-scale'],100,20,200)/100:(Number(prefs['support-size'])?finite(prefs['support-size'],24,8,80):Math.min(available*.035,usableHeight*.07));
    var dateRows = (lunar.style.display === 'none') ? 1 : 2, supportRows = (extra.style.display === 'none') ? 0 : 1;
    var remaining=Math.max(1,usableHeight-primaryHeight),gap=Math.min(usableHeight*.025,remaining*.07),rowGap=Math.min(usableHeight*.015,remaining*.04);
    var cap=Math.max(1,remaining-gap*2-rowGap*(dateRows-1))/(dateRows+supportRows)/1.2;
    date.style.fontSize = Math.min(dateSize,cap)+'px'; lunar.style.fontSize = Math.min(dateSize,cap)+'px';
    extra.style.fontSize = Math.min(supportSize,cap)+'px';
    time.style.margin = gap+'px 0'; lunar.style.marginTop = rowGap+'px';
  }
  function safeUrl(value) {
    var anchor = doc.createElement('a'); anchor.href = value;
    return anchor.protocol === 'https:' || anchor.protocol === 'http:' ? anchor.href : '';
  }
  // Weather v1 returns nested measurements. Keep accepting existing flat private proxies.
  function parseWeather(body) {
    var value = body.data || body.now || (body.results && body.results[0] && body.results[0].now) || body;
    if (!value.condition && typeof value.temperature !== 'object') {
      if (value.text || value.temperature != null || value.temp != null) return value;
      throw new Error('Empty weather');
    }
    function degrees(field) {
      return field && typeof field.value === 'number' ? String(Math.round(Math.abs(field.value)) * (field.value < 0 ? -1 : 1) || 0) : '';
    }
    var wind = value.wind || {}, code = String((wind.direction || {}).compass || '').toLowerCase();
    var names = {
      n:'北风', nne:'东北偏北风', ne:'东北风', ene:'东北偏东风', e:'东风', ese:'东南偏东风', se:'东南风', sse:'东南偏南风',
      s:'南风', ssw:'西南偏南风', sw:'西南风', wsw:'西南偏西风', w:'西风', wnw:'西北偏西风', nw:'西北风', nnw:'西北偏北风',
      none:'无风', vrb:'风向不定'
    };
    var direction = code === 'none' ? 'Calm' : code === 'vrb' ? 'Variable' : code.toUpperCase();
    if (prefs.language !== 'en' && Object.prototype.hasOwnProperty.call(names, code)) {
      direction = names[code];
      if (prefs.language === 'zh-Hant') direction = direction.replace(/风/g,'風').replace(/东/g,'東').replace('无','無');
    }
    var condition = value.condition || {}, temp = degrees(value.temperature);
    if (!condition.text && !temp) throw new Error('Empty weather');
    return {
      city: value.city || body.city || '', text: condition.text || '', icon: condition.code || '',
      temperature: temp || '--', feelsLike: degrees(value.feelsLike),
      humidity: typeof value.humidity === 'number' && value.humidity >= 0 && value.humidity <= 1
        ? String(Math.round(value.humidity * 100)) : '',
      windDir: direction, windScale: typeof wind.scale === 'number' ? String(wind.scale) : ''
    };
  }
  var workerBase = 'https://weather.greenlandshadow.me';
  var workerFallback = 'https://clockmods-weather.ibristlecone.workers.dev', resolvedCity = null;
  function getPublicWeather(path, receive) {
    getWeather(workerBase + path, receive, workerFallback + path);
  }
  function fetchWeather() {
    if (!prefs.weather) return;
    if (prefs['weather-custom']) {
      if (!prefs['weather-url']) return;
      fetchCustomWeather();
      return;
    }
    var location = prefs['weather-location'].trim();
    if (!location) return;
    var lang = prefs.language === 'en' ? 'en' : prefs.language === 'zh-Hant' ? 'zh-hant' : 'zh';
    var key = lang + ':' + location;
    function current(city) {
      getPublicWeather('/weather/v1/current/' + city.coords + '?localTime=true&lang=' + lang, function (data) {
        data.city = city.name;
        showWeather(data);
      });
    }
    if (resolvedCity && resolvedCity.key === key) {
      current(resolvedCity);
      return;
    }
    getPublicWeather('/geo/v2/city/lookup?location=' + encodeURIComponent(location) +
      '&number=1&lang=' + lang, function (data) {
      var row = data.location && data.location[0];
      if (data.code !== '200' || !row || !row.id || !row.lat || !row.lon) throw new Error('Unknown city');
      var lat = Number(row.lat), lon = Number(row.lon);
      if (!(Math.abs(lat) <= 90 && Math.abs(lon) <= 180)) throw new Error('Invalid coordinates');
      resolvedCity = { key: key, name: row.name, coords: lat.toFixed(2) + '/' + lon.toFixed(2) };
      current(resolvedCity);
    });
  }
  function fetchCustomWeather() {
    var url = prefs['weather-url'].replace(/\{location\}/g,encodeURIComponent(prefs['weather-location']));
    // Upgrade a saved proxy URL while leaving unrelated custom endpoints unchanged.
    url = url.replace(/\/v7\/weather\/now(?=[?#]|$)/, '/weather');
    if (/\/weather(?:\?|$)/.test(url) && !/[?&]lang=/.test(url)) {
      url += (url.indexOf('?')<0?'?':'&')+'lang='+(prefs.language==='en'?'en':prefs.language==='zh-Hant'?'zh-hant':'zh');
    }
    if (url.indexOf('location=') < 0) url += (url.indexOf('?')<0?'?':'&')+'location='+encodeURIComponent(prefs['weather-location']);
    url = safeUrl(url); if (!url) { status('Invalid weather URL'); return; }
    getWeather(url, showWeather);
  }
  function showWeather(body) {
    weather = parseWeather(body);
    write('weather-cache', JSON.stringify(weather));
    status('');
    supportingItems();
  }
  function getWeather(url, receive, fallback) {
    var token = generation, xhr = new win.XMLHttpRequest(), failed = false;
    request = xhr;
    function unavailable() {
      // readyState 4 with status 0 can be followed by onerror or ontimeout.
      if (failed || token !== generation || request !== xhr) return;
      failed = true;
      if (fallback) getWeather(fallback, receive);
      else status('Weather unavailable');
    }
    xhr.onprogress = function (event) {
      if (event.loaded > 1048576) { failed = true; xhr.abort(); }
    };
    xhr.onreadystatechange = function () {
      if (failed || xhr.readyState !== 4 || token !== generation || request !== xhr) return;
      if (!xhr.status || xhr.status === 408 || (xhr.status >= 500 && xhr.status < 600)) {
        unavailable();
        return;
      }
      if (xhr.status >= 200 && xhr.status < 300 && xhr.responseText.length <= 1048576) {
        var body;
        try { body = JSON.parse(xhr.responseText); }
        catch (invalid) { unavailable(); return; }
        try { receive(body); }
        catch (ignore) { status('Weather response unavailable'); }
      } else status('Weather unavailable');
    };
    xhr.onerror = xhr.ontimeout = unavailable;
    try {
      xhr.open('GET', url, true);
      xhr.timeout = 15000;
      xhr.send(null);
    } catch (networkError) { unavailable(); }
  }
  function syncTime() {
    if (!prefs['network-time']) { offset = 0; return; }
    var url = safeUrl(prefs['time-url'] || win.location.href); if (!url) return;
    var token = generation, start = Date.now(), xhr = new win.XMLHttpRequest();
    xhr.open('HEAD',url,true); xhr.timeout = 10000;
    xhr.onreadystatechange = function () {
      if (xhr.readyState !== 4 || token !== generation || !prefs['network-time']) return;
      if (xhr.status >= 200 && xhr.status < 400) {
        var server = Date.parse(xhr.getResponseHeader('Date')), end = Date.now();
        if (isFinite(server)) offset = server+500-(start+end)/2;
      }
    }; xhr.send(null);
  }
  function configure() {
    layoutSignature = '';
    generation++; if (request) request.abort();
    win.clearInterval(weatherTimer); win.clearInterval(syncTimer);
    var theme = own(themes,prefs.theme) ? prefs.theme : 'classic', colors = themes[theme];
    var lines = node('clock-lines'); lines.className = 'clock-lines theme-'+theme.replace('ultimate.','')+(prefs['card-shadow']?' has-shadow':'');
    var background = color(prefs['background-color'], colors[0]), panel = color(prefs['panel-color'],colors[1]), accent = color(prefs['accent-color'],colors[2]);
    lines.style.backgroundColor = theme === 'classic' ? 'transparent' : panel;
    lines.style.borderColor = accent;
    node('clock-background').style.backgroundColor = background;
    node('clock-background').style.backgroundImage = prefs['use-image'] && /^data:image\//.test(image) ? 'url("'+image.replace(/"/g,'')+'")' : 'none';
    var automatic = theme !== 'classic' && prefs['auto-ink'];
    node('clock-time').style.color = automatic ? ink(panel) : color(prefs['time-color'],'#ffffff');
    node('clock-date').style.color = node('clock-lunar').style.color = node('clock-extra').style.color = automatic ? ink(panel) : color(prefs['date-color'],'#ffffff');
    var fonts = { system: 'Segoe UI, Microsoft YaHei, sans-serif', roboto: 'Roboto, Arial, sans-serif', segoe: 'Segoe UI, Microsoft YaHei, sans-serif', serif: 'Georgia, Times New Roman, serif', mono: 'Consolas, Courier New, monospace', inter: 'Arial, sans-serif', lora: 'Georgia, serif', bitcount_grid_double: 'Consolas, monospace' };
    lines.style.fontFamily = (prefs['font-name']?'"'+String(prefs['font-name']).replace(/["\\]/g,'')+'",':'')+(fonts[prefs.font] || fonts.system); lines.style.fontWeight = prefs['font-weight']==='auto'?(prefs.bold?'700':'400'):String(finite(prefs['font-weight'],400,100,900));
    node('clock-main').style.backgroundColor = 'transparent';
    node('clock-main').style.color = automatic && (theme === 'ultimate.dual_blocks' || theme === 'ultimate.bubbles') ? ink(accent) : '';
    node('clock-time').style.borderColor = accent;
    doc.documentElement.lang = prefs.language;localize(prefs.language);
    if (prefs.weather && !isPreview) { fetchWeather(); weatherTimer = win.setInterval(fetchWeather,finite(prefs['weather-interval'],30,5,1440)*60000); }
    if (prefs['network-time'] && !isPreview) { syncTime(); syncTimer = win.setInterval(syncTime,finite(prefs['sync-interval'],60,1,1440)*60000); } else offset=0;
    supportingItems();
  }
  node('settings-button').onclick = open; node('clock-face').ondblclick = open;
  node('clock-face').onkeydown = function (event) { if ((event || win.event).keyCode === 13) open(); };
  node('settings-close').onclick = node('settings-cancel').onclick = close;
  node('settings-apply').onclick = apply;
  node('settings-reset').onclick = function () { fill(defaults); draftImage = '';localize(defaults.language);preview(); };
  node('pref-time-scale').oninput = node('pref-date-scale').oninput = updateRange;
  node('pref-auto-ink').onchange = updateInkControls;
  node('pref-language').onchange = function () {
    localize(this.value);var input=node('pref-date-pattern');
    if(input.value==='yyyy年M月d日 EEEE' || input.value==='yyyy/MM/dd EEEE')input.value=this.value==='en'?'yyyy/MM/dd EEEE':'yyyy年M月d日 EEEE';
  };
  node('clear-background').onclick=function(){draftImage='';node('pref-use-image').checked=false;preview();};
  node('pref-theme').onchange = function () {
    var colors = themes[this.value] || themes.classic;
    node('pref-background-color').value = colors[0]; node('pref-panel-color').value = colors[1]; node('pref-accent-color').value = colors[2];
    updateInkControls();updateSizeControls();
  };
  node('pref-background-file').onchange = function () {
    var file = this.files && this.files[0]; if (!file) return;
    if (file.size > 16*1024*1024 || !/^image\//.test(file.type)) { status('Choose an image smaller than 16 MB'); return; }
    var reader = new win.FileReader(); reader.onload = function () { draftImage = String(reader.result); node('pref-use-image').checked = true;preview(); }; reader.readAsDataURL(file);
  };
  function fullscreenElement() { return doc.fullscreenElement || doc.msFullscreenElement || doc.webkitFullscreenElement; }
  function fullscreenLabel(language) {
    var button = node('fullscreen-button'), full = !!fullscreenElement();
    var label = language === 'en' ? (full ? 'Exit fullscreen' : 'Enter fullscreen') : language === 'zh-Hant' ? (full ? '退出全螢幕' : '進入全螢幕') : (full ? '退出全屏' : '进入全屏');
    button.title = label; button.setAttribute('aria-label', label); button.setAttribute('aria-pressed', String(full));
    button.setAttribute('data-source-title', label); button.setAttribute('data-source-aria-label', label);
    button.querySelector('path').setAttribute('d', full ? 'M5 16h3v3h2v-5H5v2zM8 8H5v2h5V5H8v3zm6 11h2v-3h3v-2h-5v5zm2-11V5h-2v5h5V8h-3z' : 'M7 14H5v5h5v-2H7v-3zm-2-4h2V7h3V5H5v5zm12 7h-3v2h5v-5h-2v3zM14 5v2h3v3h2V5h-5z');
  }
  function fullscreenChanged() { fullscreenLabel(prefs.language); revealCursor(); }
  node('fullscreen-button').onclick = function () {
    var element = doc.documentElement, enter = element.requestFullscreen || element.msRequestFullscreen || element.webkitRequestFullscreen;
    var exit = doc.exitFullscreen || doc.msExitFullscreen || doc.webkitExitFullscreen, result;
    try {
      if (fullscreenElement() && exit) result = exit.call(doc);
      else if (enter) result = enter.call(element);
      else { status('Fullscreen unavailable'); return; }
      if (result && typeof result.then === 'function') result.then(fullscreenChanged, function () { status('Fullscreen unavailable'); });
    } catch (ignore) { status('Fullscreen unavailable'); }
  };
  doc.addEventListener('fullscreenchange', fullscreenChanged, false);
  doc.addEventListener('MSFullscreenChange', fullscreenChanged, false);
  doc.addEventListener('webkitfullscreenchange', fullscreenChanged, false);
  doc.onkeydown = function (event) {
    event = event || win.event;
    if (doc.documentElement.className.indexOf('is-keyboard') < 0) doc.documentElement.className += ' is-keyboard';
    revealCursor();
    if (event.keyCode === 27) close();
    if (event.keyCode === 9 && node('settings-overlay').style.display !== 'none') {
      var controls = node('settings-panel').querySelectorAll('button, input, select'), first = controls[0], last = controls[controls.length-1];
      if (event.shiftKey && doc.activeElement === first) { last.focus(); event.preventDefault(); }
      else if (!event.shiftKey && doc.activeElement === last) { first.focus(); event.preventDefault(); }
    }
  };
  collectUi(node('settings-panel'));
  node('settings-panel').addEventListener('change',function(e){var input=e.target;if(input.id==='pref-date-size'||input.id==='pref-support-size'){input.value=Number(input.value)===0?'0':String(finite(input.value,24,8,80));}},false);
  node('settings-panel').addEventListener('input',preview,false);node('settings-panel').addEventListener('change',preview,false);
  doc.addEventListener('mousemove',function(){if(isPreview)return;doc.documentElement.className=doc.documentElement.className.replace(/ ?is-keyboard/g,'');revealCursor();},false);
  doc.addEventListener('mousedown',function(){doc.documentElement.className=doc.documentElement.className.replace(/ ?is-keyboard/g,'');revealCursor();},false);
  doc.addEventListener('touchstart',function(){if(!isPreview)revealCursor();},{passive:true});
  win.addEventListener('focus',revealCursor,false);
  var touchX=0,touchY=0,touchAt=0,lastTap=0;
  node('clock-face').addEventListener('touchstart',function(e){if(e.touches.length===1){touchX=e.touches[0].clientX;touchY=e.touches[0].clientY;touchAt=Date.now();}},false);
  node('clock-face').addEventListener('touchend',function(e){var t=e.changedTouches[0],now=Date.now();if(t&&now-touchAt<350&&Math.abs(t.clientX-touchX)<12&&Math.abs(t.clientY-touchY)<12){if(now-lastTap<400){e.preventDefault();open();lastTap=0;}else lastTap=now;}},false);
  win.addEventListener('message',function(e){if(isPreview&&e.source===win.parent&&e.data&&e.data.clockmodsPreview){prefs=e.data.prefs;image=e.data.image||'';weather=e.data.weather;configure();render();}},false);
  if(isPreview){show(node('clock-toolbar'),false);show(node('clock-status'),false);}
  track = doc.createElement('span'); track.className = 'carousel-track'; node('clock-weather').appendChild(track);
  win.onresize = function(){render();fitPreview();};
  show(node('clock-message'),false); show(node('settings-overlay'),false);
  load(); configure(); render(); if (!isPreview) revealCursor(); win.setInterval(function () { carousel(Date.now()); },40);
}());
