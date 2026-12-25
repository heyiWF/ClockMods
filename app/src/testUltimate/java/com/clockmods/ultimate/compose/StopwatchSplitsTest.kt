package com.clockmods.ultimate.compose

import com.clockmods.ultimate.compose.StopwatchSplits.Highlight.*
import org.junit.Assert.assertEquals
import org.junit.Test

class StopwatchSplitsTest {
    @Test
    fun comparesDisplayedSplitsAndReplacesBothOldRecords() {
        val splits = StopwatchSplits(listOf(4009L, 2009L, 1000L))
        assertEquals(2000L, splits.millisAt(0))
        assertEquals(SLOWEST, splits.highlightAt(0))
        assertEquals(FASTEST, splits.highlightAt(1))
        assertEquals(FASTEST, splits.highlightAt(2))

        val updated = StopwatchSplits(listOf(7009L, 4509L, 4009L, 2009L, 1000L))
        assertEquals(SLOWEST, updated.highlightAt(0))
        assertEquals(FASTEST, updated.highlightAt(1))
        for (i in 2..4) assertEquals(NONE, updated.highlightAt(i))
    }

    @Test
    fun singleAndEqualTimesStayNeutral() {
        assertEquals(NONE, StopwatchSplits(listOf(1000L)).highlightAt(0))
        val splits = StopwatchSplits(listOf(2009L, 1000L))
        assertEquals(NONE, splits.highlightAt(0))
        assertEquals(NONE, splits.highlightAt(1))
    }
}
