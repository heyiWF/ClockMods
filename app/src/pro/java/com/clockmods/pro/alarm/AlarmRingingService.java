package com.clockmods.pro.alarm;

import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import androidx.annotation.Nullable;

public final class AlarmRingingService extends Service {
    /** Matches the Pro alarm limit: ringing stops after ten minutes without a dismissal. */
    private static final long AUTO_STOP_MILLIS = 10 * 60_000L;
    public static final String ACTION_AUTO_STOPPED = "com.clockmods.pro.alarm.ACTION_AUTO_STOPPED";

    private Ringtone ringtone;
    private Vibrator vibrator;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoStop = () -> {
        sendBroadcast(new Intent(ACTION_AUTO_STOPPED).setPackage(getPackageName()));
        stopSelf();
    };

    @Override public void onCreate() {
        super.onCreate();
        startForeground(100, AlarmNotifications.build(this));
        ringtone = RingtoneManager.getRingtone(this,
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM));
        if (ringtone != null) {
            ringtone.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM).build());
            ringtone.setLooping(true);
            ringtone.play();
        }
        VibratorManager vibratorManager = getSystemService(VibratorManager.class);
        vibrator = vibratorManager == null ? null : vibratorManager.getDefaultVibrator();
        if (vibrator != null && vibrator.hasVibrator()) {
            vibrator.vibrate(VibrationEffect.createWaveform(
                    new long[] {0L, 500L, 500L}, 0));
        }
        handler.postDelayed(autoStop, AUTO_STOP_MILLIS);
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(autoStop);
        if (ringtone != null) ringtone.stop();
        if (vibrator != null) vibrator.cancel();
        AlarmNotifications.cancel(this);
        super.onDestroy();
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
}