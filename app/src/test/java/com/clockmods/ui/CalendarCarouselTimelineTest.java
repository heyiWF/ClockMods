package com.clockmods.ui;

import static org.junit.Assert.assertEquals;
import org.junit.Test;

public final class CalendarCarouselTimelineTest {
    private static CalendarCarouselTimeline.Cell cell(long... holds) {
        return new CalendarCarouselTimeline.Cell() {
            public long holdForRound(long round) { return holds[(int) (round % holds.length)]; }
            public void invalidate() {}
        };
    }

    @Test public void eachRoundWaitsForItsLongestVisibleField() {
        CalendarCarouselTimeline timeline = new CalendarCarouselTimeline();
        timeline.join(cell(7000, 3000), 100);
        timeline.join(cell(3000, 5000, 3000), 101);
        timeline.update(7100);
        assertEquals(7000, timeline.hold());
        assertEquals(0, timeline.round());
        timeline.update(7299);
        assertEquals(0, timeline.round());
        timeline.update(7300);
        assertEquals(1, timeline.round());
        assertEquals(5000, timeline.hold());
        timeline.update(12500);
        assertEquals(2, timeline.round());
        assertEquals(7000, timeline.hold());
    }

    @Test public void changingWidthOrLeavingTheGridRecalculatesTheCurrentRound() {
        CalendarCarouselTimeline timeline = new CalendarCarouselTimeline();
        long[] measured = {8000};
        CalendarCarouselTimeline.Cell longest = cell(measured);
        timeline.join(longest, 0);
        timeline.join(cell(4000), 0);
        timeline.update(100);
        assertEquals(8000, timeline.hold());
        measured[0] = 6000;
        timeline.changed();
        timeline.update(200);
        assertEquals(6000, timeline.hold());
        timeline.leave(longest);
        timeline.update(300);
        assertEquals(4000, timeline.hold());
    }
}
