import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { WeatherDisplayData, DailyForecastData } from '../src/weather/models';

const mocks = vi.hoisted(() => ({
  mode: 'manual', lat: 23, lon: 113, catalog: vi.fn(), weather: vi.fn(), forecast: vi.fn(), saveWeather: vi.fn(), saveForecast: vi.fn(),
}));
vi.mock('../src/core/prefs', () => ({
  WEATHER_LOCATION_MANUAL: 'manual', WEATHER_LOCATION_AUTOMATIC: 'automatic',
  prefs: {
    getWeatherLocationMode: () => mocks.mode, getWeatherLocationId: () => 'city',
    getWeatherCity: () => 'City', getWeatherDistrict: () => 'District',
    getWeatherLatitude: () => mocks.lat, getWeatherLongitude: () => mocks.lon,
    isWeatherConfigured: () => true, isWeatherDetailed: () => false,
    isClockUseEnglish: () => false, getTimeZoneId: () => '',
    getQWeatherApiHost: () => '', getQWeatherCredentialId: () => '', getQWeatherDeveloperId: () => '',
    getQWeatherProjectId: () => '', getQWeatherPrivateKey: () => '', getQWeatherProxy: () => '',
  },
}));
vi.mock('../src/core/i18n', () => ({ apiLang: () => 'zh', t: (key: string) => key }));
vi.mock('../src/core/time-source', () => ({ timeSource: { now: () => Date.now() } }));
vi.mock('../src/weather/cache', async (original) => ({
  ...await original<typeof import('../src/weather/cache')>(),
  FORECAST_MAX_AGE_MS: 3600000, getCachedWeather: () => null, getCachedForecast: () => null,
  saveWeather: mocks.saveWeather, saveForecast: mocks.saveForecast,
}));
vi.mock('../src/weather/city-catalog', () => ({ catalogIfLoaded: () => [], findById: mocks.catalog, loadCatalog: vi.fn() }));
vi.mock('../src/weather/qweather', () => ({
  fetchCurrent: mocks.weather, fetchDaily: mocks.forecast,
  validCoordinates: (lat: number, lon: number) => Number.isFinite(lat) && Number.isFinite(lon),
  savedLocation: (_config: unknown, point: unknown) => point,
  locationAt: vi.fn(),
}));
import { DailyForecastController, WeatherController } from '../src/weather/controller';

function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>(done => { resolve = done; });
  return { promise, resolve };
}
const flush = async () => { for (let i = 0; i < 8; i++) await Promise.resolve(); };
const data = (id: string) => ({ locationId: id, city: '', district: '', updatedAt: Date.now(),
  text: '晴', icon: '100', temperature: '25', detail: null, entries: Array.from({ length: 5 }, (_, index) => {
    const date = new Date();
    date.setDate(date.getDate() + index - 1);
    return { fxDate: [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'),
      String(date.getDate()).padStart(2, '0')].join('-'),
      tempMin: '', tempMax: '', iconDay: '', textDay: '', windDirDay: '', windScaleDay: '', humidity: '' };
  }) });

beforeEach(() => {
  vi.useFakeTimers(); vi.resetAllMocks(); mocks.mode = 'manual'; mocks.lat = 23; mocks.lon = 113;
  vi.stubGlobal('window', { setTimeout });
});
afterEach(() => { vi.clearAllTimers(); vi.useRealTimers(); vi.unstubAllGlobals(); });

for (const kind of ['weather', 'forecast'] as const) {
  describe(kind + ' request lifecycle', () => {
    const create = (listener = vi.fn()) => kind === 'weather'
      ? new WeatherController(listener) : new DailyForecastController(listener);
    const fetch = () => kind === 'weather' ? mocks.weather : mocks.forecast;
    const save = () => kind === 'weather' ? mocks.saveWeather : mocks.saveForecast;

    it('does not overwrite the cache after stopping', async () => {
      const pending = deferred<WeatherDisplayData & DailyForecastData>();
      fetch().mockReturnValueOnce(pending.promise);
      const listener = vi.fn(); const controller = create(listener);
      controller.start(30); await flush(); controller.stop();
      pending.resolve(data('stale')); await flush();
      expect(save()).not.toHaveBeenCalled();
      expect(listener.mock.calls.filter(([state]) => state.status === 'success')).toHaveLength(0);
      expect(vi.getTimerCount()).toBe(0);
    });

    it('keeps the newer response when requests complete out of order', async () => {
      const old = deferred<WeatherDisplayData & DailyForecastData>();
      const current = deferred<WeatherDisplayData & DailyForecastData>();
      fetch().mockReturnValueOnce(old.promise).mockReturnValueOnce(current.promise);
      const controller = create(); controller.start(30); await flush(); controller.refreshNow();
      current.resolve(data('new')); await flush();
      old.resolve(data('old')); await flush();
      expect(save()).toHaveBeenCalledTimes(1);
      expect(save()).toHaveBeenCalledWith(expect.objectContaining({ locationId: 'new' }), 'manual');
      controller.stop();
    });

    it('persists the source used for the request, even if preferences change', async () => {
      const pending = deferred<WeatherDisplayData & DailyForecastData>();
      fetch().mockReturnValueOnce(pending.promise);
      const controller = create(); controller.start(30); mocks.mode = 'automatic';
      pending.resolve(data('manual-city')); await flush();
      expect(save()).toHaveBeenCalledWith(expect.objectContaining({ locationId: 'manual-city' }), 'manual');
      controller.stop();
    });
  });
}

it('requests current weather and fills the new third date at midnight', async () => {
  vi.setSystemTime(new Date(2026, 11, 31, 23, 59, 55));
  const yesterday = data('city');
  yesterday.entries = yesterday.entries.slice(1, 4);
  mocks.weather.mockResolvedValue(yesterday);
  mocks.forecast.mockResolvedValueOnce(yesterday).mockResolvedValueOnce(yesterday)
    .mockImplementationOnce(async () => data('extended'));
  const listener = vi.fn();
  const weather = new WeatherController(vi.fn());
  const forecast = new DailyForecastController(listener);
  weather.start(60);
  forecast.start();
  await flush();
  await vi.advanceTimersByTimeAsync(5000);
  expect(mocks.weather).toHaveBeenCalledTimes(2);
  expect(mocks.forecast).toHaveBeenCalledTimes(3);
  expect(mocks.forecast.mock.calls[2]).toEqual([expect.anything(),
    { locationId: 'city', city: 'City', district: 'District', latitude: 23, longitude: 113 }, expect.any(Function), 7]);
  const signingTime = mocks.forecast.mock.calls[2][2];
  expect(signingTime()).toBe(Math.floor(Date.now() / 1000));
  vi.setSystemTime(Date.now() + 960_000);
  expect(signingTime()).toBe(Math.floor(Date.now() / 1000));
  expect(mocks.forecast.mock.calls[2][1]).toBe(mocks.forecast.mock.calls[1][1]);
  const rows = listener.mock.calls[listener.mock.calls.length - 1][0].data.entries;
  expect(rows.map((row: {fxDate: string}) => row.fxDate)).toContain('2027-01-03');
  weather.stop();
  forecast.stop();
});

it('keeps partial rows when the extended request fails and retries in five minutes', async () => {
  vi.setSystemTime(new Date(2027, 0, 1, 0, 0));
  const partial = data('city');
  partial.entries = partial.entries.slice(0, 3);
  mocks.forecast.mockResolvedValueOnce(partial).mockRejectedValueOnce(new Error('offline'))
    .mockResolvedValueOnce(data('city'));
  const listener = vi.fn();
  const controller = new DailyForecastController(listener);
  controller.start();
  await flush();
  expect(listener.mock.calls[listener.mock.calls.length - 1][0].data).toEqual(partial);
  await vi.advanceTimersByTimeAsync(5 * 60 * 1000);
  expect(listener.mock.calls[listener.mock.calls.length - 1][0].data.entries).toHaveLength(5);
  expect(mocks.forecast).toHaveBeenCalledTimes(3);
  controller.stop();
});

it('resolves old ID-only settings from the catalog for basic weather and forecasts', async () => {
  mocks.lat = Number.NaN; mocks.lon = Number.NaN;
  mocks.catalog.mockReturnValue({ latitude: 22.55, longitude: 114.09 });
  mocks.weather.mockResolvedValue(data('city'));
  mocks.forecast.mockResolvedValue(data('city'));
  const weather = new WeatherController(vi.fn());
  const forecast = new DailyForecastController(vi.fn());
  weather.start(60); forecast.start();
  await flush();
  for (const request of [mocks.weather, mocks.forecast]) {
    expect(request.mock.calls[0][1]).toMatchObject({ locationId: 'city', latitude: 22.55, longitude: 114.09 });
  }
  weather.stop(); forecast.stop();
});
