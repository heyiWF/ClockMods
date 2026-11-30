package com.clockmods.widget;

import android.app.Instrumentation;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.SystemClock;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.RemoteViews;
import android.widget.TextClock;
import android.widget.TextView;

import com.clockmods.R;
import com.clockmods.background.ClockPreferences;
import com.clockmods.weather.WeatherModels.DailyForecast;
import com.clockmods.weather.WeatherModels.DailyForecastData;
import com.clockmods.weather.WeatherModels.WeatherDisplayData;
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style;
import com.clockmods.widget.render.WeatherCardRemoteViews;
import com.clockmods.widget.update.WidgetUpdateCoordinator;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicReference;

final class WeatherCardAcceptance {
    private static final Instant NOW = Instant.parse("2026-11-26T09:23:00Z");
    private static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Shanghai");

    private WeatherCardAcceptance() { }

    static void verify(Instrumentation test, Context context, AppWidgetProviderInfo info, AppWidgetHost host,
            int id, Style style) {
        WidgetUpdateCoordinator.updateOne(context, id);
        AppWidgetHostView hostView = verifyHostUpdate(test, context, info, host, id, style);
        if (style == Style.CITY) verifyLanguageChange(test, context, hostView);
        int rows = style == Style.CITY || style == Style.FORECAST ? 1 : 2;
        require(info.targetCellWidth == 4 && info.targetCellHeight == rows, style + " picker size");
        require(info.previewLayout == style.layout && info.initialLayout == style.layout, style + " picker layout");
        float density = context.getResources().getDisplayMetrics().density;
        int width = Math.round(308 * density);
        int height = Math.round((rows == 1 ? 74 : 138) * density);
        WeatherDisplayData current = new WeatherDisplayData("101280601", "深圳市", "宝安区",
                "多云", "101", "19", NOW.toEpochMilli());
        List<DailyForecast> days = new ArrayList<>();
        LocalDate first = LocalDate.of(2026, 11, 26);
        for (int offset = 0; offset < 5; offset++) {
            days.add(new DailyForecast(first.plusDays(offset).toString(), "17", "21",
                    offset % 2 == 0 ? "101" : "100", "多云", "", "", ""));
        }
        DailyForecastData forecast = new DailyForecastData("101280601", "深圳市", "宝安区",
                NOW.toEpochMilli(), days);
        AtomicReference<Throwable> error = new AtomicReference<>();
        test.runOnMainSync(() -> {
            try {
                RemoteViews views = WeatherCardRemoteViews.createAt(context, id, style, ZONE,
                        NOW.toEpochMilli(), Locale.SIMPLIFIED_CHINESE, "celsius", current, forecast);
                FrameLayout parent = new FrameLayout(context);
                View card = views.apply(context, parent);
                parent.addView(card);
                measure(parent, info.minResizeWidth, info.minResizeHeight);
                verifyContent(card, style, true);
                measure(parent, width, height);
                save(context, style, parent, width, height);

                // A host can reapply views when the weather cache becomes unavailable.
                RemoteViews empty = WeatherCardRemoteViews.createAt(context, id, style, ZONE,
                        NOW.toEpochMilli(), Locale.SIMPLIFIED_CHINESE, "celsius", null, null);
                empty.reapply(context, card);
                measure(parent, info.minResizeWidth, info.minResizeHeight);
                verifyContent(card, style, false);
                if (style == Style.FLIP || style == Style.OUTLOOK) {
                    verifyCalendarLocales(context, id, style, card, parent, info, width, height);
                } else if (style == Style.CITY) {
                    verifyWeatherLanguage(context, id, card, current);
                }
            } catch (Throwable throwable) {
                error.set(throwable);
            }
        });
        if (error.get() != null) throw new AssertionError(style + " RemoteViews", error.get());
    }

    private static AppWidgetHostView verifyHostUpdate(Instrumentation test, Context context, AppWidgetProviderInfo info,
            AppWidgetHost host, int id, Style style) {
        int target = style == Style.FLIP ? R.id.widget_card_hour
                : style == Style.FORECAST ? R.id.widget_card_day_date_1 : R.id.widget_time;
        AtomicReference<AppWidgetHostView> hostView = new AtomicReference<>();
        test.runOnMainSync(() -> hostView.set(host.createView(context, id, info)));
        long deadline = SystemClock.uptimeMillis() + 5_000;
        AtomicReference<Boolean> ready = new AtomicReference<>(false);
        do {
            test.runOnMainSync(() -> {
                View hit = hostView.get().findViewById(target);
                ready.set(hit != null && hit.isClickable());
            });
            if (ready.get()) return hostView.get();
            SystemClock.sleep(50);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError(style + " host never received the rendered widget");
    }

    private static void verifyLanguageChange(Instrumentation test, Context context, View host) {
        ClockPreferences preferences = new ClockPreferences(context);
        String previous = preferences.getClockLanguage();
        String target = ClockPreferences.LANGUAGE_ENGLISH.equals(previous)
                ? ClockPreferences.LANGUAGE_KOREAN : ClockPreferences.LANGUAGE_ENGLISH;
        preferences.setClockLanguage(target);
        try {
            AtomicReference<String> date = new AtomicReference<>("");
            long deadline = SystemClock.uptimeMillis() + 5_000;
            do {
                test.runOnMainSync(() -> {
                    TextView label = host.findViewById(R.id.widget_date);
                    if (label != null) date.set(label.getText().toString());
                });
                if (ClockPreferences.LANGUAGE_KOREAN.equals(target) ? date.get().contains("요일")
                        : date.get().matches("(?s)[A-Z][a-z]+\\n[0-9]{2}/[0-9]{2}")) return;
                SystemClock.sleep(50);
            } while (SystemClock.uptimeMillis() < deadline);
            throw new AssertionError("Changing the app language did not refresh the placed widget: " + date.get());
        } finally {
            preferences.setClockLanguage(previous);
        }
    }

    private static void verifyWeatherLanguage(Context context, int id, View card, WeatherDisplayData chinese) {
        WeatherCardRemoteViews.createAt(context, id, Style.CITY, ZONE, NOW.toEpochMilli(),
                Locale.ENGLISH, "celsius", chinese, null).reapply(context, card);
        TextView weather = card.findViewById(R.id.widget_weather_summary);
        require(weather.getText().toString().equals("19℃"), "foreign weather description was omitted");
        require(card.findViewById(R.id.widget_card_location_region).getVisibility() == View.GONE,
                "foreign place name was omitted");
        TextClock clock = card.findViewById(R.id.widget_time);
        if (!"en".equals(Resources.getSystem().getConfiguration().getLocales().get(0).getLanguage())) {
            require(clock.getFormat12Hour().equals(clock.getFormat24Hour()), "no launcher-language AM/PM marker");
        }
    }

    private static void verifyCalendarLocales(Context context, int id, Style style, View card, FrameLayout parent,
            AppWidgetProviderInfo info, int width, int height) throws Exception {
        long lunarNewYear = Instant.parse("2026-02-17T04:00:00Z").toEpochMilli();
        long startOfSpring = Instant.parse("2026-02-04T04:00:00Z").toEpochMilli();
        Locale[] locales = {Locale.SIMPLIFIED_CHINESE, Locale.TRADITIONAL_CHINESE,
                Locale.ENGLISH, Locale.JAPANESE, Locale.KOREAN};
        String[] festivalNames = {"春节", "春節", "Lunar New Year", "春節", "춘절"};
        String[] termNames = {"立春", "立春", "Start of Spring", "立春", "입춘"};
        String[] lunarDates = {"正月初一", "正月初一", "Lunar 1/1", "旧暦1月1日", "음력 1월 1일"};
        String[] unavailable = {"暂无天气", "暫無天氣", "Weather unavailable", "天気情報なし", "날씨 정보 없음"};
        int lunarId = style == Style.FLIP ? R.id.widget_lunar : R.id.widget_date;
        for (int i = 0; i < locales.length; i++) {
            Locale locale = locales[i];
            WeatherCardRemoteViews.createAt(context, id, style, ZONE, lunarNewYear, locale, "celsius", null, null)
                    .reapply(context, card);
            measure(parent, info.minResizeWidth, info.minResizeHeight);
            verifyContent(card, style, false);
            verifyTap(card, R.id.widget_holiday);
            TextView holiday = card.findViewById(R.id.widget_holiday);
            require(festivalNames[i].equals(holiday.getText().toString()), style + " New Year in " + locale);
            require(holiday.getLayout().getEllipsisCount(0) == 0, style + " festival fits at minimum size");
            TextView lunar = card.findViewById(lunarId);
            require(lunar.getText().toString().contains(lunarDates[i]), style + " lunar date in " + locale);
            TextView weather = card.findViewById(R.id.widget_weather_summary);
            require(unavailable[i].equals(weather.getText().toString()), style + " weather status in " + locale);

            if (i == 0 || i == 2) {
                measure(parent, width, height);
                savePreview(context, "festival-" + style.name() + "-" + locale.getLanguage(), parent, width, height);
            }

            WeatherCardRemoteViews.createAt(context, id, style, ZONE, startOfSpring, locale, "celsius", null, null)
                    .reapply(context, card);
            require(holiday.getText().toString().contains(termNames[i]), style + " solar term in " + locale);
        }
        WeatherCardRemoteViews.createAt(context, id, style, ZONE, NOW.toEpochMilli(), Locale.ENGLISH,
                "celsius", null, null).reapply(context, card);
        require(card.findViewById(R.id.widget_holiday).getVisibility() == View.GONE,
                "ordinary days leave the observance row hidden");
    }

    private static void verifyContent(View card, Style style, boolean hasWeather) {
        require(card.isClickable(), "background tap");
        if (style != Style.FORECAST) {
            verifyTap(card, R.id.widget_date);
            if (style == Style.FLIP) {
                verifyClock(card, R.id.widget_card_hour);
                verifyClock(card, R.id.widget_card_minute);
                verifyTap(card, R.id.widget_lunar);
            } else {
                verifyClock(card, R.id.widget_time);
            }
            View weatherIcon = card.findViewById(R.id.widget_weather_icon);
            require(!weatherIcon.isClickable(), "weather opens the background action");
        }
        if (style.showsForecast) {
            verifyTap(card, R.id.widget_card_day_date_1);
            verifyTap(card, R.id.widget_card_day_date_3);
            int rangeId = style == Style.OUTLOOK ? R.id.widget_card_day_range_3 : R.id.widget_card_day_range_4;
            TextView range = card.findViewById(rangeId);
            require(!range.isClickable(), "temperature range opens the background action");
            require(range.getText().toString().equals(hasWeather ? "17°/21℃" : "—"), "last forecast slot");
            require(range.getLayout().getEllipsisCount(0) == 0, "forecast range fits minimum width");
        }
    }

    private static void verifyClock(View card, int id) {
        TextClock clock = card.findViewById(id);
        verifyTap(card, id);
        require(ZONE.getID().equals(clock.getTimeZone()), "live clock updates in the widget time zone");
        require(clock.getLayout().getEllipsisCount(0) == 0, "clock fits minimum width");
    }

    private static void verifyTap(View card, int id) {
        View target = card.findViewById(id);
        require(target != null && target.isClickable(), "view has a click action " + id);
        require(target.getWidth() > 0 && target.getHeight() > 0, "click action has visible bounds " + id);
    }

    private static void measure(View view, int width, int height) {
        view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, width, height);
    }

    private static void save(Context context, Style style, View view, int width, int height) throws Exception {
        savePreview(context, "card-" + style.name(), view, width, height);
    }

    private static void savePreview(Context context, String name, View view, int width, int height) throws Exception {
        Bitmap preview = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        view.draw(new Canvas(preview));
        File directory = new File(context.getCacheDir(), "widget-acceptance");
        directory.mkdirs();
        try (FileOutputStream stream = new FileOutputStream(new File(directory, name + ".png"))) {
            preview.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
