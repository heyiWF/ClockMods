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
}
