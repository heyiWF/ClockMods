import { isDesktop, desktopFetch } from '../desktop/bridge';
/** All weather paths use the Worker unless built for legacy direct access. */
import { DIRECT_WEATHER, WEATHER_WORKER, WEATHER_FALLBACK, isQWeatherHost } from './host';
import type { DailyForecast, DailyForecastData, WeatherDetail, WeatherDisplayData } from './models';

interface DirectWeatherConfig {
  apiHost: string;
  credentialId: string;
  developerId: string;
  projectId: string;
  privateKeyBase64: string;
}

export type QWeatherConfig = (DirectWeatherConfig | { apiHost?: never }) & {
  /** A non-empty proxy always receives unsigned requests. */
  proxy: string;
  /** QWeather `lang` value: zh / zh-hant / en. */
  lang: string;
};

const TIMEOUT_MS = 15000;

// ---- JWT signing ----

const encoder = new TextEncoder();

function base64Url(bytes: Uint8Array): string {
  let binary = '';
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

/** Accepts raw Base64 or a PEM block, with or without whitespace. */
function decodeBase64(value: string): Uint8Array {
  const cleaned = value
    .replace(/-----[A-Z ]+-----/g, '')
    .replace(/\s+/g, '')
    .replace(/-/g, '+')
    .replace(/_/g, '/');
  const padded = cleaned.padEnd(Math.ceil(cleaned.length / 4) * 4, '=');
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let index = 0; index < binary.length; index++) bytes[index] = binary.charCodeAt(index);
  return bytes;
}

let webCryptoUsable: boolean | null = null;

/**
 * Ed25519 in WebCrypto is recent (Chrome 137+, Safari 17+, Firefox 130+); probe
 * once and remember, so older browsers pay the fallback import only when needed.
 */
async function canUseWebCrypto(pkcs8: Uint8Array): Promise<boolean> {
  if (webCryptoUsable !== null) return webCryptoUsable;
  try {
    await crypto.subtle.importKey('pkcs8', toArrayBuffer(pkcs8), { name: 'Ed25519' }, false, [
      'sign',
    ]);
    webCryptoUsable = true;
  } catch {
    webCryptoUsable = false;
  }
  return webCryptoUsable;
}

function toArrayBuffer(bytes: Uint8Array): ArrayBuffer {
  return bytes.buffer.slice(bytes.byteOffset, bytes.byteOffset + bytes.byteLength) as ArrayBuffer;
}

async function sign(pkcs8: Uint8Array, message: Uint8Array): Promise<Uint8Array> {
  if (await canUseWebCrypto(pkcs8)) {
    const key = await crypto.subtle.importKey(
      'pkcs8',
      toArrayBuffer(pkcs8),
      { name: 'Ed25519' },
      false,
      ['sign']
    );
    const signature = await crypto.subtle.sign('Ed25519', key, toArrayBuffer(message));
    return new Uint8Array(signature);
  }
  // A PKCS#8 Ed25519 key ends with the 32-byte seed, which is what the pure-JS
  // implementation expects.
  const { signAsync } = await import('@noble/ed25519');
  return signAsync(message, pkcs8.slice(-32));
}

/**
 * Builds the QWeather JWT. `iat` is backdated 30 seconds to tolerate clock skew,
 * exactly as the Android signer did.
 */
export async function createToken(
  credentialId: string,
  developerId: string,
  projectId: string,
  privateKeyBase64: string,
  nowSeconds: number
): Promise<string> {
  const header = JSON.stringify({ alg: 'EdDSA', kid: credentialId });
  const issuedAt = Math.floor(nowSeconds) - 30;
  const payload = JSON.stringify({ iss: developerId, sub: projectId, iat: issuedAt, exp: issuedAt + 900 });
  const signingInput = `${base64Url(encoder.encode(header))}.${base64Url(encoder.encode(payload))}`;
  const signature = await sign(decodeBase64(privateKeyBase64), encoder.encode(signingInput));
  return `${signingInput}.${base64Url(signature)}`;
}

// ---- Request plumbing ----

export class QWeatherError extends Error {}

/** Bound decompressed data before JSON parsing, including chunked responses. */
export async function readWeatherJson(response: Response): Promise<Record<string, unknown>> {
  const limit = 1024 * 1024;
  if (Number(response.headers.get('content-length')) > limit) throw new QWeatherError('response too large');
  if (!response.body) throw new UnavailableProxy('empty response');
  const reader = response.body.getReader();
  const chunks: Uint8Array[] = []; let length = 0;
  try {
    while (true) {
      const { done, value } = await reader.read(); if (done) break;
      length += value.length;
      if (length > limit) { await reader.cancel(); throw new QWeatherError('response too large'); }
      chunks.push(value);
    }
  } finally { reader.releaseLock(); }
  const bytes = new Uint8Array(length); let offset = 0;
  for (const chunk of chunks) { bytes.set(chunk, offset); offset += chunk.length; }
  return JSON.parse(new TextDecoder().decode(bytes)) as Record<string, unknown>;
}

class UnavailableProxy extends QWeatherError {}

async function requestRaw(
  config: QWeatherConfig,
  path: string,
  nowSeconds: () => number
): Promise<Record<string, unknown>> {
  try {
    return await requestOnce(config, path, nowSeconds, WEATHER_WORKER);
  } catch (error) {
    // Never change a user-supplied destination or replay a signed request.
    if (DIRECT_WEATHER || !(error instanceof UnavailableProxy)) throw error;
    return requestOnce(config, path, nowSeconds, WEATHER_FALLBACK);
  }
}

async function requestOnce(
  config: QWeatherConfig,
  path: string,
  nowSeconds: () => number,
  publicProxy: string
): Promise<Record<string, unknown>> {
  const controller = new AbortController();
  const timeout = setTimeout(() => controller.abort(), TIMEOUT_MS);
  try {
    const headers: Record<string, string> = {};
    let url: string;
    if (!DIRECT_WEATHER) {
      url = publicProxy + path;
    } else if (config.proxy) {
      url = config.proxy + path;
    } else {
      if (!config.apiHost || !isQWeatherHost(config.apiHost)) throw new QWeatherError('Invalid QWeather API Host');
      url = `https://${config.apiHost}${path}`;
      headers.Authorization = `Bearer ${await createToken(
        config.credentialId,
        config.developerId,
        config.projectId,
        config.privateKeyBase64,
        nowSeconds()
      )}`;
    }
    const response = isDesktop()
      ? await desktopFetch(url, headers.Authorization?.replace(/^Bearer /, '') ?? null)
      : await fetch(url, { headers, signal: controller.signal, redirect: 'error' });
    // Both proxies share the same quota. Classify HTTP errors before decoding
    // the body so even a plain-text 429 cannot trigger a second request.
    if (!DIRECT_WEATHER && !response.ok) {
      const status = response.status;
      const message = 'QWeather error: ' + status;
      if (status === 408 || status >= 500) throw new UnavailableProxy(message);
      throw new QWeatherError(message);
    }
    const body = await readWeatherJson(response);
    if (!response.ok) {
      throw new QWeatherError(`QWeather error: ${body.code ?? response.status}`);
    }
    return body;
  } catch (error) {
    if (error instanceof QWeatherError) throw error;
    if (!DIRECT_WEATHER) {
      // Includes DNS, TLS, CORS, aborted requests, malformed JSON and native IPC failures.
      if (controller.signal.aborted) throw new UnavailableProxy('timeout');
      throw new UnavailableProxy('weather proxy unavailable');
    }
    if (error instanceof DOMException && error.name === 'AbortError') {
      throw new QWeatherError('timeout');
    }
    // A CORS rejection surfaces as an opaque TypeError; name it so the UI can
    // point at the proxy setting.
    if (error instanceof TypeError) throw new QWeatherError('network/CORS');
    throw error;
  } finally {
    clearTimeout(timeout);
  }
}

const str = (value: unknown, fallback = ''): string =>
  typeof value === 'string' ? value : fallback;

export function formatLocation(latitude: number, longitude: number): string {
  return `${longitude.toFixed(2)},${latitude.toFixed(2)}`;
}

export function formatCoordinate(value: number): string {
  return value.toFixed(2);
}

// ---- GeoAPI v2 (longitude,latitude) and Weather v1 (latitude/longitude) ----

export interface WeatherPoint {
  locationId: string;
  city: string;
  district: string;
  latitude: number;
  longitude: number;
}

type Json = Record<string, unknown>;

function record(value: unknown): Json {
  return value && typeof value === 'object' && !Array.isArray(value) ? value as Json : {};
}

export function validCoordinates(latitude: number, longitude: number): boolean {
  return Number.isFinite(latitude) && Number.isFinite(longitude)
    && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180;
}

function coordinates({ latitude, longitude }: WeatherPoint): string {
  if (!validCoordinates(latitude, longitude)) throw new QWeatherError('Invalid weather coordinates');
  return formatCoordinate(latitude) + '/' + formatCoordinate(longitude);
}

async function lookupLocation(config: QWeatherConfig, query: string, nowSeconds: () => number): Promise<Json> {
  const body = await requestRaw(
    config,
    `/geo/v2/city/lookup?location=${query}&range=cn&number=1&lang=${config.lang}`,
    nowSeconds
  );
  if (body.code !== '200') throw new QWeatherError(`QWeather error: ${body.code}`);
  const first = Array.isArray(body.location) ? record(body.location[0]) : {};
  if (!str(first.id)) throw new QWeatherError('No QWeather location');
  return first;
}

export async function locationAt(
  config: QWeatherConfig, latitude: number, longitude: number, nowSeconds: () => number
): Promise<WeatherPoint> {
  if (!validCoordinates(latitude, longitude)) throw new QWeatherError('Invalid weather coordinates');
  const location = await lookupLocation(config, formatLocation(latitude, longitude), nowSeconds);
  // The city name and cache ID come from GeoAPI. Keep the actual device coordinates.
  return { locationId: str(location.id), city: str(location.adm2), district: str(location.name),
    latitude, longitude };
}

export async function savedLocation(
  config: QWeatherConfig, point: WeatherPoint, nowSeconds: () => number
): Promise<WeatherPoint> {
  if (validCoordinates(point.latitude, point.longitude)) return point;
  const location = await lookupLocation(config, encodeURIComponent(point.locationId), nowSeconds);
  const latitude = Number.parseFloat(str(location.lat));
  const longitude = Number.parseFloat(str(location.lon));
  if (!validCoordinates(latitude, longitude)) throw new QWeatherError('Invalid weather coordinates');
  return { ...point, latitude, longitude };
}

function measurement(value: unknown): number | null {
  const number = record(value).value;
  return typeof number === 'number' && Number.isFinite(number) ? number : null;
}

function temperature(value: unknown): string {
  const celsius = measurement(value);
  return celsius === null ? '' : String(Math.sign(celsius) * Math.round(Math.abs(celsius)));
}

function humidity(value: unknown): string {
  return typeof value === 'number' && value >= 0 && value <= 1 ? String(Math.round(value * 100)) : '';
}

const WIND_NAMES: Record<string, string> = {
  n: '北风', nne: '东北偏北风', ne: '东北风', ene: '东北偏东风',
  e: '东风', ese: '东南偏东风', se: '东南风', sse: '东南偏南风',
  s: '南风', ssw: '西南偏南风', sw: '西南风', wsw: '西南偏西风',
  w: '西风', wnw: '西北偏西风', nw: '西北风', nnw: '西北偏北风',
  none: '无风', vrb: '风向不定',
};

function windDirection(wind: Json, lang: string): string {
  const code = str(record(wind.direction).compass).toLowerCase();
  if (lang !== 'en' && Object.hasOwn(WIND_NAMES, code)) {
    const name = WIND_NAMES[code];
    return lang === 'zh-hant' ? name.replace(/风/g, '風').replace(/东/g, '東').replace('无', '無') : name;
  }
  return code === 'none' ? 'Calm' : code === 'vrb' ? 'Variable' : code.toUpperCase();
}

function windScale(wind: Json): string {
  return typeof wind.scale === 'number' && Number.isFinite(wind.scale) ? String(wind.scale) : '';
}

// Weather v1 codes have no night variants. Use the API's local 07:00–19:00 daytime interval.
function currentIcon(code: string, localTime: string): string {
  const hour = Number(localTime.match(/^\d{4}-\d{2}-\d{2}T([01]\d|2[0-3]):/)?.[1]);
  if ((hour < 7 || hour >= 19) && /^(10[0-3]|30[01]|40[67])$/.test(code)) {
    return String(Number(code) + 50);
  }
  return code;
}

export async function fetchCurrent(
  config: QWeatherConfig, point: WeatherPoint, detailed: boolean, nowSeconds: () => number
): Promise<WeatherDisplayData> {
  const now = await requestRaw(
    config, `/weather/v1/current/${coordinates(point)}?localTime=true&lang=${config.lang}`, nowSeconds
  );
  const condition = record(now.condition);
  const temp = temperature(now.temperature);
  const text = str(condition.text);
  const code = str(condition.code);
  if (!temp && !text && !code) throw new QWeatherError('Empty current weather');
  const detail = detailed
    ? await buildDetail(config, now, point.latitude, point.longitude, nowSeconds)
    : null;
  return {
    locationId: point.locationId,
    city: point.city,
    district: point.district,
    text,
    icon: currentIcon(code, str(now.validTime)),
    temperature: temp || '--',
    updatedAt: Date.now(),
    detail,
  };
}

async function buildDetail(
  config: QWeatherConfig, now: Json, latitude: number, longitude: number, nowSeconds: () => number
): Promise<WeatherDetail> {
  const warning = await fetchWarning(config, latitude, longitude, nowSeconds);
  const air = await fetchAirQuality(config, latitude, longitude, nowSeconds);
  const wind = record(now.wind);
  const amount = measurement(record(now.precipitation).amount);
  return {
    feelsLike: temperature(now.feelsLike),
    humidity: humidity(now.humidity),
    windDir: windDirection(wind, config.lang),
    windScale: windScale(wind),
    precip: amount !== null && amount >= 0 ? String(amount) : '',
    warning,
    aqiValue: air.value,
    aqiCategory: air.category,
  };
}

async function fetchWarning(
  config: QWeatherConfig,
  latitude: number,
  longitude: number,
  nowSeconds: () => number
): Promise<string | null> {
  try {
    const body = await requestRaw(
      config,
      `/weatheralert/v1/current/${formatCoordinate(latitude)}/${formatCoordinate(
        longitude
      )}?lang=${config.lang}`,
      nowSeconds
    );
    return formatWarnings(body.alerts as Array<Record<string, unknown>> | undefined, config.lang);
  } catch {
    // Warnings are optional; a failure must not drop the rest of the detail line.
    return null;
  }
}

async function fetchAirQuality(
  config: QWeatherConfig,
  latitude: number,
  longitude: number,
  nowSeconds: () => number
): Promise<{ value: string | null; category: string | null }> {
  try {
    const body = await requestRaw(
      config,
      `/airquality/v1/current/${formatCoordinate(latitude)}/${formatCoordinate(
        longitude
      )}?lang=${config.lang}`,
      nowSeconds
    );
    const indexes = body.indexes as Array<Record<string, unknown>> | undefined;
    if (!indexes || indexes.length === 0) return { value: null, category: null };
    const preferred = indexes.find((index) => str(index.code) === 'qaqi') ?? indexes[0];
    const value = str(preferred.aqiDisplay);
    const category = str(preferred.category);
    return { value: value || null, category: category || null };
  } catch {
    return { value: null, category: null };
  }
}

export async function fetchDaily(
  config: QWeatherConfig, point: WeatherPoint, nowSeconds: () => number, days: 3 | 7 = 3
): Promise<DailyForecastData> {
  const body = await requestRaw(
    config, `/weather/v1/daily/${coordinates(point)}?localTime=true&lang=${config.lang}&days=${days}`,
    nowSeconds
  );
  return parseDailyForecast(body, point, Date.now(), config.lang);
}

export function parseDailyForecast(
  body: Json, point: WeatherPoint, updatedAt: number, lang: string
): DailyForecastData {
  const entries: DailyForecast[] = [];
  for (const item of Array.isArray(body.days) ? body.days : []) {
    const day = record(item);
    // Preserve the local date even if the user's device is in another time zone.
    const fxDate = str(day.forecastStartTime).match(/^(\d{4}-\d{2}-\d{2})T.+/)?.[1];
    if (!fxDate) continue;
    const daytime = record(day.daytime);
    const condition = record(daytime.condition);
    const wind = record(daytime.wind);
    const tempMin = temperature(day.temperatureMin);
    const tempMax = temperature(day.temperatureMax);
    if (!tempMin && !tempMax && !str(condition.code) && !str(condition.text)) continue;
    entries.push({
      fxDate, tempMin, tempMax,
      iconDay: str(condition.code),
      textDay: str(condition.text),
      windDirDay: windDirection(wind, lang),
      windScaleDay: windScale(wind),
      humidity: humidity(daytime.humidity),
    });
  }
  if (entries.length === 0) throw new QWeatherError('Empty daily forecast');
  return { locationId: point.locationId, city: point.city, district: point.district, updatedAt, entries };
}

// ---- Warning text ----

export function formatWarnings(
  alerts: Array<Record<string, unknown>> | undefined,
  lang = 'zh'
): string | null {
  if (!alerts || alerts.length === 0) return null;
  const warnings: string[] = [];
  for (const alert of alerts.slice(0, 20)) {
    const warning = formatWarning(alert, lang);
    if (warning) warnings.push(warning);
  }
  return warnings.length === 0 ? null : warnings.join('\n');
}

export function formatWarning(alert: Record<string, unknown>, lang = 'zh'): string | null {
  const headline = str(alert.headline).trim();
  if (headline) return headline;

  const eventType = alert.eventType as Record<string, unknown> | undefined;
  const event = eventType ? str(eventType.name).trim() : '';
  if (!event) return null;

  const color = alert.color as Record<string, unknown> | undefined;
  const colorCode = color ? str(color.code).trim() : '';
  if (lang === 'en') {
    const colorName = WARNING_COLORS.en[colorCode.toLowerCase()] ?? colorCode;
    return colorName ? `${event} ${colorName} Warning` : `${event} Warning`;
  }
  const traditional = lang === 'zh-hant';
  const table = traditional ? WARNING_COLORS.hant : WARNING_COLORS.hans;
  const colorName = colorCode ? (table[colorCode.toLowerCase()] ?? colorCode) : '';
  return event + colorName + (traditional ? '預警' : '预警');
}

const WARNING_COLORS: Record<'hans' | 'hant' | 'en', Record<string, string>> = {
  hans: {
    white: '白色',
    gray: '灰色',
    green: '绿色',
    blue: '蓝色',
    yellow: '黄色',
    amber: '琥珀色',
    orange: '橙色',
    red: '红色',
    purple: '紫色',
    black: '黑色',
  },
  hant: {
    white: '白色',
    gray: '灰色',
    green: '綠色',
    blue: '藍色',
    yellow: '黃色',
    amber: '琥珀色',
    orange: '橙色',
    red: '紅色',
    purple: '紫色',
    black: '黑色',
  },
  en: {
    white: 'White',
    gray: 'Gray',
    green: 'Green',
    blue: 'Blue',
    yellow: 'Yellow',
    amber: 'Amber',
    orange: 'Orange',
    red: 'Red',
    purple: 'Purple',
    black: 'Black',
  },
};
