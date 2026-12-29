package com.clockmods.weather;

public final class QWeatherConfig {
    private QWeatherConfig() { }
    public static boolean isConfigured() { return WeatherRoute.isConfigured(); }
    public static String apiHost() { return WeatherRoute.HOST; }

    static boolean isApiHost(String value) {
        return value != null && value.length() <= 253
                && value.matches("(?i)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+qweatherapi\\.com");
    }
}
