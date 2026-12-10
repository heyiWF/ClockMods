package com.clockmods.widget.update;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ComponentName;
import android.content.Context;

import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style;
import com.clockmods.widget.render.WeatherCardRemoteViews;
import com.clockmods.widget.render.WidgetTimeZone;

import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class WidgetUpdateCoordinator {
    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private WidgetUpdateCoordinator() { }

    private static int[] widgetIds(Context context, Style style) {
        return AppWidgetManager.getInstance(context).getAppWidgetIds(new ComponentName(context, style.provider));
    }

    public static void execute(Runnable work) {
        EXECUTOR.execute(work);
    }

    public static int weatherCount(Context context) {
        int count = 0;
        for (Style style : Style.values()) count += widgetIds(context, style).length;
        return count;
    }

    public static boolean hasForecastWidgets(Context context) {
        for (Style style : Style.values()) {
            if (style.showsForecast && widgetIds(context, style).length > 0) return true;
        }
        return false;
    }

    public static void updateOne(Context context, int id) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        AppWidgetProviderInfo info = manager.getAppWidgetInfo(id);
        if (info == null || !context.getPackageName().equals(info.provider.getPackageName())) return;
        Style style = Style.forProvider(info.provider.getClassName());
        if (style != null) {
            manager.updateAppWidget(id, WeatherCardRemoteViews.create(context, id, style, WidgetTimeZone.from(context)));
        }
    }

    static void updateWeatherWidgets(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        TimeZone zone = WidgetTimeZone.from(context);
        for (Style style : Style.values()) {
            for (int id : widgetIds(context, style)) {
                manager.updateAppWidget(id, WeatherCardRemoteViews.create(context, id, style, zone));
            }
        }
    }

    public static void updateAll(Context context) {
        updateWeatherWidgets(context);
        reconcile(context);
    }

    public static void reconcile(Context context) {
        int count = weatherCount(context);
        WidgetRefreshWorker.schedule(context, count);
        WidgetMidnightScheduler.schedule(context, count > 0);
        OutlookSkyScheduler.schedule(context);
    }
}
