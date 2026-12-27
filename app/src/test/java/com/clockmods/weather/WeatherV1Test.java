package com.clockmods.weather;

import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class WeatherV1Test {
    private static WeatherPoint point() throws IOException {
        return new WeatherPoint("101280601", "深圳市", "南山区", 22.5367, 113.926);
    }

    @Test public void usesDedicatedHostOnly() {
        assertTrue(QWeatherConfig.isApiHost("example.xy.qweatherapi.com"));
        for (String host : new String[]{"", "api.qweather.com", "devapi.qweather.com",
                "geoapi.qweather.com", "https://abc.qweatherapi.com", "abc.qweatherapi.com/path",
                "abc.qweatherapi.com.invalid", "abc..qweatherapi.com"}) {
            assertFalse(host, QWeatherConfig.isApiHost(host));
        }
    }

    @Test public void currentUsesLatitudeFirstAndLocalTime() throws Exception {
        assertEquals("/weather/v1/current/22.54/113.93?localTime=true&lang=zh", point().currentPath("zh"));
        assertEquals("-22.54/-113.93", new WeatherPoint("id", "", "", -22.5367, -113.926).coordinates());
        assertTrue(WeatherPoint.valid(0, 0));
        assertFalse(WeatherPoint.valid(Double.NaN, 1));
        assertFalse(WeatherPoint.valid(1, Double.POSITIVE_INFINITY));
        assertFalse(WeatherPoint.valid(90.01, 1));
        assertFalse(WeatherPoint.valid(1, -180.01));
    }

    @Test public void parsesUnwrappedCurrentAndPreservesOptionalData() throws Exception {
        JSONObject body = new JSONObject("{\"validTime\":\"2026-12-27T01:30+08:00\","
                + "\"condition\":{\"text\":\"晴\",\"code\":\"100\"},\"temperature\":{\"value\":-6.49},"
                + "\"feelsLike\":{\"value\":-8.5},\"humidity\":0.35,"
                + "\"wind\":{\"direction\":{\"compass\":\"wsw\"},\"scale\":2},"
                + "\"precipitation\":{\"amount\":{\"value\":0.05},\"intensity\":{\"value\":2}}}");
        WeatherModels.WeatherDetail detail = WeatherV1.detail(body, "zh", "预警", new String[]{"50", "优"});
        WeatherModels.WeatherDisplayData now = WeatherV1.current(body, point(), 456L, detail);
        assertEquals("101280601", now.locationId);
        assertTrue(point().sameLocation(now.point));
        assertEquals("晴", now.text);
        assertEquals("150", now.icon);
        assertEquals("-6", now.temperature);
        assertEquals(456L, now.updatedAt);
        assertEquals("-9", now.detail.feelsLike);
        assertEquals("35", now.detail.humidity);
        assertEquals("西南偏西风", now.detail.windDir);
        assertEquals("2", now.detail.windScale);
        assertEquals("0.05", now.detail.precip);
        assertEquals("预警", now.detail.warning);
        assertEquals("50", now.detail.aqiValue);
        assertEquals("优", now.detail.aqiCategory);
        assertEquals("WSW", WeatherV1.detail(body, "en", null, new String[2]).windDir);
        assertEquals("西南偏西風", WeatherV1.detail(body, "zh-hant", null, new String[2]).windDir);
        body.put("validTime", "2026-12-27T07:00+08:00");
        assertEquals("100", WeatherV1.current(body, point(), 0, null).icon);
        body.put("validTime", "2026-12-27T19:00+08:00");
        assertEquals("150", WeatherV1.current(body, point(), 0, null).icon);
    }

    @Test public void cachedGpsPointKeepsTheRequestCoordinatesInsteadOfTheDistrictCenter() throws Exception {
        WeatherPoint gps = new WeatherPoint("101280603", "深圳", "福田", 22.541234, 114.059876);
        JSONObject cache = new JSONObject().put("locationId", "101280603")
                .put("city", "深圳").put("district", "福田");
        assertNull(WeatherPoint.fromCache(cache));
        gps.writeCoordinates(cache);
        assertEquals(22.54, cache.getDouble("latitude"), 0.0);
        assertEquals(114.06, cache.getDouble("longitude"), 0.0);
        WeatherPoint restored = WeatherPoint.fromCache(new JSONObject(cache.toString()));
        assertTrue(gps.sameLocation(restored));
        assertEquals("/weather/v1/daily/22.54/114.06?localTime=true&lang=zh&days=7",
                restored.dailyPath("zh", true));
        assertFalse(gps.sameLocation(new WeatherPoint("101280603", "深圳", "福田", 22.541, 114.051)));
        assertFalse(gps.sameLocation(new WeatherPoint("another", "", "", 22.54, 114.06)));
        assertFalse(gps.sameLocation(null));
        cache.remove("longitude");
        assertNull(WeatherPoint.fromCache(cache));
        assertNull(WeatherPoint.fromCache(cache.put("longitude", 181)));
    }

    @Test public void preservesZerosAndDoesNotInventMissingMetrics() throws Exception {
        JSONObject body = new JSONObject("{\"temperature\":{\"value\":0},\"feelsLike\":null,"
                + "\"humidity\":0,\"wind\":{\"scale\":0},\"precipitation\":{\"amount\":{\"value\":0}}}");
        WeatherModels.WeatherDetail detail = WeatherV1.detail(body, "zh", null, new String[2]);
        assertEquals("0", WeatherV1.current(body, point(), 1L, null).temperature);
        assertEquals("", detail.feelsLike);
        assertEquals("0", detail.humidity);
        assertEquals("0", detail.windScale);
        assertEquals("0", detail.precip);
        assertEquals("", detail.windDir);
        assertNull(detail.warning);
        assertEquals("", WeatherV1.detail(new JSONObject(), "zh", null, new String[2]).humidity);
    }

    @Test(expected = IOException.class)
    public void rejectsNonWeatherPayload() throws Exception {
        WeatherV1.current(new JSONObject("{\"error\":{\"status\":403}}"), point(), 0L, null);
    }

    @Test public void datesComeFromTheLocationAndTemperaturesCoverTheWholeDay() throws Exception {
        assertEquals("/weather/v1/daily/22.54/113.93?localTime=true&lang=zh-hant&days=3",
                point().dailyPath("zh-hant", false));
        assertEquals("/weather/v1/daily/22.54/113.93?localTime=true&lang=en&days=7",
                point().dailyPath("en", true));
        JSONObject body = new JSONObject("{\"days\":[null,{},"
                + "{\"forecastStartTime\":\"2026-07-30T00:00+08:00\",\"temperatureMax\":{\"value\":33}},"
                + "{\"forecastStartTime\":\"2026-07-28T00:00+08:00\","
                + "\"temperatureMin\":{\"value\":26.8},\"temperatureMax\":{\"value\":35.3},"
                + "\"daytime\":{\"temperatureMin\":{\"value\":31},\"condition\":{\"code\":\"100\",\"text\":\"晴\"},"
                + "\"wind\":{\"direction\":{\"compass\":\"s\"},\"scale\":2},\"humidity\":0.63},"
                + "\"nighttime\":{\"humidity\":0.85,\"condition\":{\"code\":\"305\"}}}]}");
        WeatherModels.DailyForecastData data = WeatherV1.daily(body, point(), 123L, "zh");
        assertEquals(2, data.entries.size());
        assertTrue(point().sameLocation(data.point));
        assertEquals("", data.entries.get(0).humidity);
        assertEquals(123L, data.updatedAt);
        WeatherModels.DailyForecast today = data.findByDate("2026-07-28");
        assertEquals("27", today.tempMin);
        assertEquals("35", today.tempMax);
        assertEquals("100", today.iconDay);
        assertEquals("晴", today.textDay);
        assertEquals("南风", today.windDirDay);
        assertEquals("2", today.windScaleDay);
        assertEquals("63", today.humidity);
        assertNull(data.findByDate("2026-07-29"));
    }

    @Test(expected = IOException.class)
    public void rejectsEmptyDailyForecast() throws Exception {
        WeatherV1.daily(new JSONObject("{\"days\":[]}"), point(), 123L, "zh");
    }

    @Test(expected = IOException.class)
    public void rejectsUndatedForecast() throws Exception {
        WeatherV1.daily(new JSONObject("{\"days\":[null,{\"forecastStartTime\":\"bad\"}]}"), point(), 0L, "en");
    }
}
