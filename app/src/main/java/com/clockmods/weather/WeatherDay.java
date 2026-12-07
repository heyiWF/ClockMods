package com.clockmods.weather;

import java.util.Calendar;
import java.util.TimeZone;

final class WeatherDay {
    private WeatherDay() {}

    static long nextMidnight(long now, String zoneId) {
        TimeZone zone = zoneId == null || zoneId.isEmpty() ? TimeZone.getDefault() : TimeZone.getTimeZone(zoneId);
        Calendar day = Calendar.getInstance(zone);
        day.setTimeInMillis(now);
        day.add(Calendar.DAY_OF_MONTH, 1);
        day.set(Calendar.HOUR_OF_DAY, 0);
        day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0);
        day.set(Calendar.MILLISECOND, 0);
        return day.getTimeInMillis();
    }
}
