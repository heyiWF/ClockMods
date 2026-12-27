package com.clockmods.weather;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Locale;

/** Keep the GeoAPI ID for labels and caches. Weather v1 uses the actual coordinates. */
public final class WeatherPoint {
    final String locationId, city, district;
    public final double latitude, longitude;

    WeatherPoint(String locationId, String city, String district, double latitude, double longitude)
            throws IOException {
        if (!valid(latitude, longitude)) throw new IOException("Invalid weather coordinates");
        this.locationId = locationId;
        this.city = city;
        this.district = district;
        // Only retain the two decimal places sent to Weather v1, never the raw GPS fix.
        this.latitude = Double.parseDouble(String.format(Locale.US, "%.2f", latitude));
        this.longitude = Double.parseDouble(String.format(Locale.US, "%.2f", longitude));
    }

    static boolean valid(double latitude, double longitude) {
        return Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180;
    }

    void writeCoordinates(JSONObject cache) throws JSONException {
        cache.put("latitude", latitude).put("longitude", longitude);
    }

    static WeatherPoint fromCache(JSONObject cache) {
        // Older entries have no coordinates. Their ID and weather are still usable.
        String id = cache.optString("locationId");
        if (id.isEmpty()) return null;
        try {
            return new WeatherPoint(id, cache.optString("city"), cache.optString("district"),
                    cache.optDouble("latitude", Double.NaN), cache.optDouble("longitude", Double.NaN));
        } catch (IOException invalidCoordinates) {
            return null;
        }
    }

    public boolean sameLocation(WeatherPoint other) {
        return other != null && locationId.equals(other.locationId)
                && latitude == other.latitude && longitude == other.longitude;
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
