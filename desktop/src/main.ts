import { desktopFullscreen } from './desktop/fullscreen';
import { isDesktop, installNativeAlerts, nativeUpdate } from './desktop/bridge';
import { installDesktopShell } from './desktop/shell';
import { installFullscreenButtons } from './ui/fullscreen';
import { installIdleCursor } from './ui/idle-cursor';
import { DisplaySettings } from './core/display-settings';
/**
 * Application entry point.
 *
 * Replaces ProMainActivity's onCreate: apply the stored orientation, keep the
 * screen awake, load the offline data sets, wire the pages into the router and
 * restore the page that was showing last.
 */
import './styles/tokens.css';
import './styles/fonts.css';
import './styles/material.css';
import './styles/base.css';
import './styles/clock.css';
import './styles/calendar.css';
import './styles/timers.css';
import './styles/settings.css';

import { prefs } from './core/prefs';
import { refreshLanguage, t } from './core/i18n';
import { ensureFontLoaded } from './core/fonts';
import { applyScreenOrientation } from './core/orientation';
import { installWakeLockHandlers, releaseWakeLock, requestWakeLock } from './core/wake-lock';
import { timeSource } from './core/time-source';
import { loadHolidays } from './lunar/holidays';
import { loadWeatherIcons } from './weather/icons';
import { Router } from './app/router';
import { openSettings } from './app/settings-panel';
import { ClockPage } from './pages/clock';
import { CalendarPage } from './pages/calendar';
import { PomodoroPage } from './pages/timer';
import { CountdownPage } from './pages/countdown';
import { StopwatchPage } from './pages/stopwatch';
import { alarmControls } from './ui/alarm-settings';
import { restoreReminders } from './ui/tool-reminders';
import { AlarmPage } from './pages/alarm';
import { HourlyChime } from './ui/chime';
import { toast } from './ui/toast';
import { installRipples } from './ui/ripple';

async function boot(): Promise<void> {
  if(isDesktop()) await import('./desktop/font-library').then(m=>m.refreshFonts()).catch(console.error);
  if (isDesktop() && new URLSearchParams(location.search).has('widget')) {
    await (await import('./desktop/widgets')).bootWidget(); return;
  }
  document.documentElement.lang = document.documentElement.lang || 'zh-Hans';
  refreshLanguage();

  await Promise.all([
    ensureFontLoaded(prefs.getFontFamily(), prefs.getFontWeight()),
    loadWeatherIcons(),
    loadHolidays(),
  ]);

  refreshShellLanguage();
  timeSource.configure();
  void applyScreenOrientation();
  installWakeLockHandlers();
  // One delegated listener gives every M3 surface a press ripple, including the
  // ones the pages build later.
  installRipples();
  installIdleCursor();
  installFullscreenButtons(document, isDesktop() ? desktopFullscreen() : undefined);

  const container = document.getElementById('pages')!;
  const nav = document.getElementById('nav')!;
  const router = new Router(container, nav);

  const displaySettings = new DisplaySettings();
  const showSettings = () => {
    openSettings(async (languageChanged) => {
      timeSource.configure();
      displaySettings.refresh();
      const orientationApplied = await applyScreenOrientation();
      if (languageChanged) { refreshLanguage(); refreshShellLanguage(); }
      await router.refreshAll();
      if(!orientationApplied || !document.querySelector('.settings-sheet[open]'))toast(t(orientationApplied ? 'settings_applied' : 'orientation_lock_unsupported'));
    });
  };

  const clock = new ClockPage(page('clock'), showSettings);
  if(globalThis.indexedDB) void import('./desktop/calendar-library').then(m=>m.startCalendarSync());
  const calendar = new CalendarPage(page('calendar'), showSettings);
  const pomodoro = new PomodoroPage(page('pomodoro'));
  const alarm = new AlarmPage(page('alarm'));
  const countdown = new CountdownPage(page('countdown'));
  const stopwatch = new StopwatchPage(page('stopwatch'));
  restoreReminders(id => { if (id === 'pomodoro') pomodoro.startNext(); else alarm.snooze(id); });

  // Registration order defines the swipe order and matches the ProPage enum.
  router.register(clock);
  router.register(calendar);
  router.register(pomodoro);
  router.register(alarm);
  router.register(countdown);
  router.register(stopwatch);
  window.addEventListener('font-library-changed',()=>void router.refreshAll());

  await router.refreshAll();
  router.navigate(prefs.getLastPage() || 'clock');

  // The hourly chime overlays every page, exactly as the Android view did.
  const chime = new HourlyChime(document.getElementById('chime-layer')!);
  chime.start();



  const originalTitle = document.title;
  let statusTick = 0;
  const updateTimingStatus = () => {
    const lines = [...countdown.timingStatus(), ...pomodoro.timingStatus(), ...stopwatch.timingStatus()];
    const title = lines.length ? lines.join(' · ') + ' — ' + originalTitle : originalTitle;
    if (document.title !== title) {
      document.title = title;
      if (isDesktop()) void nativeUpdate('timing_status', { title });
    }
    if (lines.length && !statusTick) statusTick = window.setInterval(updateTimingStatus, 1000);
    if (!lines.length && statusTick) { clearInterval(statusTick); statusTick = 0; }
  };
  window.addEventListener('clockmods-timing-change', updateTimingStatus);
  updateTimingStatus();

  let awake: boolean | undefined;
  const updateAwake = (force = false) => {
    const page = router.activePage;
    const ringing = document.getElementById('alarm-layer')?.hidden === false;
    const wanted = document.visibilityState === 'visible' &&
      (ringing || page?.immersive || (alarmControls().awake && page?.timingActive === true));
    if (awake === wanted && !force) return;
    awake = wanted;
    if (wanted) void requestWakeLock(); else void releaseWakeLock();
  };
  updateAwake();
  window.addEventListener('clockmods-timing-change', () => updateAwake());
  document.addEventListener('visibilitychange', () => updateAwake());
  document.addEventListener('pointerdown', () => updateAwake(true), { once: true });

  if (isDesktop()) {
    const drain = await installNativeAlerts();
    await installDesktopShell(router);
    await drain();
  }
}

function refreshShellLanguage():void {
 document.getElementById('nav')?.setAttribute('aria-label',prefs.isClockUseEnglish()?'Navigation':prefs.getClockLanguage()==='zh-Hant'?'功能導覽':'功能导航');
 for(const button of document.querySelectorAll<HTMLElement>('[data-nav]')) { const text=t('pro_page_'+button.dataset.nav);const label=button.querySelector('.m3-nav-item__label');if(label)label.textContent=text;button.setAttribute('aria-label',text); }
 for(const page of document.querySelectorAll<HTMLElement>('.page'))page.setAttribute('aria-label',t('pro_page_'+page.dataset.page));
 for(const button of document.querySelectorAll<HTMLElement>('[data-open-settings],.settings-fab'))button.setAttribute('aria-label',t('open_settings_accessibility'));
}

function page(name: string): HTMLElement {
  const element = document.querySelector<HTMLElement>(`.page[data-page='${name}']`);
  if (!element) throw new Error(`missing page container: ${name}`);
  return element;
}


void boot().then(() => {
  document.documentElement.dataset.clockmodsReady = 'true';
  window.dispatchEvent(new Event('clockmods:ready'));
}).catch(error => {
  console.error(error);
  window.dispatchEvent(new Event('clockmods:boot-error'));
});
