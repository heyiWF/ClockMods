package com.clockmods.pro;

import org.junit.Test;

import java.util.Arrays;

import static com.clockmods.pro.StopwatchSplits.Highlight.*;
import static org.junit.Assert.assertEquals;

public final class StopwatchSplitsTest {
    @Test public void comparesDisplayedSplitsAndReplacesBothOldRecords() {
        StopwatchSplits splits = new StopwatchSplits(Arrays.asList(4009L, 2009L, 1000L));
        assertEquals(2000L, splits.millisAt(0));
        assertEquals(SLOWEST, splits.highlightAt(0));
        assertEquals(FASTEST, splits.highlightAt(1));
        assertEquals(FASTEST, splits.highlightAt(2));

        splits = new StopwatchSplits(Arrays.asList(7009L, 4509L, 4009L, 2009L, 1000L));
        assertEquals(SLOWEST, splits.highlightAt(0));
        assertEquals(FASTEST, splits.highlightAt(1));
        for (int i = 2; i < 5; i++) assertEquals(NONE, splits.highlightAt(i));
    }

    @Test public void singleAndEqualTimesStayNeutral() {
        assertEquals(NONE, new StopwatchSplits(Arrays.asList(1000L)).highlightAt(0));
        StopwatchSplits splits = new StopwatchSplits(Arrays.asList(2009L, 1000L));
        assertEquals(NONE, splits.highlightAt(0));
        assertEquals(NONE, splits.highlightAt(1));
    }
}
