package com.clockmods.pro;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class StopwatchFormatTest {
    @Test public void hoursStartAtSixtyMinutesAndNeverWrap() {
        assertEquals("00:00.00", ProStopwatchFragment.format(0L));
        assertEquals("59:59.99", ProStopwatchFragment.format(3599999L));
        assertEquals("1:00:00.00", ProStopwatchFragment.format(3600000L));
        assertEquals("1:40:00.00", ProStopwatchFragment.format(6000000L));
        assertEquals("24:00:00.00", ProStopwatchFragment.format(86400000L));
        assertEquals("123:04:05.67", ProStopwatchFragment.format(443045678L));
    }
}
