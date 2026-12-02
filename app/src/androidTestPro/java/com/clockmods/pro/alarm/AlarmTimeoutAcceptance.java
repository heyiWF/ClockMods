package com.clockmods.pro.alarm;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;

import com.clockmods.pro.ProMainActivity;

/** Delivers the real timeout operation early to exercise the service and its open task together. */
public final class AlarmTimeoutAcceptance extends Instrumentation {
    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override public void onStart() {
        Context context = getTargetContext();
        Intent service = new Intent(context, AlarmRingingService.class);
        Activity main = startActivitySync(new Intent(context, ProMainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        Bundle result = new Bundle();
        int code = Activity.RESULT_CANCELED;
        try {
            runOnMainSync(() -> main.startForegroundService(service));
            Intent timeout = new Intent(AlarmRingingService.ACTION_TIMEOUT).setPackage(context.getPackageName());
            PendingIntent operation;
            long end = SystemClock.elapsedRealtime() + 5000;
            do {
                operation = PendingIntent.getBroadcast(context, 0, timeout,
                        PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
                if (operation == null) SystemClock.sleep(30);
            } while (operation == null && SystemClock.elapsedRealtime() < end);
            if (operation == null) throw new AssertionError("The service did not schedule its timeout");

            ActivityMonitor monitor = addMonitor(AlarmRingingActivity.class.getName(), null, false);
            runOnMainSync(() -> main.startActivity(new Intent(main, AlarmRingingActivity.class)));
            Activity alert = waitForMonitorWithTimeout(monitor, 5000);
            removeMonitor(monitor);
            if (alert == null || alert.getTaskId() != main.getTaskId()) {
                throw new AssertionError("Expected a ringing screen in the open clock task");
            }
            operation.send();
            end = SystemClock.elapsedRealtime() + 5000;
            do {
                waitForIdleSync();
                if (alert.isDestroyed()) break;
                SystemClock.sleep(30);
            } while (SystemClock.elapsedRealtime() < end);
            if (!alert.isDestroyed() || main.isFinishing() || main.isDestroyed()) {
                throw new AssertionError("Timeout must close only the ringing screen");
            }
            result.putString("stream", "PASS timeout delivery, ringing dismissal and clock task retention\n");
            code = Activity.RESULT_OK;
        } catch (Throwable failure) {
            result.putString("stream", android.util.Log.getStackTraceString(failure));
        } finally {
            context.stopService(service);
            runOnMainSync(main::finish);
        }
        finish(code, result);
    }
}
