package com.clockmods.widget;

import android.app.Instrumentation;
import android.appwidget.AppWidgetHost;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.RemoteViews;
import android.widget.TextClock;
import android.widget.TextView;

import com.clockmods.R;
import com.clockmods.background.ClockPreferences;
import com.clockmods.weather.WeatherModels.DailyForecast;
import com.clockmods.weather.WeatherModels.DailyForecastData;
import com.clockmods.weather.WeatherModels.WeatherDisplayData;
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style;
import com.clockmods.widget.render.OutlookSkyPalette;
import com.clockmods.widget.render.WeatherCardRemoteViews;
import com.clockmods.widget.update.WidgetUpdateCoordinator;

import java.io.File;
import java.io.FileOutputStream;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.atomic.AtomicReference;

final class WeatherCardAcceptance {
    private static final Instant NOW = Instant.parse("2026-11-26T09:23:00Z");
    private static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Shanghai");
    private static final int[] FORECAST_HEADINGS = {
            R.id.widget_card_day_date_0, R.id.widget_card_day_date_1, R.id.widget_card_day_date_2,
            R.id.widget_card_day_date_3, R.id.widget_card_day_date_4
    };
    private static final int[] FORECAST_ICONS = {
            R.id.widget_card_day_icon_0, R.id.widget_card_day_icon_1, R.id.widget_card_day_icon_2,
            R.id.widget_card_day_icon_3, R.id.widget_card_day_icon_4
    };
    private static final int[] FORECAST_CONDITIONS = {
            R.id.widget_card_day_condition_0, R.id.widget_card_day_condition_1, R.id.widget_card_day_condition_2,
            R.id.widget_card_day_condition_3, R.id.widget_card_day_condition_4
    };

    private WeatherCardAcceptance() { }

    static void verify(Instrumentation test, Context context, AppWidgetProviderInfo info, AppWidgetHost host,
            int id, Style style) {
        WidgetUpdateCoordinator.updateOne(context, id);
        AppWidgetHostView hostView = verifyHostUpdate(test, context, info, host, id, style);
        if (style == Style.CITY) {
            verifyLanguageChange(test, context, hostView);
            verifyTimeZoneChange(test, context, hostView);
        }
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
                    offset % 2 == 0 ? "101" : "100", offset % 2 == 0 ? "多云" : "晴", "", "", ""));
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
                TextView location = verifyLocation(card, style, "深圳宝安");
                if (style == Style.FORECAST) {
                    TextView date = card.findViewById(FORECAST_HEADINGS[1]);
                    require(location.getTextSize() == date.getTextSize() && location.getBaseline() == date.getBaseline(),
                            "short places align with forecast dates at the default width");
                }
                save(context, style, parent, width, height);
                if (style == Style.OUTLOOK) {
                    int compactWidth = Math.round(342 * density);
                    int compactHeight = Math.round(112 * density);
                    measure(parent, compactWidth, compactHeight);
                    savePreview(context, "outlook-compact", parent, compactWidth, compactHeight);
                    verifyCompactOutlook(card);
                }
                verifyLongLocation(context, id, style, card, parent, info);
                if (style == Style.OUTLOOK) verifySkyPalettes(context, id, card, parent, width, height);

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

    private static void verifyTimeZoneChange(Instrumentation test, Context context, View host) {
        ClockPreferences preferences = new ClockPreferences(context);
        String previous = preferences.getTimeZoneId();
        try {
            for (String zone : new String[]{"Pacific/Honolulu", "Asia/Tokyo", ""}) {
                preferences.setTimeZoneId(zone);
                String expected = zone.isEmpty() ? TimeZone.getDefault().getID() : zone;
                AtomicReference<String> actual = new AtomicReference<>();
                long deadline = SystemClock.uptimeMillis() + 5_000;
                do {
                    test.runOnMainSync(() -> {
                        TextClock clock = host.findViewById(R.id.widget_time);
                        if (clock != null) actual.set(clock.getTimeZone());
                    });
                    if (expected.equals(actual.get())) break;
                    SystemClock.sleep(50);
                } while (SystemClock.uptimeMillis() < deadline);
                require(expected.equals(actual.get()), "hosted city clock follows zone " + expected);
            }
        } finally {
            preferences.setTimeZoneId(previous);
        }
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
        TextView temperature = card.findViewById(R.id.widget_temperature);
        require(temperature.getText().toString().equals("19℃"), "temperature remains visible");
        TextView weather = card.findViewById(R.id.widget_weather_summary);
        require(weather.getText().length() == 0, "foreign weather description was omitted");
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
            TextView condition = card.findViewById(R.id.widget_weather_summary);
            Rect iconBounds = new Rect(0, 0, weatherIcon.getWidth(), weatherIcon.getHeight());
            Rect conditionBounds = new Rect(0, 0, condition.getWidth(), condition.getHeight());
            ViewGroup layout = (ViewGroup) card;
            layout.offsetDescendantRectToMyCoords(weatherIcon, iconBounds);
            layout.offsetDescendantRectToMyCoords(condition, conditionBounds);
            require(conditionBounds.top >= iconBounds.bottom && condition.getHeight() > 0,
                    "current weather description sits below its icon");
            if (hasWeather) require(condition.getText().toString().equals("多云"), "current weather text");
            require(!weatherIcon.isClickable(), "weather opens the background action");
        }
        if (style == Style.FORECAST) verifyForecastHeadingsAndConditions(card, hasWeather);
        if (style == Style.OUTLOOK) verifyOutlookSpacing(card);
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

    private static void verifyForecastHeadingsAndConditions(View card, boolean hasWeather) {
        TextView firstDate = card.findViewById(FORECAST_HEADINGS[1]);
        for (int index = 0; index < FORECAST_HEADINGS.length; index++) {
            TextView heading = card.findViewById(FORECAST_HEADINGS[index]);
            View icon = card.findViewById(FORECAST_ICONS[index]);
            TextView condition = card.findViewById(FORECAST_CONDITIONS[index]);
            if (index > 0) {
                require(heading.getTextSize() == firstDate.getTextSize() && heading.getBaseline() == firstDate.getBaseline(),
                        "forecast dates share a font size and baseline");
            }
            require(icon.getTop() == heading.getBottom() && condition.getTop() == icon.getBottom()
                    && icon.getHeight() > 0 && condition.getHeight() > 0, "forecast icon and description placement");
            String expected = hasWeather ? (index % 2 == 0 ? "多云" : "晴") : "";
            require(expected.contentEquals(condition.getText()), "forecast weather text in column " + index);
        }
    }

    private static void verifyCompactOutlook(View card) {
        verifyReadableText(card, R.id.widget_time, 23);
        verifyReadableText(card, R.id.widget_date, 12);
        verifyReadableText(card, R.id.widget_card_location, 13);
        verifyReadableText(card, R.id.widget_weather_summary, 13);
        verifyReadableText(card, R.id.widget_temperature, 18);
        verifyReadableText(card, R.id.widget_card_outlook_today_range, 11);
        for (int day = 1; day <= 3; day++) {
            verifyReadableText(card, FORECAST_HEADINGS[day], 13);
        }
        verifyReadableText(card, R.id.widget_card_day_range_3, 12);

        ImageView icon = card.findViewById(R.id.widget_weather_icon);
        int ink = icon.getImageTintList().getDefaultColor();
        require(ink != Color.BLACK && ink != Color.WHITE, "outlook uses a tinted weather icon");
        TextView condition = card.findViewById(R.id.widget_weather_summary);
        require(condition.getShadowRadius() > 0, "outlook labels have a light shadow");
    }

    private static void verifyReadableText(View card, int id, float minimumSp) {
        TextView label = card.findViewById(id);
        float minimum = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, minimumSp,
                label.getResources().getDisplayMetrics());
        require(label.getTextSize() >= minimum - 1f && label.getLayout().getEllipsisCount(0) == 0
                && label.getLayout().getLineEnd(0) == label.getText().length()
                && label.getLayout().getHeight() <= label.getHeight(),
                "compact outlook text stays readable: " + label.getResources().getResourceEntryName(id)
                        + " at " + label.getTextSize() + " px in " + label.getWidth() + "×" + label.getHeight());
    }

    private static void verifyOutlookSpacing(View card) {
        View firstColumn = (View) card.findViewById(FORECAST_ICONS[1]).getParent();
        for (int index = 1; index <= 3; index++) {
            View icon = card.findViewById(FORECAST_ICONS[index]);
            View column = (View) icon.getParent();
            View labels = (View) card.findViewById(FORECAST_HEADINGS[index]).getParent();
            int groupCenter = icon.getLeft() + labels.getRight();
            require(Math.abs(groupCenter - column.getWidth()) <= 2, "outlook content is centered in each column");
            require(Math.abs(column.getWidth() - firstColumn.getWidth()) <= 1, "outlook columns are equal");
            require(card.findViewById(FORECAST_CONDITIONS[index]) == null, "outlook keeps forecast rows compact");
        }
    }

    private static TextView verifyLocation(View card, Style style, String expected) {
        TextView location = card.findViewById(style == Style.FORECAST
                ? R.id.widget_card_day_date_0 : R.id.widget_card_location);
        require(expected.contentEquals(location.getText()), style + " uses the app's place name");
        require(location.getLayout().getLineCount() == 1
                && location.getLayout().getLineEnd(0) == expected.length()
                && location.getLayout().getLineWidth(0) <= location.getWidth() + 1f
                && location.getLayout().getEllipsisCount(0) == 0, style + " place name fits on one line");
        return location;
    }

    private static void verifyLongLocation(Context context, int id, Style style, View card, FrameLayout parent,
            AppWidgetProviderInfo info) {
        WeatherDisplayData weather = new WeatherDisplayData("101150501", "海西蒙古族藏族自治州", "格尔木市",
                "晴", "100", "19", NOW.toEpochMilli());
        WeatherCardRemoteViews.createAt(context, id, style, ZONE, NOW.toEpochMilli(),
                Locale.SIMPLIFIED_CHINESE, "celsius", weather, null).reapply(context, card);
        measure(parent, info.minResizeWidth, info.minResizeHeight);
        verifyLocation(card, style, "海西蒙古族藏族自治州格尔木市");
    }

    private static void verifySkyPalettes(Context context, int id, View card, FrameLayout parent,
            int width, int height) throws Exception {
        String[] times = {"04:58", "06:12", "06:47", "08:30", "12:04", "15:40", "17:55", "18:22", "18:48", "23:30"};
        int[] topColors = {0xff0b1026, 0xff1e2a5a, 0xff4b5e9c, 0xff8fb8e0, 0xff2d7fd3, 0xff6fa3d8,
                0xfff2c14e, 0xff2b1b4a, 0xff141b3d, 0xff04060f};
        for (int i = 0; i < times.length; i++) {
            LocalDate date = LocalDate.of(2026, 11, 26);
            ZonedDateTime start = date.atTime(LocalTime.parse(times[i])).atZone(ZONE.toZoneId());
            RemoteViews views = WeatherCardRemoteViews.createAt(context, id, Style.OUTLOOK, ZONE,
                    start.toInstant().toEpochMilli(), Locale.SIMPLIFIED_CHINESE, "celsius", null, null);
            views.reapply(context, card);
            ImageView sky = card.findViewById(R.id.widget_card_outlook_sky);
            Bitmap gradient = ((BitmapDrawable) sky.getDrawable()).getBitmap();
            require(gradient.getPixel(0, 0) == topColors[i], "outlook uses the posted palette at " + times[i]);
            require(OutlookSkyPalette.nextChangeAfter(start.minusSeconds(1)).equals(start), "next sky starts at " + times[i]);

            if (i == 4 || i == times.length - 1) {
                TextView clock = card.findViewById(R.id.widget_time);
                require((clock.getCurrentTextColor() == Color.WHITE) == (i == times.length - 1),
                        "outlook clock ink adapts to bright and dark skies");
                measure(parent, width, height);
                savePreview(context, "outlook-sky-" + times[i].replace(":", ""), parent, width, height);
            }
        }
        ZonedDateTime tonight = LocalDate.of(2026, 11, 26).atTime(23, 30).atZone(ZONE.toZoneId());
        require(OutlookSkyPalette.at(LocalTime.MIDNIGHT) == OutlookSkyPalette.MIDNIGHT, "sky continues past midnight");
        require(OutlookSkyPalette.nextChangeAfter(tonight).equals(tonight.toLocalDate().plusDays(1)
                .atTime(4, 58).atZone(ZONE.toZoneId())), "next sky wraps to tomorrow");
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
