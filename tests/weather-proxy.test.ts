import { afterEach, describe, expect, it, vi } from 'vitest';
// @ts-expect-error The Worker is a standalone JS deployment without type declarations.
import worker from '../proxy/cloudflare-worker.js';

const host = 'example.xy.qweatherapi.com';
const base = 'https://clock-proxy.test';
const env = {
  QWEATHER_API_HOST: host, QWEATHER_CREDENTIAL_ID: 'test',
  QWEATHER_DEVELOPER_ID: 'developer', QWEATHER_PROJECT_ID: 'project',
  ALLOWED_ORIGIN: 'https://clock.test',
};

async function credentials() {
  const { privateKey } = await crypto.subtle.generateKey('Ed25519', true, ['sign', 'verify']) as CryptoKeyPair;
  const key = await crypto.subtle.exportKey('pkcs8', privateKey);
  return { ...env, QWEATHER_PRIVATE_KEY: Buffer.from(key).toString('base64') };
}

describe('signing proxy', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('signs each upstream call independently after expiry', async () => {
    const { publicKey, privateKey } = await crypto.subtle.generateKey('Ed25519', true, ['sign', 'verify']) as CryptoKeyPair;
    const key = await crypto.subtle.exportKey('pkcs8', privateKey);
    const config = { ...env, QWEATHER_PRIVATE_KEY: Buffer.from(key).toString('base64') };
    let now = 1000;
    vi.spyOn(Date, 'now').mockImplementation(() => now * 1000);
    const upstream = vi.fn(async (_url: string, _options: RequestInit) => {
      now += 960;
      return Response.json({ code: '200', location: [{ name: 'City', lat: '22', lon: '114' }] });
    });
    vi.stubGlobal('fetch', upstream);
    const reply = await worker.fetch(new Request(base + '/weather?location=101280601'), config);
    expect(reply.status).toBe(200);
    expect(upstream).toHaveBeenCalledTimes(2);
    for (const [i, [, options]] of upstream.mock.calls.entries()) {
      const bearer = new Headers(options.headers).get('Authorization')!;
      expect(bearer).toMatch(/^Bearer /);
      const [header, payload, sig] = bearer.slice(7).split('.');
      const decode = (value: string) => JSON.parse(Buffer.from(value, 'base64url').toString());
      expect(decode(header)).toEqual({ alg: 'EdDSA', kid: 'test' });
      const iat = 970 + 960 * i;
      expect(decode(payload)).toEqual({ iss: 'developer', sub: 'project', iat, exp: iat + 900 });
      const input = new TextEncoder().encode(header + '.' + payload);
      expect(await crypto.subtle.verify('Ed25519', publicKey, Buffer.from(sig, 'base64url'), input)).toBe(true);
    }
  });

  it('signs v1 and GeoAPI requests on the dedicated host without forwarding client credentials', async () => {
    const upstream = vi.fn(async (_url: string, _options: RequestInit) => Response.json({ ok: true }));
    vi.stubGlobal('fetch', upstream);
    const config = await credentials();
    for (const path of [
      '/weather/v1/current/22.55/114.09?localTime=true&lang=zh',
      '/weather/v1/daily/-33.86/151.21?days=3&localTime=true&lang=en',
      '/weather/v1/hourly/0/0?hours=24',
      '/geo/v2/city/lookup?location=114.09,22.55',
      '/airquality/v1/current/22.55/114.09',
      '/weatheralert/v1/current/22.55/114.09',
    ]) {
      const request = new Request(base + path, { headers: { Authorization: 'untrusted' } });
      const reply = await worker.fetch(request, config);
      expect(reply.status).toBe(200);
      expect(await reply.json()).toEqual({ ok: true });
      expect(reply.headers.get('access-control-allow-origin')).toBe(env.ALLOWED_ORIGIN);
      const { Authorization } = upstream.mock.calls.at(-1)![1].headers as Record<string, string>;
      const claims = JSON.parse(Buffer.from(Authorization.split('.')[1], 'base64url').toString());
      expect(claims).toMatchObject({ iss: 'developer', sub: 'project' });
      expect(upstream).toHaveBeenLastCalledWith('https://' + host + path, {
        headers: { Authorization: expect.stringMatching(/^Bearer /) }, redirect: 'error',
      });
    }
  });

  it('skips signing for clock probes, invalid paths, missing hosts and retired hosts', async () => {
    const upstream = vi.fn();
    vi.stubGlobal('fetch', upstream);
    const probe = await worker.fetch(new Request(base, { method: 'HEAD' }), {});
    expect(probe.status).toBe(204);
    expect(probe.headers.get('access-control-expose-headers')).toBe('date');
    expect(Date.parse(probe.headers.get('date'))).toBeGreaterThan(0);
    expect((await worker.fetch(new Request(base, { method: 'OPTIONS' }), {})).status).toBe(204);
    for (const path of ['/v7/weather/now?location=101010100', '/weather/v1/unknown/1/2',
      '/weather/v1/current/91/0', '/weather/v1/current/0/181', '/geo/v2/city/other']) {
      expect((await worker.fetch(new Request(base + path), env)).status).toBe(404);
    }
    for (const value of ['', 'api.qweather.com', 'devapi.qweather.com', 'example.qweatherapi.com.invalid']) {
      const reply = await worker.fetch(new Request(base + '/weather/v1/current/1/2'),
        { ...env, QWEATHER_API_HOST: value });
      expect(reply.status).toBe(500);
      expect(await reply.json()).toMatchObject({ error: expect.stringContaining('QWEATHER_API_HOST') });
    }
    const missing = await worker.fetch(new Request(base + '/weather/v1/current/1/2'),
      { ...await credentials(), QWEATHER_DEVELOPER_ID: '' });
    expect(missing.status).toBe(500);
    expect(upstream).not.toHaveBeenCalled();
  });

  it('looks up the legacy city ID and returns the v1 payload with a city label', async () => {
    const upstream = vi.fn()
      .mockResolvedValueOnce(Response.json({ code: '200', location: [
        { name: '南山', lat: '22.5367', lon: '113.926' },
      ] }))
      .mockResolvedValueOnce(Response.json({ condition: { text: '晴' }, temperature: { value: 0 } }));
    vi.stubGlobal('fetch', upstream);
    const reply = await worker.fetch(new Request(base + '/weather?location=101280601&lang=zh-hant'), await credentials());
    expect(reply.status).toBe(200);
    expect(await reply.json()).toMatchObject({ city: '南山', temperature: { value: 0 } });
    expect(upstream.mock.calls.map(([url]) => url)).toEqual([
      'https://' + host + '/geo/v2/city/lookup?location=101280601&number=1&lang=zh-hant',
      'https://' + host + '/weather/v1/current/22.54/113.93?localTime=true&lang=zh-hant',
    ]);
  });

  it('never requests a forecast with missing coordinates', async () => {
    const upstream = vi.fn().mockResolvedValueOnce(Response.json({ code: '200', location: [{}] }));
    vi.stubGlobal('fetch', upstream);
    const reply = await worker.fetch(new Request(base + '/weather?location=101280601'), await credentials());
    expect(reply.status).toBe(404);
    expect(upstream).toHaveBeenCalledTimes(1);
  });
});
