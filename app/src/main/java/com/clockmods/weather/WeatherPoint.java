package com.clockmods.weather;

import java.io.IOException;
import java.util.Locale;

/** Keep the GeoAPI ID for labels and caches. Weather v1 uses the actual coordinates. */
public final class WeatherPoint {
    final String locationId, city, district;
    final double latitude, longitude;

    WeatherPoint(String locationId, String city, String district, double latitude, double longitude)
            throws IOException {
        if (!valid(latitude, longitude)) throw new IOException("Invalid weather coordinates");
        this.locationId = locationId;
        this.city = city;
        this.district = district;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    static boolean valid(double latitude, double longitude) {
        return Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180;
    }

    String coordinates() {
        return String.format(Locale.US, "%.2f/%.2f", latitude, longitude);
    }

    String currentPath(String lang) {
        return "/weather/v1/current/" + coordinates() + "?localTime=true&lang=" + lang;
    }

    String dailyPath(String lang, boolean extended) {
        return "/weather/v1/daily/" + coordinates() + "?localTime=true&lang=" + lang
                + "&days=" + (extended ? 7 : 3);
    }
}
