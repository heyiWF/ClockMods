package com.clockmods.widget.render;

import android.content.Context;
import android.content.res.Resources;
import android.icu.text.Transliterator;

import com.clockmods.R;
import com.clockmods.calendar.HolidayRepository;
import com.clockmods.calendar.LunarCalendar;
import com.clockmods.pro.LunarAlmanac;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

final class WidgetCalendarText {
    private static final ThreadLocal<Transliterator> TRADITIONAL =
            ThreadLocal.withInitial(() -> Transliterator.getInstance("Hans-Hant"));
    private static final ThreadLocal<Transliterator> SIMPLIFIED =
            ThreadLocal.withInitial(() -> Transliterator.getInstance("Hant-Hans"));
    private static HolidayRepository bundledHolidays;

    private WidgetCalendarText() { }

    static String lunarDate(Context localized, Locale locale, long now, TimeZone zone) {
        Calendar date = Calendar.getInstance(zone, Locale.ROOT);
        date.setTimeInMillis(now);
        LunarCalendar.LunarDate lunar = LunarCalendar.fromSolar(date);
        if (lunar == null) return "";
        if ("zh".equals(locale.getLanguage())) {
            String text = LunarCalendar.formatMonth(lunar.month, lunar.leap) + LunarCalendar.formatDay(lunar.day);
            return Locale.TRADITIONAL_CHINESE.equals(locale) ? toChineseScript(locale, text) : text;
        }
        return localized.getString(lunar.leap ? R.string.widget_lunar_numeric_leap : R.string.widget_lunar_numeric,
                lunar.month, lunar.day);
    }

    static String observances(Context localized, LocalDate date) {
        List<String> names = new ArrayList<>(LunarAlmanac.of(date.getYear(), date.getMonthValue() - 1,
                date.getDayOfMonth()).festivals());
        HolidayRepository.HolidayStatus holiday = bundledHolidays(localized).statusOn(date.toString());
        if (holiday != null && holiday.offDay) names.addAll(Arrays.asList(holiday.name.split("、")));
        if (names.isEmpty()) return "";

        Resources resources = localized.getResources();
        List<String> keys = Arrays.asList(resources.getStringArray(R.array.widget_observance_keys));
        String[] labels = resources.getStringArray(R.array.widget_observance_labels);
        LinkedHashSet<String> translated = new LinkedHashSet<>();
        for (String name : names) {
            int index = keys.indexOf(name);
            translated.add(index < 0 ? localized.getString(R.string.widget_observance_default) : labels[index]);
        }
        return String.join(" · ", translated);
    }

    static String toChineseScript(Locale locale, String text) {
        return (Locale.TRADITIONAL_CHINESE.equals(locale) ? TRADITIONAL : SIMPLIFIED).get().transliterate(text);
    }

    private static synchronized HolidayRepository bundledHolidays(Context context) {
        if (bundledHolidays == null) bundledHolidays = new HolidayRepository(context.getApplicationContext());
        return bundledHolidays;
    }
}
