package com.clockmods.widget.render;

import android.app.PendingIntent;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.CalendarContract;

import com.clockmods.pro.timer.TimingLiveUpdates;
import com.clockmods.ultimate.UltimateMainActivity;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

final class WeatherCardIntents {
    private WeatherCardIntents() { }

    static PendingIntent clock(Context context, int widgetId) {
        PackageManager packages = context.getPackageManager();
        Intent alarms = new Intent(AlarmClock.ACTION_SHOW_ALARMS);
        ResolveInfo handler = packages.resolveActivity(alarms, PackageManager.MATCH_DEFAULT_ONLY);
        if (handler == null) {
            return app(context, widgetId, false);
        }

        Intent launch = packages.getLaunchIntentForPackage(handler.activityInfo.packageName);
        return activity(context, widgetId, 0, launch == null ? alarms : launch);
    }

    static PendingIntent calendar(Context context, int widgetId, int dayOffset, LocalDate date) {
        PackageManager packages = context.getPackageManager();
        long millis = date.atTime(LocalTime.NOON).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        Uri time = ContentUris.withAppendedId(CalendarContract.CONTENT_URI.buildUpon()
                .appendPath("time").build(), millis);
        Intent view = new Intent(Intent.ACTION_VIEW, time);
        if (packages.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY) != null) {
            return activity(context, widgetId, dayOffset + 1, view);
        }

        Intent calendar = Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR);
        if (!packages.queryIntentActivities(calendar, 0).isEmpty()) {
            return activity(context, widgetId, dayOffset + 1, calendar);
        }

        return app(context, widgetId, true);
    }

    static PendingIntent app(Context context, int widgetId, boolean calendar) {
        Intent intent = new Intent(context, UltimateMainActivity.class)
                .putExtra(TimingLiveUpdates.EXTRA_DESTINATION, calendar ? "calendar" : "clock");
        return activity(context, widgetId, calendar ? 6 : 7, intent);
    }

    private static PendingIntent activity(Context context, int widgetId, int slot, Intent intent) {
        return PendingIntent.getActivity(context, widgetId * 8 + slot,
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }
}
