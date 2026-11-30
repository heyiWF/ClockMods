package com.clockmods.widget.provider;

import android.content.Context;

import com.clockmods.R;
import com.clockmods.widget.model.WidgetKind;
import com.clockmods.widget.update.WidgetRefreshWorker;

public abstract class WeatherCardWidgetProvider extends BaseClockModsWidgetProvider {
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

    @Override
    protected WidgetKind getWidgetKind() {
        return WidgetKind.WEATHER;
    }

    @Override
    public void onEnabled(Context context) {
        super.onEnabled(context);
        WidgetRefreshWorker.refresh(context, false);
    }

    public static final class City extends WeatherCardWidgetProvider { }
    public static final class Flip extends WeatherCardWidgetProvider { }
    public static final class Forecast extends WeatherCardWidgetProvider { }
    public static final class Outlook extends WeatherCardWidgetProvider { }
}
