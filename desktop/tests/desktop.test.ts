// @vitest-environment jsdom
import { beforeEach, describe, expect, it, vi } from "vitest";
const ipc = vi.hoisted(() => ({
  invoke: vi.fn().mockResolvedValue(undefined),
}));
vi.mock("@tauri-apps/api/core", () => ipc);
vi.mock("@tauri-apps/api/event", () => ({
  listen: vi.fn().mockResolvedValue(() => {}),
  emit: vi.fn(),
}));
import { nativeUpdate, desktopFetch } from "../src/desktop/bridge";
import {
  validWidget,
  WIDGET_THEMES,
  type WidgetConfig,
} from "../src/desktop/widgets";
import { AlarmPage } from "../src/pages/alarm";
import { CountdownPage } from "../src/pages/countdown";
const widget: WidgetConfig = {
  id: "widget-test",
  kind: "digital",
  theme: "paper",
  timeZone: "Asia/Shanghai",
  use24Hour: true,
  showSeconds: true,
  opacity: 0.9,
  scale: 1,
};
beforeEach(() => {
  localStorage.clear();
  vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(null);
  ipc.invoke.mockReset().mockResolvedValue(undefined);
  Object.defineProperty(window, "__TAURI_INTERNALS__", {
    value: {},
    configurable: true,
  });
  document.body.innerHTML = '<div id="toast-root"></div><div id="timer"></div>';
});
describe("desktop integration", () => {
  it("validates independent widget settings, including all six styles", () => {
    for (const theme of WIDGET_THEMES)
      expect(validWidget({ ...widget, theme })).toBe(true);
    for (const change of [
      { timeZone: "bad/zone" },
      { opacity: NaN },
      { scale: 3 },
      { id: "../escape" },
      { kind: "iframe" },
      { theme: "remote" },
    ])
      expect(validWidget({ ...widget, ...change })).toBe(false);
  });
  it("serializes native start and cancel operations", async () => {
    nativeUpdate("schedule_timer", {
      kind: "countdown",
      deadline: Date.now() + 10000,
    });
    nativeUpdate("schedule_timer", { kind: "countdown", deadline: null });
    await vi.waitFor(() => expect(ipc.invoke).toHaveBeenCalledTimes(2));
    expect(ipc.invoke.mock.calls.map((c) => c[1].deadline)).toEqual([
      expect.any(Number),
      null,
    ]);
  });
  it("confirms a user-enabled alarm with the deadline saved by the native scheduler", async () => {
    vi.spyOn(HTMLCanvasElement.prototype, "getContext").mockReturnValue(null);
    document.body.insertAdjacentHTML("beforeend", '<div id="alarm-layer"></div>');
    localStorage.setItem("pro_alarm.enabled", "false");
    const page = new AlarmPage(document.querySelector("#timer")!);
    await vi.waitFor(() => expect(ipc.invoke).toHaveBeenCalledTimes(2));
    expect(document.querySelector("#alarm-confirmation")).toBeNull();

    const toggle = document.querySelector<HTMLInputElement>(".alarm-switch")!;
    ipc.invoke.mockResolvedValueOnce(Date.now() + 35_000);
    toggle.click();
    await vi.waitFor(() => {
      expect(document.querySelector("#alarm-confirmation")?.textContent).toContain("1 分钟内");
    });
    document.querySelector("#alarm-confirmation")!.remove();
    document.querySelector<HTMLInputElement>(".alarm-switch")!.click();
    page.start();
    await vi.waitFor(() => expect(ipc.invoke).toHaveBeenCalledTimes(4));
    expect(document.querySelector("#alarm-confirmation")).toBeNull();
    vi.restoreAllMocks();
  });
  it("uses the bounded native HTTPS bridge for the desktop response", async () => {
    ipc.invoke.mockResolvedValue({
      status: 200,
      body: '{"temperature":{"value":21.4}}',
      date: "Thu, 15 Oct 2026 00:00:00 GMT",
    });
    const response = await desktopFetch(
      "https://abc.xy.qweatherapi.com/weather/v1/current/39.92/116.41?localTime=true&lang=zh",
      "jwt",
    );
    expect(await response.json()).toEqual({ temperature: { value: 21.4 } });
    expect(ipc.invoke).toHaveBeenCalledWith("desktop_http", {
      url: "https://abc.xy.qweatherapi.com/weather/v1/current/39.92/116.41?localTime=true&lang=zh",
      token: "jwt",
      head: false,
    });
  });
  it("completes a countdown on another page from a native event", async () => {
    const deadline = Date.now() - 1000;
    localStorage.setItem("pro_timers.countdown_running", "true");
    localStorage.setItem("pro_timers.countdown_deadline", String(deadline));
    localStorage.setItem("pro_timers.countdown_duration", "1000");
    localStorage.setItem("pro_timers.countdown_remaining", "1000");
    const page = new CountdownPage(document.getElementById("timer")!);
    page.stop();
    window.dispatchEvent(
      new CustomEvent("clockmods-alert", {
        detail: { id: "countdown-" + deadline, kind: "countdown", deadline },
      }),
    );
    expect(JSON.parse(localStorage.getItem("pro_timers.countdowns")!)[0].deadline).toBe(0);
    expect(document.querySelector(".timer-display")?.textContent).toBe(
      "00:00:00",
    );
  });
});
