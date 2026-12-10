package com.clockmods.widget

import com.clockmods.widget.render.WidgetTextFormatter
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetTextFormatterTest {
    @Test
    fun formatsRespectZoneAndLocale() {
        val now = Instant.parse("2026-09-18T17:00:00Z").toEpochMilli()
        val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
        assertEquals("星期六", WidgetTextFormatter.formatWeekday(now, shanghai, Locale.TAIWAN))
        assertEquals("hh:mm a", WidgetTextFormatter.timePattern(Locale.ENGLISH, false))
        assertEquals("HH:mm", WidgetTextFormatter.timePattern(Locale.CHINA, true))
        assertEquals("A · B", WidgetTextFormatter.join("", null, "A", "B", "A"))
    }
}
