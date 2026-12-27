package com.clockmods.widget.update;

import android.content.Context;

import com.clockmods.background.ClockPreferences;
import com.clockmods.weather.DailyForecastRepository;
import com.clockmods.weather.QWeatherClient;
import com.clockmods.weather.QWeatherConfig;
import com.clockmods.weather.WeatherModels.DailyForecastData;
import com.clockmods.weather.WeatherModels.WeatherDisplayData;
import com.clockmods.weather.WeatherPoint;
import com.clockmods.weather.WeatherRepository;

import java.util.Objects;
import java.util.TimeZone;

/** Gives forecast widgets a longer cache without replacing the calendar's existing forecast. */
public final class WeatherCardForecast {
    private WeatherCardForecast() { }

    public static DailyForecastData cached(Context context, ClockPreferences preferences,
            WeatherDisplayData observation, long now) {
        String source = preferences.getWeatherLocationMode();
        String locationId = preferences.getWeatherLocationId();
        TimeZone zone = TimeZone.getDefault();
        DailyForecastData extended = new DailyForecastRepository(context, true)
                .getCached(source, locationId, now, zone);
        if (matchesLocation(extended, observation)) return extended;

        DailyForecastData standard = new DailyForecastRepository(context)
                .getCached(source, locationId, now, zone);
        return matchesLocation(standard, observation) ? standard : null;
    }

    /** Returns whether the worker should retry. Periodic and add-widget work can overlap. */
    public static synchronized boolean refreshFailed(Context context) {
        ClockPreferences preferences = new ClockPreferences(context);
        String source = preferences.getWeatherLocationMode();
        String locationId = preferences.getWeatherLocationId();
        String language = preferences.getClockLanguage();
        WeatherRepository weather = new WeatherRepository(context);
        WeatherDisplayData observation = weather.getCached(source, locationId);
        if (observation == null || observation.locationId == null || observation.locationId.isEmpty()) {
            return false;
        }

        DailyForecastRepository repository = new DailyForecastRepository(context, true);
        DailyForecastData cached = repository.getCached(source, locationId,
                System.currentTimeMillis(), TimeZone.getDefault());
        if (matchesLocation(cached, observation)) return false;

        try {
            QWeatherClient client = new QWeatherClient(context, QWeatherConfig.apiHost());
            boolean manual = ClockPreferences.WEATHER_LOCATION_MANUAL.equals(source);
            // GeoAPI IDs name a district. Its center can have a different forecast.
            WeatherPoint point = observation.point;
            if (point == null) {
                point = client.savedLocation(observation.locationId, Objects.toString(observation.city, ""),
                        Objects.toString(observation.district, ""),
                        manual ? preferences.getWeatherLatitude() : Double.NaN,
                        manual ? preferences.getWeatherLongitude() : Double.NaN);
            }
            DailyForecastData forecast = client.fetchDaily(point, true);
            ClockPreferences current = new ClockPreferences(context);
            if (!source.equals(current.getWeatherLocationMode())
                    || !locationId.equals(current.getWeatherLocationId())
                    || !language.equals(current.getClockLanguage())) return false;
            WeatherDisplayData latest = weather.getCached(source, locationId);
            if (latest != null && matchesLocation(forecast, latest)) {
                repository.save(forecast, source);
            }
            return false;
        } catch (Exception ignored) {
            return true;
        }
    }

    private static boolean matchesLocation(DailyForecastData forecast, WeatherDisplayData observation) {
        if (forecast == null) return false;
        if (observation == null) return true;
        return observation.point == null ? Objects.equals(forecast.locationId, observation.locationId)
                : observation.point.sameLocation(forecast.point);
    }
}
