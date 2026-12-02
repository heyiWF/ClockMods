package com.clockmods.widget.update;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import com.clockmods.widget.provider.WeatherCardWidgetProvider;
import com.clockmods.widget.render.OutlookSkyPalette;

import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.concurrent.TimeUnit;

public final class OutlookSkyScheduler {
    static final String ACTION = "com.clockmods.widget.OUTLOOK_SKY_CHANGED";

    private OutlookSkyScheduler() { }

    static void schedule(Context context) {
        schedule(context, widgetIds(context));
    }

    static void refresh(Context context) {
        int[] ids = widgetIds(context);
        for (int id : ids) WidgetUpdateCoordinator.updateOne(context, id);
        schedule(context, ids);
    }

    private static void schedule(Context context, int[] ids) {
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        PendingIntent alarm = PendingIntent.getBroadcast(context, 0,
                new Intent(context, WidgetDataChangedReceiver.class).setAction(ACTION),
                PendingIntent.FLAG_IMMUTABLE);
        if (ids.length == 0) {
            manager.cancel(alarm);
            return;
        }
        Instant now = Instant.now();
        long next = Long.MAX_VALUE;
        for (int id : ids) {
            ZonedDateTime local = now.atZone(WidgetUpdateCoordinator.weatherCardZone(context, id).toZoneId());
            next = Math.min(next, OutlookSkyPalette.nextChangeAfter(local).toInstant().toEpochMilli());
        }
        // A visual update can be batched and does not have to wake a sleeping device.
        manager.setWindow(AlarmManager.RTC, next, TimeUnit.MINUTES.toMillis(10), alarm);
    }

    private static int[] widgetIds(Context context) {
        return AppWidgetManager.getInstance(context).getAppWidgetIds(
                new ComponentName(context, WeatherCardWidgetProvider.Outlook.class));
    }
}
