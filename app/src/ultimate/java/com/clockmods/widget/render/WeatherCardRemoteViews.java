package com.clockmods.widget.render;

import android.app.PendingIntent;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.view.View;
import android.widget.RemoteViews;

import com.clockmods.LocaleManager;
import com.clockmods.R;
import com.clockmods.background.ClockPreferences;
import com.clockmods.weather.WeatherModels;
import com.clockmods.weather.WeatherModels.DailyForecast;
import com.clockmods.weather.WeatherModels.DailyForecastData;
import com.clockmods.weather.WeatherModels.WeatherDisplayData;
import com.clockmods.weather.WeatherRepository;
import com.clockmods.weather.WeatherTemperatureFormatter;
import com.clockmods.widget.provider.WeatherCardWidgetProvider.Style;
import com.clockmods.widget.update.WeatherCardForecast;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.TimeZone;

public final class WeatherCardRemoteViews {
    private static final int[] DATES = {
            R.id.widget_card_day_date_0, R.id.widget_card_day_date_1, R.id.widget_card_day_date_2,
            R.id.widget_card_day_date_3, R.id.widget_card_day_date_4
    };
    private static final int[] ICONS = {
            R.id.widget_card_day_icon_0, R.id.widget_card_day_icon_1, R.id.widget_card_day_icon_2,
            R.id.widget_card_day_icon_3, R.id.widget_card_day_icon_4
    };
    private static final int[] CONDITIONS = {
            R.id.widget_card_day_condition_0, R.id.widget_card_day_condition_1, R.id.widget_card_day_condition_2,
            R.id.widget_card_day_condition_3, R.id.widget_card_day_condition_4
    };
    private static final int[] RANGES = {
            R.id.widget_card_day_range_0, R.id.widget_card_day_range_1, R.id.widget_card_day_range_2,
            R.id.widget_card_day_range_3, R.id.widget_card_day_range_4
    };

    private WeatherCardRemoteViews() { }

    public static RemoteViews create(Context context, int widgetId, Style style, TimeZone zone) {
        ClockPreferences preferences = new ClockPreferences(context);
        long now = System.currentTimeMillis();
        WeatherDisplayData current = new WeatherRepository(context)
                .getCached(preferences.getWeatherLocationMode(), preferences.getWeatherLocationId());
        DailyForecastData forecast = style.showsForecast
                ? WeatherCardForecast.cached(context, preferences, current, now) : null;
        return createAt(context, widgetId, style, zone, now,
                LocaleManager.resolveLocale(preferences.getClockLanguage()), preferences.getWeatherTemperatureUnit(),
                current, forecast);
    }

    public static RemoteViews createAt(Context context, int widgetId, Style style, TimeZone zone, long now,
            Locale locale, String unit, WeatherDisplayData current, DailyForecastData forecast) {
        RemoteViews views = new RemoteViews(context.getPackageName(), style.layout);
        views.setOnClickPendingIntent(R.id.widget_root, WeatherCardIntents.app(context, widgetId, false));

        Configuration configuration = new Configuration(context.getResources().getConfiguration());
        configuration.setLocale(locale);
        Context localized = context.createConfigurationContext(configuration);
        ZonedDateTime local = Instant.ofEpochMilli(now).atZone(zone.toZoneId());
        LocalDate today = local.toLocalDate();
        DateTimeFormatter dateFormat = DateTimeFormatter.ofPattern("MM/dd", locale);
        String location = current == null
                ? forecast == null ? "" : locationText(locale, forecast.city, forecast.district)
                : locationText(locale, current.city, current.district);

        if (style == Style.FORECAST) {
            for (int offset = 0; offset < DATES.length; offset++) {
                LocalDate day = today.plusDays(offset);
                renderDay(context, widgetId, views, offset, day, dateFormat, locale, unit, forecast,
                        offset == 0 ? location : "", true);
            }
            return views;
        }

        PendingIntent clock = WeatherCardIntents.clock(context, widgetId);
        // TextClock is drawn in the launcher process, which supplies its own day-period names.
        Locale launcherLocale = Resources.getSystem().getConfiguration().getLocales().get(0);
        boolean sameClockLanguage = locale.getLanguage().equals(launcherLocale.getLanguage());
        if (style == Style.FLIP) {
            CharSequence hour = "HH";
            if (sameClockLanguage) {
                SpannableString twelveHour = new SpannableString("hh a");
                twelveHour.setSpan(new RelativeSizeSpan(0.45f), 3, 4, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                hour = twelveHour;
            }
            bindClock(views, R.id.widget_card_hour, zone, hour, "HH", clock);
            bindClock(views, R.id.widget_card_minute, zone, "mm", "mm", clock);
        } else {
            String twentyFourHour = WidgetTextFormatter.timePattern(locale, true, false);
            bindClock(views, R.id.widget_time, zone, sameClockLanguage
                    ? WidgetTextFormatter.timePattern(locale, false, false) : twentyFourHour,
                    twentyFourHour, clock);
        }

        PendingIntent calendar = WeatherCardIntents.calendar(context, widgetId, 0, today);
        String weekday = style == Style.OUTLOOK
                ? DateTimeFormatter.ofPattern("EEE", locale).format(today)
                : WidgetTextFormatter.formatWeekday(now, zone, locale);
        String date = style == Style.CITY
                ? weekday + "\n" + dateFormat.format(today)
                : dateFormat.format(today) + "  " + weekday;
        if (style == Style.FLIP || style == Style.OUTLOOK) {
            String lunar = WidgetCalendarText.lunarDate(localized, locale, now, zone);
            String observances = WidgetCalendarText.observances(localized, today);
            if (style == Style.FLIP) {
                views.setTextViewText(R.id.widget_lunar, lunar);
                views.setOnClickPendingIntent(R.id.widget_lunar, calendar);
            } else {
                date = WidgetTextFormatter.join(date, lunar);
            }
            views.setTextViewText(R.id.widget_holiday, observances);
            views.setViewVisibility(R.id.widget_holiday, observances.isEmpty() ? View.GONE : View.VISIBLE);
            views.setOnClickPendingIntent(R.id.widget_holiday, calendar);
        }
        views.setTextViewText(R.id.widget_date, date);
        views.setOnClickPendingIntent(R.id.widget_date, calendar);

        views.setTextViewText(R.id.widget_card_location, location);
        views.setViewVisibility(R.id.widget_card_location_region, location.isEmpty() ? View.GONE : View.VISIBLE);
        String temperature = current == null ? "" : WeatherTemperatureFormatter.format(current.temperature, unit);
        String condition = current == null ? localized.getString(R.string.widget_card_weather_unavailable)
                : localizedWeatherText(locale, current.text);
        weatherIcon(context, views, R.id.widget_weather_icon, current == null ? null : current.icon, 42);

        views.setTextViewText(R.id.widget_weather_summary, condition);
        views.setTextViewText(R.id.widget_temperature, temperature.isEmpty() ? "—" : temperature);
        if (style == Style.OUTLOOK) {
            OutlookSkyPalette.at(local.toLocalTime()).apply(views);
            String range = temperatureRange(findDay(forecast, today), unit);
            views.setTextViewText(R.id.widget_card_outlook_today_range, range);
            views.setViewVisibility(R.id.widget_card_outlook_today_range, range.isEmpty() ? View.GONE : View.VISIBLE);
            for (int offset = 1; offset <= 3; offset++) {
                renderDay(context, widgetId, views, offset, today.plusDays(offset), dateFormat,
                        locale, unit, forecast, "", false);
            }
        }
        return views;
    }

    private static void bindClock(RemoteViews views, int view, TimeZone zone, CharSequence twelve,
            String twentyFour, PendingIntent action) {
        views.setCharSequence(view, "setFormat12Hour", twelve);
        views.setCharSequence(view, "setFormat24Hour", twentyFour);
        views.setString(view, "setTimeZone", zone.getID());
        views.setOnClickPendingIntent(view, action);
    }

    private static void renderDay(Context context, int widgetId, RemoteViews views, int offset,
            LocalDate day, DateTimeFormatter dateFormat, Locale locale, String unit, DailyForecastData forecast,
            String location, boolean showCondition) {
        int dateId = DATES[offset];
        views.setTextViewText(dateId, location.isEmpty() ? dateFormat.format(day) : location);
        views.setOnClickPendingIntent(dateId, location.isEmpty()
                ? WeatherCardIntents.calendar(context, widgetId, offset, day)
                : WeatherCardIntents.app(context, widgetId, false));
        DailyForecast entry = findDay(forecast, day);
        String range = temperatureRange(entry, unit);
        views.setTextViewText(RANGES[offset], range.isEmpty() ? "—" : range);
        String condition = entry == null ? "" : localizedWeatherText(locale, entry.textDay);
        if (showCondition) {
            views.setTextViewText(CONDITIONS[offset], condition);
        } else {
            views.setContentDescription(RANGES[offset], condition.isEmpty() ? null
                    : WidgetTextFormatter.join(condition, range));
        }
        weatherIcon(context, views, ICONS[offset], entry == null ? null : entry.iconDay, 24);
    }

    private static String locationText(Locale locale, String city, String district) {
        String localizedCity = localizedWeatherText(locale, city);
        String localizedDistrict = localizedWeatherText(locale, district);
        return WeatherModels.locationText(localizedCity.isEmpty() ? null : localizedCity, localizedDistrict);
    }

    private static String localizedWeatherText(Locale locale, String text) {
        if (text == null || text.trim().isEmpty()) return "";
        // QWeather can return a place's local language when it has no matching translation.
        String language = locale.getLanguage();
        boolean fits = text.codePoints().filter(Character::isLetter)
                .mapToObj(Character.UnicodeScript::of).allMatch(script -> {
                    switch (language) {
                        case "ja":
                            return script == Character.UnicodeScript.HAN || script == Character.UnicodeScript.HIRAGANA
                                    || script == Character.UnicodeScript.KATAKANA || script == Character.UnicodeScript.COMMON;
                        case "ko":
                            return script == Character.UnicodeScript.HANGUL;
                        case "en":
                            return script == Character.UnicodeScript.LATIN;
                        default:
                            return script == Character.UnicodeScript.HAN;
                    }
                });
        if (!fits) return "";
        return "zh".equals(language) ? WidgetCalendarText.toChineseScript(locale, text) : text;
    }

    private static DailyForecast findDay(DailyForecastData forecast, LocalDate day) {
        return forecast == null ? null : forecast.findByDate(day.toString());
    }

    private static String temperatureRange(DailyForecast entry, String unit) {
        if (entry == null) return "";
        String low = WeatherTemperatureFormatter.numeric(entry.tempMin, unit);
        String high = WeatherTemperatureFormatter.numeric(entry.tempMax, unit);
        if (low.isEmpty() || high.isEmpty()) return "";
        return low + "°/" + high + WeatherTemperatureFormatter.symbol(unit);
    }

    private static void weatherIcon(Context context, RemoteViews views, int view, String code, int dp) {
        String normalized = WidgetWeatherIconFactory.normalizedCode(code);
        switch (normalized) {
            case "100":
                views.setImageViewResource(view, R.drawable.widget_card_sunny);
                break;
            case "101":
            case "102":
            case "103":
                views.setImageViewResource(view, R.drawable.widget_card_partly_cloudy);
                break;
            default:
                int size = Math.round(dp * context.getResources().getDisplayMetrics().density);
                int color = normalized.startsWith("3") ? 0xff82c5ff : 0xffc6e5f1;
                views.setImageViewBitmap(view, WidgetWeatherIconFactory.render(context, normalized, true, color, size));
                break;
        }
    }
}
