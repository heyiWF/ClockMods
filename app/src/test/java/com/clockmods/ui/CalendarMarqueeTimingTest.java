package com.clockmods.ui;

import com.clockmods.sdk.style.MarqueeSpec;

import org.junit.Test;
import static org.junit.Assert.*;

public class CalendarMarqueeTimingTest {
    @Test public void eachBeltLapPausesWithoutJumpingAtTheSeam() {
        float distance = MarqueeSpec.DEFAULT.loopDistance(300f, 20f, 2f);
        assertEquals(348f, distance, .01f);
        long scroll = MarqueeSpec.DEFAULT.scrollMillis(distance, 2f);
        long cycle = 1000L + scroll;
        assertEquals(0f, MarqueeSpec.DEFAULT.loopOffset(999L, distance, 2f), 0f);
        assertTrue(MarqueeSpec.DEFAULT.loopOffset(2000L, distance, 2f) > 0f);
        assertTrue(MarqueeSpec.DEFAULT.loopOffset(cycle - 1, distance, 2f) > distance - .1f);
        assertEquals(0f, MarqueeSpec.DEFAULT.loopOffset(cycle, distance, 2f), 0f);
        assertEquals(0f, MarqueeSpec.DEFAULT.loopOffset(cycle + 999, distance, 2f), 0f);
        assertEquals(0f, MarqueeSpec.DEFAULT.loopOffset(-10L, distance, 2f), 0f);
    }

    @Test public void footerRestsAtTheTailBeforeAdvancing() {
        long hold = MarqueeSpec.DEFAULT.holdMillis(300f, 2f);
        assertEquals(5750L, hold);
        assertEquals(0f, MarqueeSpec.DEFAULT.scrollOffset(999L, 300f, 2f), 0f);
        assertEquals(300f, MarqueeSpec.DEFAULT.scrollOffset(hold - 1000L, 300f, 2f), 0f);
        assertEquals(300f, MarqueeSpec.DEFAULT.scrollOffset(hold - 1L, 300f, 2f), 0f);
        assertEquals(3000L, MarqueeSpec.DEFAULT.holdMillis(0f, 2f));
        assertEquals(1500L, MarqueeSpec.DEFAULT.scrollMillis(60f, 1f));
        assertEquals(1500L, MarqueeSpec.DEFAULT.scrollMillis(120f, 2f));
    }
}
