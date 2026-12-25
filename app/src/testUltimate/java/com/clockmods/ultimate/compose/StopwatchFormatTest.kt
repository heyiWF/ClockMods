package com.clockmods.ultimate.compose

import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchFormatTest {
    @Test
    fun hoursStartAtSixtyMinutesAndNeverWrap() {
        assertEquals("00:00.00", formatStopwatch(0L))
        assertEquals("59:59.99", formatStopwatch(3599999L))
        assertEquals("1:00:00.00", formatStopwatch(3600000L))
        assertEquals("1:40:00.00", formatStopwatch(6000000L))
        assertEquals("24:00:00.00", formatStopwatch(86400000L))
        assertEquals("123:04:05.67", formatStopwatch(443045678L))
    }
}
