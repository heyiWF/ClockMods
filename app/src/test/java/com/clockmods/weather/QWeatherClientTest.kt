package com.clockmods.weather

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class QWeatherClientTest {
    @Test fun formatLocationUsesLongitudeThenLatitude() {
        assertEquals("113.42,23.19", QWeatherClient.formatLocation(23.186900, 113.419152))
    }

    @Test fun warningUsesDetailedHeadlineWhenAvailable() {
        val alert = JSONObject("{\"headline\":\"深圳市台风红色预警信号\",\"eventType\":{\"name\":\"台风\"},\"color\":{\"code\":\"red\"}}")
        assertEquals("深圳市台风红色预警信号", QWeatherClient.formatWarning(alert))
    }

    @Test fun warningCombinesEventAndOfficialColorWithoutHeadline() {
        val alert = JSONObject("{\"eventType\":{\"name\":\"台风\"},\"color\":{\"code\":\"red\"}}")
        assertEquals("台风红色预警", QWeatherClient.formatWarning(alert))
    }

    @Test fun warningPreservesUnknownFutureColorCode() {
        val alert = JSONObject("{\"eventType\":{\"name\":\"暴雨\"},\"color\":{\"code\":\"crimson\"}}")
        assertEquals("暴雨crimson预警", QWeatherClient.formatWarning(alert))
    }

    @Test fun formatsMultipleWarningsAndSkipsInvalidItems() {
        val alerts = JSONArray("[{\"headline\":\"台风红色预警\"},null,{\"eventType\":{\"name\":\"暴雨\"},\"color\":{\"code\":\"orange\"}}]")
        assertEquals("台风红色预警\n暴雨橙色预警", QWeatherClient.formatWarnings(alerts))
    }
}
