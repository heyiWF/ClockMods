package com.clockmods.ultimate.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The grid clock waits for the slowest field of a round before it turns every cell at once. */
class CalendarCarouselTimelineTest {
    @Test fun everyRoundWaitsForItsLongestField() {
        val timeline = CalendarCarouselTimeline()
        timeline.join("weekday", listOf(7000L, 3000L))
        timeline.join("weekend", listOf(3000L, 5000L, 3000L))
        assertEquals(7000L, timeline.hold())
        timeline.advance()
        assertEquals(5000L, timeline.hold())
        timeline.advance()
        assertEquals(7000L, timeline.hold())
    }

    @Test fun fittingLabelsKeepTheirBaseHold() {
        val timeline = CalendarCarouselTimeline()
        timeline.join("weekday", listOf(3000L, 3000L))
        timeline.join("weekend", listOf(3000L, 3000L, 3000L))
        assertEquals(CalendarCarouselTimeline.HOLD_MS, timeline.hold())
    }

    @Test fun aFieldThatJoinsOrLeavesRemeasuresTheRound() {
        val timeline = CalendarCarouselTimeline()
        timeline.join("long", listOf(8000L, 4000L))
        timeline.join("short", listOf(4000L, 4000L))
        val joined = timeline.revision
        assertEquals(8000L, timeline.hold())
        timeline.leave("long")
        assertEquals(4000L, timeline.hold())
        assertNotEquals(joined, timeline.revision)
        assertEquals(0, timeline.round)
    }
}
