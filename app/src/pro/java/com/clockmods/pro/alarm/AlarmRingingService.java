package com.clockmods.pro.alarm;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioAttributes;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

public final class AlarmRingingService extends Service {
    /** Matches the Pro alarm limit: ringing stops after ten minutes without a dismissal. */
    private static final long AUTO_STOP_MILLIS = 10 * 60_000L;
    public static final String ACTION_AUTO_STOPPED = "com.clockmods.pro.alarm.ACTION_AUTO_STOPPED";
    static final String ACTION_TIMEOUT = "com.clockmods.pro.alarm.ACTION_TIMEOUT";
    private static final String EXTRA_DEADLINE = "deadline";

    private Ringtone ringtone;
    private Vibrator vibrator;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoStop = this::stopSelf;
    private PendingIntent timeoutAlarm;
    private long deadline;
    private final BroadcastReceiver timeoutReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (intent.getLongExtra(EXTRA_DEADLINE, 0) == deadline) stopSelf();
        }
    };

    @Override public void onCreate() {
        super.onCreate();
        startForeground(100, AlarmNotifications.build(this));
        deadline = SystemClock.elapsedRealtime() + AUTO_STOP_MILLIS;
        ContextCompat.registerReceiver(this, timeoutReceiver, new IntentFilter(ACTION_TIMEOUT),
                ContextCompat.RECEIVER_NOT_EXPORTED);
        timeoutAlarm = PendingIntent.getBroadcast(this, 0,
                new Intent(ACTION_TIMEOUT).setPackage(getPackageName()).putExtra(EXTRA_DEADLINE, deadline)
                        .addFlags(Intent.FLAG_RECEIVER_REGISTERED_ONLY),
                PendingIntent.FLAG_CANCEL_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        AlarmManager alarms = getSystemService(AlarmManager.class);
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, timeoutAlarm);
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, timeoutAlarm);
            // Keep the foreground deadline precise when the system batches the inexact alarm.
            handler.postDelayed(autoStop, AUTO_STOP_MILLIS);
        }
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
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        return START_NOT_STICKY;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(autoStop);
        getSystemService(AlarmManager.class).cancel(timeoutAlarm);
        timeoutAlarm.cancel();
        unregisterReceiver(timeoutReceiver);
        if (ringtone != null) ringtone.stop();
        if (vibrator != null) vibrator.cancel();
        AlarmNotifications.cancel(this);
        sendBroadcast(new Intent(ACTION_AUTO_STOPPED).setPackage(getPackageName()));
        super.onDestroy();
    }

    @Nullable @Override public IBinder onBind(Intent intent) { return null; }
}
