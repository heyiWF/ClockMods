/** Only the assigned hostname receives a bearer token. A signing proxy has its own URL. */
export function isQWeatherHost(host: string): boolean {
  return host.length <= 253 && /^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+qweatherapi\.com$/i.test(host);
}
