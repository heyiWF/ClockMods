import { isDesktop, nativeUpdate } from '../desktop/bridge';
/**
 * Keeps the screen on while the clock is showing.
 *
 * Replaces FLAG_KEEP_SCREEN_ON. The lock is dropped whenever the page is hidden
 * and must be reacquired on return, which is what the visibility listener does.
 */

let sentinel: WakeLockSentinel | null = null;
let wanted = false;
let acquiring = false;

export async function requestWakeLock(): Promise<void> {
  wanted = true;
  if (isDesktop()) { nativeUpdate('keep_awake', { enabled: localStorage.getItem('desktop.keepAwake') !== 'false' }); return; }
  if (!('wakeLock' in navigator) || sentinel || acquiring) return;
  acquiring = true;
  try {
    const lock = await navigator.wakeLock.request('screen');
    if (!wanted) { await lock.release(); return; }
    sentinel = lock;
    lock.addEventListener('release', () => { if (sentinel === lock) sentinel = null; });
  } catch {
    // Denied (unsupported, low battery, or not user-activated yet); the clock
    // still works, the screen just sleeps normally.
    sentinel = null;
  } finally { acquiring = false; }
}

export async function releaseWakeLock(): Promise<void> {
  wanted = false;
  if (isDesktop()) { nativeUpdate('keep_awake', { enabled: false }); return; }
  const lock = sentinel;
  sentinel = null;
  if (!lock) return;
  try {
    await lock.release();
  } catch {
    /* already released */
  }
}

/** Re-acquires the lock when the page becomes visible again. */
export function installWakeLockHandlers(): void {
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && wanted) void requestWakeLock();
  });
}
