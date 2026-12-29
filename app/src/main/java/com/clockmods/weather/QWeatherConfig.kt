package com.clockmods.weather

object QWeatherConfig {
    @JvmStatic fun isConfigured(): Boolean = WeatherRoute.isConfigured()
    @JvmStatic fun apiHost(): String = WeatherRoute.HOST

    @JvmStatic fun isApiHost(value: String): Boolean =
        value.length <= 253 && value.matches(Regex("(?i)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+qweatherapi\\.com"))
}
