package com.clockmods.pro.alarm;

import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import java.util.LinkedHashMap;

/** Simultaneous occurrences queue independently; dismissing one never cancels another's schedule. */
public final class AlarmRingingService extends Service {
    private static final long RAMP_MILLIS = 20_000L;
    private static final long RAMP_STEP_MILLIS = 200L;
    private final LinkedHashMap<Long, AlarmSpec> queue = new LinkedHashMap<>();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long activeId;
    private Ringtone ringtone;
    private MediaPlayer player;
    private long rampStart;
    private float rampFrom;
    private float rampTo;
    private Vibrator vibrator;
    private PowerManager.WakeLock wakeLock;
    private AudioFocusRequest focus;
    private final Runnable timeout = () -> dismiss(activeId, false);
    private final Runnable rampStep = new Runnable() {
        @Override public void run() {
            MediaPlayer active = player;
            if (active == null) return;
            float progress = Math.min(1f,
                    (SystemClock.elapsedRealtime() - rampStart) / (float) RAMP_MILLIS);
            float volume = rampFrom + (rampTo - rampFrom) * progress;
            active.setVolume(volume, volume);
            if (progress < 1f) handler.postDelayed(this, RAMP_STEP_MILLIS);
        }
    };
    private final android.content.BroadcastReceiver screenOff = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction()) && activeId != 0
                    && AlarmPreferences.enabled(context, AlarmPreferences.POWER)) dismiss(activeId, true);
        }
    };
    @Override public void onCreate() {
        super.onCreate();
        androidx.core.content.ContextCompat.registerReceiver(this, screenOff,
                new android.content.IntentFilter(Intent.ACTION_SCREEN_OFF), androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED);
        AlarmStore store = new AlarmStore(this);
        for (Long id : store.pendingRings().keySet()) { AlarmSpec alarm = store.find(id); if (alarm != null) queue.put(id, alarm); }
        PowerManager power = getSystemService(PowerManager.class);
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ClockMods:alarm");
        wakeLock.acquire(AlarmStore.RING_TIMEOUT_MILLIS + 60_000L);
        VibratorManager manager = getSystemService(VibratorManager.class);
        vibrator = manager == null ? null : manager.getDefaultVibrator();
    }
    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) {
            if (activeId == 0) playNext(true);
            return START_STICKY;
        }
        long id = intent.getLongExtra(AlarmScheduler.EXTRA_ID, activeId);
        if (AlarmDelivery.NEXT.equals(intent.getAction())) {
            AlarmSpec finished = queue.get(id);
            if (finished != null && finished.isTimer() && !finished.countdown) {
                com.clockmods.pro.timer.TimerCompletion.startNext(this, finished.completedDeadline);
                dismiss(id, false);
            } else if (activeId == 0) {
                playNext(false);
            }
        } else if (AlarmDelivery.STOP.equals(intent.getAction()) || AlarmDelivery.SNOOZE.equals(intent.getAction())) {
            dismiss(id, AlarmDelivery.SNOOZE.equals(intent.getAction()));
        } else {
            AlarmStore store = new AlarmStore(this);
            if (!queue.containsKey(id) && store.pendingRings().containsKey(id)) {
                AlarmSpec alarm = store.find(id);
                if (alarm != null) queue.put(id, alarm);
            }
            if (activeId == 0) playNext(true);
            else startForeground(100, AlarmDelivery.notification(this, queue.get(activeId), queue.size()));
        }
        return START_STICKY;
    }
    private void dismiss(long id, boolean snooze) {
        AlarmSpec ringing = queue.get(id);
        if (snooze && ringing != null && ringing.isTimer()) {
            if (activeId == 0) playNext(true);
            return;
        }
        queue.remove(id);
        AlarmStore store = new AlarmStore(this);
        store.forgetRing(id);
        if (ringing != null && snooze) {
            AlarmSpec saved = store.find(id);
            if (saved != null) {
                saved.snoozeAt = System.currentTimeMillis() + saved.snoozeMinutes * 60_000L;
                store.save(saved); AlarmScheduler.schedule(this, saved);
            }
        }
        if (id < 0 && !snooze) store.delete(id);
        if (activeId == 0 || activeId == id || queue.isEmpty()) {
            stopAudio(); stopForeground(STOP_FOREGROUND_REMOVE); activeId = 0;
            // A ring that was only announced through the fallback notification never became foreground.
            getSystemService(android.app.NotificationManager.class).cancel(100);
            playNext(false);
        }
        else startForeground(100, AlarmDelivery.notification(this, queue.get(activeId), queue.size()));
    }
    private void playNext(boolean foregroundStart) {
        if (queue.isEmpty()) {
            // Even an obsolete startForegroundService intent must satisfy its foreground deadline.
            if (foregroundStart) startForeground(100, AlarmDelivery.notification(this, null, 0));
            new AlarmStore(this).setRingingId(0); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); return;
        }
        AlarmSpec alarm = queue.values().iterator().next(); activeId = alarm.id;
        AlarmStore store = new AlarmStore(this);
        long deadline = alarm.isTimer() ? 0 : store.beginAlarmRing(activeId);
        store.setRingingId(activeId);
        startForeground(100, AlarmDelivery.notification(this, alarm, queue.size()));
        AudioAttributes attributes = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes).setOnAudioFocusChangeListener(change -> {}).build();
        getSystemService(AudioManager.class).requestAudioFocus(focus);
        if (!"silent".equals(alarm.ringtone)) {
            Uri uri = "default".equals(alarm.ringtone) ? RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) : Uri.parse(alarm.ringtone);
            boolean ramped = !alarm.isTimer() && AlarmPreferences.enabled(this, AlarmPreferences.VOLUME_RAMP)
                    && playRamped(uri, attributes,
                            AlarmPreferences.volumeRampMin(this), AlarmPreferences.volumeRampMax(this));
            if (!ramped && !playRingtone(uri, attributes))
                playRingtone(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attributes);
        }
        if (alarm.vibrate && vibrator != null && vibrator.hasVibrator())
            vibrator.vibrate(VibrationEffect.createWaveform(new long[]{0, 500, 500}, 0), attributes);
        if (wakeLock != null) { if (wakeLock.isHeld()) wakeLock.release(); wakeLock.acquire(AlarmStore.RING_TIMEOUT_MILLIS + 60_000L); }
        long remaining = alarm.isTimer()
                ? store.pendingRings().getOrDefault(activeId, 0L) - System.currentTimeMillis()
                : deadline - SystemClock.elapsedRealtime();
        handler.postDelayed(timeout, Math.max(0, remaining));
    }
    private boolean playRingtone(Uri uri, AudioAttributes attributes) {
        try {
            ringtone = RingtoneManager.getRingtone(this, uri);
            if (ringtone == null) return false;
            ringtone.setAudioAttributes(attributes); ringtone.setLooping(true); ringtone.play();
            return ringtone.isPlaying();
        } catch (RuntimeException unavailable) {
            if (ringtone != null) { try { ringtone.stop(); } catch (RuntimeException ignored) { } }
            ringtone = null; return false;
        }
    }
    /** MediaPlayer is the only player here whose own gain can change without touching system volume. */
    private boolean playRamped(Uri uri, AudioAttributes attributes, int min, int max) {
        MediaPlayer candidate = new MediaPlayer();
        try {
            candidate.setAudioAttributes(attributes);
            candidate.setDataSource(this, uri);
            candidate.setLooping(true);
            candidate.prepare();
            rampFrom = Math.max(0, Math.min(100, min)) / 100f;
            rampTo = Math.max(0, Math.min(100, max)) / 100f;
            candidate.setVolume(rampFrom, rampFrom);
            candidate.start();
            player = candidate;
            rampStart = SystemClock.elapsedRealtime();
            if (rampFrom != rampTo) handler.postDelayed(rampStep, RAMP_STEP_MILLIS);
            return true;
        } catch (Exception unavailable) {
            candidate.release();
            return false;
        }
    }
    private void stopAudio() {
        handler.removeCallbacks(timeout);
        handler.removeCallbacks(rampStep);
        if (player != null) {
            try { player.stop(); } catch (RuntimeException ignored) { }
            player.release();
            player = null;
        }
        if (ringtone != null) { ringtone.stop(); ringtone = null; }
        if (vibrator != null) vibrator.cancel();
        if (focus != null) { getSystemService(AudioManager.class).abandonAudioFocusRequest(focus); focus = null; }
    }
    @Override public void onDestroy() {
        unregisterReceiver(screenOff); stopAudio(); new AlarmStore(this).setRingingId(0);
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy();
    }
    @Override public IBinder onBind(Intent intent) { return null; }
}
