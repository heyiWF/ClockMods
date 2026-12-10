package com.clockmods.widget.provider;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

import com.clockmods.R;
import com.clockmods.widget.update.WidgetUpdateCoordinator;
import com.clockmods.widget.update.WidgetRefreshWorker;

public abstract class WeatherCardWidgetProvider extends AppWidgetProvider {
    public enum Style {
        CITY(City.class, R.layout.widget_card_city, false),
        FLIP(Flip.class, R.layout.widget_card_flip, false),
        FORECAST(Forecast.class, R.layout.widget_card_forecast, true),
        OUTLOOK(Outlook.class, R.layout.widget_card_outlook, true);

        public final Class<? extends WeatherCardWidgetProvider> provider;
        public final int layout;
        public final boolean showsForecast;

        Style(Class<? extends WeatherCardWidgetProvider> provider, int layout, boolean showsForecast) {
            this.provider = provider;
            this.layout = layout;
            this.showsForecast = showsForecast;
        }

        public static Style forProvider(String className) {
            for (Style style : values()) {
                if (style.provider.getName().equals(className)) return style;
            }
            return null;
        }
    }

    private void runAsync(Runnable work) {
        PendingResult pending = goAsync();
        WidgetUpdateCoordinator.execute(() -> {
            try {
                work.run();
            } finally {
                if (pending != null) pending.finish();
            }
        });
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        runAsync(() -> {
            for (int id : ids) WidgetUpdateCoordinator.updateOne(context, id);
            WidgetUpdateCoordinator.reconcile(context);
        });
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        runAsync(() -> WidgetUpdateCoordinator.updateOne(context, id));
    }

    @Override
    public void onDisabled(Context context) {
        runAsync(() -> WidgetUpdateCoordinator.reconcile(context));
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        WidgetRefreshWorker.refresh(context);
    }

    public static final class City extends WeatherCardWidgetProvider { }
    public static final class Flip extends WeatherCardWidgetProvider { }
    public static final class Forecast extends WeatherCardWidgetProvider { }
    public static final class Outlook extends WeatherCardWidgetProvider { }
}
