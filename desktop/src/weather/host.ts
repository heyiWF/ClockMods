// Only explicit legacy builds expose the local credential editor and signer.
export const DIRECT_WEATHER = import.meta.env.VITE_QWEATHER_DIRECT === 'true';
export const WEATHER_WORKER = 'https://weather.greenlandshadow.me';
export const WEATHER_FALLBACK = 'https://clockmods-weather.ibristlecone.workers.dev';

/** Only the assigned hostname receives a bearer token. A signing proxy has its own URL. */
export function isQWeatherHost(host: string): boolean {
  return host.length <= 253 && /^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+qweatherapi\.com$/i.test(host);
}
