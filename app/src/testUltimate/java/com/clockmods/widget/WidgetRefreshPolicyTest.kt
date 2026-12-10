package com.clockmods.widget

import com.clockmods.widget.update.WidgetMidnightScheduler
import com.clockmods.widget.update.WidgetRefreshPolicy
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetRefreshPolicyTest {
    @Test
    fun onlyUsefulBoundedWork() {
        assertFalse(WidgetRefreshPolicy.shouldSchedule(0))
        assertTrue(WidgetRefreshPolicy.shouldSchedule(1))
        assertFalse(WidgetRefreshPolicy.shouldRetry(false, true, 0))
        assertFalse(WidgetRefreshPolicy.shouldRetry(true, false, 0))
        assertTrue(WidgetRefreshPolicy.shouldRetry(true, true, 1))
        assertFalse(WidgetRefreshPolicy.shouldRetry(true, true, 2))
    }

    @Test
    fun midnightAccountsForDst() {
        val now = Instant.parse("2026-03-08T05:00:00Z").toEpochMilli()
        val newYork = TimeZone.getTimeZone("America/New_York")
        assertEquals(23 * 3_600_000L, WidgetMidnightScheduler.nextMidnight(now, newYork) - now)
        val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
        assertEquals(
            Instant.parse("2026-03-08T16:00:00Z").toEpochMilli(),
            WidgetMidnightScheduler.nextMidnight(now, shanghai),
        )
    }
}
