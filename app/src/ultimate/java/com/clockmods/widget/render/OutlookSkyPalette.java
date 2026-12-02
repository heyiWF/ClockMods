package com.clockmods.widget.render;

import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.widget.RemoteViews;

import androidx.core.graphics.ColorUtils;

import com.clockmods.R;

import java.time.LocalTime;
import java.time.ZonedDateTime;

/** The four vertical stops and local start times in Ercan's Sky Gradient Palettes. */
public enum OutlookSkyPalette {
    ASTRONOMICAL_DAWN(4, 58, 0xff0b1026, 0xff1b2350, 0xff3a3f7a, 0xff6e5a93),
    BLUE_HOUR(6, 12, 0xff1e2a5a, 0xff3e5a9a, 0xff8fa6cf, 0xffd7c3d3),
    FIRST_LIGHT(6, 47, 0xff4b5e9c, 0xffa58cb8, 0xfff2a7a0, 0xffffd3a5),
    MORNING_HAZE(8, 30, 0xff8fb8e0, 0xffbfd6ec, 0xffe8eef3, 0xfff7efe2),
    HIGH_NOON(12, 4, 0xff2d7fd3, 0xff5fa4e8, 0xffa9cff3, 0xffe9f4fd),
    AFTERNOON_GOLD(15, 40, 0xff6fa3d8, 0xffb9c9d9, 0xffebd7b1, 0xfff6c58a),
    GOLDEN_HOUR(17, 55, 0xfff2c14e, 0xfff29a4a, 0xffe8644c, 0xffa63d55),
    SUNSET_FIRE(18, 22, 0xff2b1b4a, 0xff8a2f5e, 0xffe8554a, 0xffffb45e),
    DUSK_VIOLET(18, 48, 0xff141b3d, 0xff3d2c6b, 0xff8c4f8e, 0xffe58a86),
    MIDNIGHT(23, 30, 0xff04060f, 0xff0a1024, 0xff14213f, 0xff22355e);

    private static final float[] STOPS = {0f, .33f, .67f, 1f};
    private static final int[] FORECAST_DATES = {
            R.id.widget_card_day_date_1, R.id.widget_card_day_date_2, R.id.widget_card_day_date_3
    };
    private static final int[] FORECAST_RANGES = {
            R.id.widget_card_day_range_1, R.id.widget_card_day_range_2, R.id.widget_card_day_range_3
    };
    private static final int[] FORECAST_ICONS = {
            R.id.widget_card_day_icon_1, R.id.widget_card_day_icon_2, R.id.widget_card_day_icon_3
    };

    private final LocalTime start;
    private final int[] colors;
    private Bitmap gradient;

    OutlookSkyPalette(int hour, int minute, int... colors) {
        start = LocalTime.of(hour, minute);
        this.colors = colors;
    }

    public static OutlookSkyPalette at(LocalTime time) {
        OutlookSkyPalette current = MIDNIGHT;
        for (OutlookSkyPalette palette : values()) {
            if (time.isBefore(palette.start)) break;
            current = palette;
        }
        return current;
    }

    public static ZonedDateTime nextChangeAfter(ZonedDateTime now) {
        for (OutlookSkyPalette palette : values()) {
            if (now.toLocalTime().isBefore(palette.start)) {
                return now.toLocalDate().atTime(palette.start).atZone(now.getZone());
            }
        }
        return now.toLocalDate().plusDays(1).atTime(ASTRONOMICAL_DAWN.start).atZone(now.getZone());
    }

    private synchronized Bitmap gradient() {
        if (gradient != null) return gradient;
        // A one-pixel column keeps the four-stop gradient independent of launcher dimensions.
        int[] pixels = new int[301];
        for (int y = 0; y < pixels.length; y++) {
            pixels[y] = colorAt((float) y / (pixels.length - 1));
        }
        gradient = Bitmap.createBitmap(pixels, 1, pixels.length, Bitmap.Config.ARGB_8888);
        return gradient;
    }

    void apply(RemoteViews views) {
        views.setImageViewBitmap(R.id.widget_card_outlook_sky, gradient());
        int clockInk = foregroundAt(.23f);
        int headerInk = foregroundAt(.49f);
        int locationInk = foregroundAt(.61f);
        int forecastInk = foregroundAt(.86f);
        int forecastIconInk = iconInkAt(.86f);
        views.setTextColor(R.id.widget_time, clockInk);
        views.setTextColor(R.id.widget_date, headerInk);
        views.setTextColor(R.id.widget_card_location, locationInk);
        views.setTextColor(R.id.widget_weather_summary, headerInk);
        views.setTextColor(R.id.widget_temperature, clockInk);
        views.setTextColor(R.id.widget_card_outlook_today_range, headerInk);
        views.setTextColor(R.id.widget_holiday, locationInk);
        tintIcon(views, R.id.widget_card_outlook_pin, iconInkAt(.61f));
        views.setInt(R.id.widget_card_outlook_divider, "setBackgroundColor",
                ColorUtils.setAlphaComponent(foregroundAt(.69f), 77));
        tintIcon(views, R.id.widget_weather_icon, iconInkAt(.23f));
        for (int i = 0; i < FORECAST_DATES.length; i++) {
            views.setTextColor(FORECAST_DATES[i], forecastInk);
            views.setTextColor(FORECAST_RANGES[i], forecastInk);
            tintIcon(views, FORECAST_ICONS[i], forecastIconInk);
        }
    }

    private static void tintIcon(RemoteViews views, int viewId, int ink) {
        views.setColorStateList(viewId, "setImageTintList", ColorStateList.valueOf(ink));
    }

    private int iconInkAt(float height) {
        int background = colorAt(height);
        boolean warmSky = Color.red(background) > Color.blue(background);
        int deepInk = warmSky ? 0xff154448 : 0xff223a60;
        int lightInk = warmSky ? 0xffb6edf1 : 0xffffdfa3;
        return ColorUtils.calculateContrast(deepInk, background) >= ColorUtils.calculateContrast(lightInk, background)
                ? deepInk : lightInk;
    }

    private int foregroundAt(float height) {
        int background = colorAt(height);
        int dark = 0xff121722;
        return ColorUtils.calculateContrast(dark, background) >= ColorUtils.calculateContrast(Color.WHITE, background)
                ? dark : Color.WHITE;
    }

    private int colorAt(float height) {
        int stop = 0;
        while (stop < STOPS.length - 2 && height > STOPS[stop + 1]) stop++;
        float fraction = (height - STOPS[stop]) / (STOPS[stop + 1] - STOPS[stop]);
        return ColorUtils.blendARGB(colors[stop], colors[stop + 1], fraction);
    }
}
