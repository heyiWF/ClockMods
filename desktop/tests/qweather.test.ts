/**
 * Ported from app/src/test/java/com/clockmods/weather/QWeatherSignerTest.java and
 * QWeatherClientTest.java. The Android signer used net.i2p.crypto:eddsa; this one
 * uses WebCrypto, so the test verifies the produced JWT against the matching
 * public key rather than comparing bytes.
 */
import { DIRECT_WEATHER, WEATHER_WORKER, WEATHER_FALLBACK } from '../src/weather/host';
import * as bridge from '../src/desktop/bridge';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { getPublicKeyAsync, verifyAsync } from '@noble/ed25519';
import {
  createToken,
  fetchCurrent,
  fetchDaily,
  locationAt,
  savedLocation,
  formatCoordinate,
  formatLocation,
  formatWarning,
  formatWarnings,
  parseDailyForecast,
} from '../src/weather/qweather';

/** DER prefix for a PKCS#8-wrapped Ed25519 private key, followed by the 32-byte seed. */
const PKCS8_PREFIX = Uint8Array.from([
  0x30, 0x2e, 0x02, 0x01, 0x00, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x04, 0x22, 0x04, 0x20,
]);

/** The same deterministic seed the Android test used: bytes 0..31. */
const SEED = Uint8Array.from({ length: 32 }, (_, index) => index);

function pkcs8Base64(seed: Uint8Array): string {
  const der = new Uint8Array(PKCS8_PREFIX.length + seed.length);
  der.set(PKCS8_PREFIX);
  der.set(seed, PKCS8_PREFIX.length);
  return Buffer.from(der).toString('base64');
}

function decodeBase64Url(value: string): Uint8Array {
  return new Uint8Array(Buffer.from(value.replace(/-/g, '+').replace(/_/g, '/'), 'base64'));
}

function decodeJson(value: string): Record<string, unknown> {
  return JSON.parse(Buffer.from(value.replace(/-/g, '+').replace(/_/g, '/'), 'base64').toString('utf8'));
}

describe('createToken', () => {
  it('creates a verifiable QWeather JWT', async () => {
    const token = await createToken('CREDENTIAL', 'DEVELOPER', 'PROJECT', pkcs8Base64(SEED), 1000);
    const parts = token.split('.');
    expect(parts).toHaveLength(3);

    const header = decodeJson(parts[0]);
    const payload = decodeJson(parts[1]);
    expect(header.alg).toBe('EdDSA');
    expect(header.kid).toBe('CREDENTIAL');
    expect(payload.iss).toBe('DEVELOPER');
    expect(payload.sub).toBe('PROJECT');
    // iat is backdated 30s and the token lives 900s, matching the Android signer.
    expect(payload.iat).toBe(970);
    expect(payload.exp).toBe(1870);
    // base64url, unpadded.
    expect(token).not.toContain('=');

    const publicKey = await getPublicKeyAsync(SEED);
    const signed = new TextEncoder().encode(`${parts[0]}.${parts[1]}`);
    expect(await verifyAsync(decodeBase64Url(parts[2]), signed, publicKey)).toBe(true);
  });

  it('accepts a PEM-wrapped key', async () => {
    const pem = `-----BEGIN PRIVATE KEY-----\n${pkcs8Base64(SEED)}\n-----END PRIVATE KEY-----`;
    await expect(createToken('C', 'D', 'P', pem, 1000)).resolves.toContain('.');
  });
});

describe('coordinate formatting', () => {
  it('sends longitude first with two decimals', () => {
    expect(formatLocation(22.5470000001, 114.0859)).toBe('114.09,22.55');
    expect(formatCoordinate(22.5470000001)).toBe('22.55');
  });
});

describe('warning text', () => {
  const alert = (event: string, color: string) => ({
    eventType: { name: event },
    color: { code: color },
  });

  it('prefers the headline when present', () => {
    expect(formatWarning({ headline: '深圳市气象台发布暴雨橙色预警' })).toBe(
      '深圳市气象台发布暴雨橙色预警'
    );
  });

  it('composes event, colour and suffix per language', () => {
    expect(formatWarning(alert('暴雨', 'orange'), 'zh')).toBe('暴雨橙色预警');
    expect(formatWarning(alert('暴雨', 'orange'), 'zh-hant')).toBe('暴雨橙色預警');
    expect(formatWarning(alert('Rainstorm', 'orange'), 'en')).toBe('Rainstorm Orange Warning');
  });

  it('omits the colour when absent', () => {
    expect(formatWarning({ eventType: { name: 'Rainstorm' } }, 'en')).toBe('Rainstorm Warning');
    expect(formatWarning({ eventType: { name: '暴雨' } }, 'zh')).toBe('暴雨预警');
  });

  it('returns null without an event name', () => {
    expect(formatWarning({})).toBeNull();
  });

  it('joins multiple alerts with newlines and caps at 20', () => {
    expect(formatWarnings([alert('暴雨', 'orange'), alert('台风', 'red')], 'zh')).toBe(
      '暴雨橙色预警\n台风红色预警'
    );
    expect(formatWarnings([], 'zh')).toBeNull();
    expect(formatWarnings(undefined, 'zh')).toBeNull();
    expect(
      formatWarnings(
        Array.from({ length: 25 }, () => alert('暴雨', 'orange')),
        'zh'
      )?.split('\n')
    ).toHaveLength(20);
  });
});

const point = {
  locationId: '101280601', city: '深圳市', district: '宝安', latitude: 22.547, longitude: 114.0859,
};

const config = {
  apiHost: '', credentialId: '', developerId: '', projectId: '', privateKeyBase64: '', proxy: 'https://proxy.test', lang: 'zh',
};

const dailyBody = {
  days: [
    null, {}, { forecastStartTime: 'invalid' },
    { forecastStartTime: '2026-08-07T00:00+08:00',
      temperatureMin: { value: 25.8 }, temperatureMax: { value: 33.3 },
      daytime: { temperatureMin: { value: 30 }, condition: { code: '100', text: '晴' },
        wind: { direction: { compass: 'sw' }, scale: 2 }, humidity: 0.63 },
      nighttime: { humidity: 0.92, condition: { code: '305', text: '小雨' } } },
    { forecastStartTime: '2026-08-08T00:00+08:00', temperatureMin: { value: -0.5 },
      temperatureMax: { value: 0 }, daytime: { condition: { code: '101', text: '多云' } } },
  ],
};

const currentBody = {
  validTime: '2026-12-27T01:30+08:00', condition: { text: '晴', code: '100' },
  temperature: { value: -6.49 }, feelsLike: { value: -8.5 }, humidity: 0.35,
  wind: { direction: { compass: 'wsw' }, scale: 2 },
  precipitation: { amount: { value: 0.05 }, intensity: { value: 2 } },
};

describe('parseDailyForecast', () => {
  it('keeps the local day and full-day temperatures with daytime conditions', () => {
    const data = parseDailyForecast(dailyBody, point, 1234, 'zh');
    expect(data.entries).toHaveLength(2);
    expect(data.entries[0]).toEqual({
      fxDate: '2026-08-07', tempMin: '26', tempMax: '33', iconDay: '100', textDay: '晴',
      windDirDay: '西南风', windScaleDay: '2', humidity: '63',
    });
    expect(data.entries[1]).toMatchObject({ fxDate: '2026-08-08', textDay: '多云',
      tempMin: '-1', tempMax: '0', humidity: '' });
    expect(data.locationId).toBe('101280601');
    expect(data.updatedAt).toBe(1234);
    expect(parseDailyForecast(dailyBody, point, 0, 'zh-hant').entries[0].windDirDay).toBe('西南風');
    expect(parseDailyForecast(dailyBody, point, 0, 'en').entries[0].windDirDay).toBe('SW');
  });

  it('rejects empty, dateless and malformed responses', () => {
    for (const body of [{}, { days: [] }, { days: [null, {}, { temperatureMin: { value: 1 } }] }]) {
      expect(() => parseDailyForecast(body, point, 0, 'zh')).toThrow('Empty daily forecast');
    }
  });
});

describe('QWeather requests', () => {
  const base = DIRECT_WEATHER ? 'https://proxy.test' : WEATHER_WORKER;
  afterEach(() => vi.unstubAllGlobals());

  function mockApi(...bodies: unknown[]) {
    const request = vi.fn(async (_url: string, _options: RequestInit) => {
      const body = bodies.shift();
      return body instanceof Response ? body : Response.json(body);
    });
    vi.stubGlobal('fetch', request);
    return request;
  }

  it('reverses coordinates only for GeoAPI, then uses actual coordinates for all measurements', async () => {
    const request = mockApi(
      { code: '200', location: [{ id: point.locationId, adm2: point.city, name: point.district,
        lat: '22.43', lon: '114.00' }] },
      currentBody, { alerts: [{ headline: '台风预警' }] },
      { indexes: [{ code: 'qaqi', aqiDisplay: '50', category: '优' }] }
    );
    const location = await locationAt(config, point.latitude, point.longitude, () => 1234);
    expect(location).toEqual(point);
    const now = await fetchCurrent(config, location, true, () => 1234);
    expect(request.mock.calls.map(([url]) => url)).toEqual([
      base + '/geo/v2/city/lookup?location=114.09,22.55&range=cn&number=1&lang=zh',
      base + '/weather/v1/current/22.55/114.09?localTime=true&lang=zh',
      base + '/weatheralert/v1/current/22.55/114.09?lang=zh',
      base + '/airquality/v1/current/22.55/114.09?lang=zh',
    ]);
    expect(request.mock.calls[0][1].headers).toEqual({});
    expect(now).toMatchObject({
      locationId: point.locationId, city: point.city, text: '晴', icon: '150', temperature: '-6',
      detail: { feelsLike: '-9', humidity: '35', windDir: '西南偏西风', windScale: '2',
        precip: '0.05', warning: '台风预警', aqiValue: '50', aqiCategory: '优' },
    });
  });

  it('uses stored coordinates including zero and falls back to GeoAPI only for a missing pair', async () => {
    const request = mockApi(
      { code: '200', location: [{ id: point.locationId, lat: '22.547', lon: '114.0859' }] },
      dailyBody, dailyBody
    );
    const zero = { ...point, latitude: 0, longitude: 0 };
    expect(await savedLocation(config, zero, () => 1000)).toEqual(zero);
    const location = await savedLocation(config, { ...point, latitude: Number.NaN }, () => 1000);
    expect(location).toEqual(point);
    await fetchDaily(config, location, () => 1000);
    await fetchDaily(config, location, () => 1000, 7);
    expect(request.mock.calls.map(([url]) => url)).toEqual([
      base + '/geo/v2/city/lookup?location=101280601&range=cn&number=1&lang=zh',
      base + '/weather/v1/daily/22.55/114.09?localTime=true&lang=zh&days=3',
      base + '/weather/v1/daily/22.55/114.09?localTime=true&lang=zh&days=7',
    ]);
  });

  it('keeps zero metrics and current conditions if optional requests fail', async () => {
    mockApi({ ...currentBody, validTime: '2026-12-27T07:00+08:00', temperature: { value: 0 },
      humidity: 0, feelsLike: null, wind: { scale: 0 }, precipitation: { amount: { value: 0 } } },
      Response.json({}, { status: 403 }), Response.json({}, { status: 500 }));
    expect(await fetchCurrent(config, point, true, () => 1000)).toMatchObject({
      icon: '100', temperature: '0', detail: { feelsLike: '', humidity: '0', windScale: '0',
        precip: '0', warning: null, aqiValue: null },
    });
  });

  it.skipIf(DIRECT_WEATHER)('retries network failures once, unsigned, then prefers the primary again', async () => {
    const request = mockApi(currentBody, currentBody);
    request.mockRejectedValueOnce(new TypeError('network'));
    await fetchCurrent(config, point, false, () => 1000);
    await fetchCurrent(config, point, false, () => 1000);
    const path = '/weather/v1/current/22.55/114.09?localTime=true&lang=zh';
    expect(request.mock.calls.map(([url]) => url)).toEqual([
      'https://weather.greenlandshadow.me' + path,
      'https://clockmods-weather.ibristlecone.workers.dev' + path,
      'https://weather.greenlandshadow.me' + path,
    ]);
    for (const [, options] of request.mock.calls) {
      expect(options).toMatchObject({ headers: {}, redirect: 'error' });
    }
    expect(request.mock.calls[1][1].signal).not.toBe(request.mock.calls[0][1].signal);
  });

  it.skipIf(DIRECT_WEATHER)('retries an HTML gateway response or a timeout with the same forecast parameters', async () => {
    const request = mockApi(new Response('<html>Unavailable</html>'), dailyBody, new Response('', { status: 408 }), dailyBody);
    for (let i = 0; i < 2; i++) await fetchDaily(config, point, () => 1000, 7);
    const path = '/weather/v1/daily/22.55/114.09?localTime=true&lang=zh&days=7';
    expect(request.mock.calls.map(([url]) => url)).toEqual(
      [WEATHER_WORKER, WEATHER_FALLBACK, WEATHER_WORKER, WEATHER_FALLBACK].map(host => host + path)
    );
  });

  it.skipIf(DIRECT_WEATHER)('stops after the fallback or a permanent error, including a non-JSON quota response', async () => {
    for (const status of [403, 404, 429, 503]) {
      const request = mockApi(new Response('Error', { status }), new Response('Error', { status }));
      await expect(fetchDaily(config, point, () => 1000)).rejects.toThrow(String(status));
      expect(request).toHaveBeenCalledTimes(status === 503 ? 2 : 1);
    }
  });

  it.runIf(DIRECT_WEATHER)('does not move custom proxy requests to a public endpoint', async () => {
    const request = mockApi(Response.json({}, { status: 503 }));
    await expect(fetchDaily(config, point, () => 1000)).rejects.toThrow('503');
    expect(request).toHaveBeenCalledTimes(1);
    expect(request.mock.calls[0][0]).toMatch(/^https:\/\/proxy\.test\//);
  });

  it.skipIf(DIRECT_WEATHER)('retries native desktop transport errors without a bearer token', async () => {
    const mode = vi.spyOn(bridge, 'isDesktop').mockReturnValue(true);
    const native = vi.spyOn(bridge, 'desktopFetch').mockRejectedValueOnce('HTTPS request failed')
      .mockResolvedValueOnce(Response.json(currentBody));
    try {
      await fetchCurrent(config, point, false, () => 1000);
      const path = '/weather/v1/current/22.55/114.09?localTime=true&lang=zh';
      expect(native.mock.calls).toEqual([[WEATHER_WORKER + path, null], [WEATHER_FALLBACK + path, null]]);
    } finally {
      native.mockRestore();
      mode.mockRestore();
    }
  });

  it.skipIf(DIRECT_WEATHER)('ignores legacy keys and endpoints and never retries directly on quota errors', async () => {
    const request = mockApi(Response.json({ code: '429' }, { status: 429 }));
    await expect(fetchCurrent({ ...config, proxy: '', apiHost: 'abc.xy.qweatherapi.com',
      privateKeyBase64: 'unused' }, point, false, () => 1000)).rejects.toThrow('429');
    expect(request).toHaveBeenCalledTimes(1);
    expect(request.mock.calls[0][0]).toMatch(/^https:\/\/weather\.greenlandshadow\.me\//);
    expect(request.mock.calls[0][1]?.headers).toEqual({});
  });

  it.runIf(DIRECT_WEATHER)('reads the clock for each signed request, including delayed detail calls', async () => {
    const direct = { ...config, proxy: '', credentialId: 'C', developerId: 'D', projectId: 'P',
      apiHost: 'abc.xy.qweatherapi.com', privateKeyBase64: pkcs8Base64(SEED) };
    const request = mockApi(currentBody, { alerts: [] }, { indexes: [] });
    const times = [1000, 1960, 2920];
    let index = 0;
    await fetchCurrent(direct, point, true, () => times[index++]);
    expect(request).toHaveBeenCalledTimes(3);
    const publicKey = await getPublicKeyAsync(SEED);
    for (const [i, [, options]] of request.mock.calls.entries()) {
      const bearer = new Headers(options.headers).get('Authorization')!;
      expect(bearer).toMatch(/^Bearer /);
      const [header, payload, sig] = bearer.slice(7).split('.');
      expect(decodeJson(header)).toEqual({ alg: 'EdDSA', kid: 'C' });
      expect(decodeJson(payload)).toEqual({ iss: 'D', sub: 'P', iat: times[i] - 30, exp: times[i] + 870 });
      const input = new TextEncoder().encode(header + '.' + payload);
      expect(await verifyAsync(decodeBase64Url(sig), input, publicKey)).toBe(true);
    }
  });

  it.runIf(DIRECT_WEATHER)('signs only direct requests to a dedicated host and checks error responses', async () => {
    const direct = { ...config, proxy: '', credentialId: 'C', developerId: 'D', projectId: 'P',
      apiHost: 'abc.xy.qweatherapi.com', privateKeyBase64: pkcs8Base64(SEED) };
    const request = mockApi(currentBody, {}, Response.json({ error: {} }, { status: 403 }));
    await expect(fetchCurrent({ ...direct, apiHost: 'devapi.qweather.com' }, point, false, () => 1000))
      .rejects.toThrow('Invalid QWeather API Host');
    await expect(fetchDaily(config, { ...point, latitude: 91 }, () => 1000)).rejects.toThrow('Invalid weather coordinates');
    expect(request).not.toHaveBeenCalled();
    await fetchCurrent(direct, point, false, () => 1000);
    expect(request.mock.calls[0][0]).toMatch(/^https:\/\/abc\.xy\.qweatherapi\.com\/weather\/v1\/current\//);
    expect(request.mock.calls[0][1]).toMatchObject({ redirect: 'error',
      headers: { Authorization: expect.stringMatching(/^Bearer /) } });
    await expect(fetchCurrent(config, point, false, () => 1000)).rejects.toThrow('Empty current weather');
    await expect(fetchDaily(config, point, () => 1000)).rejects.toThrow('403');
  });
});
