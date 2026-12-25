package com.clockmods.pro;

import java.util.List;

/** Split times for the stopwatch's newest-first list of cumulative readings. */
final class StopwatchSplits {
    enum Highlight { NONE, FASTEST, SLOWEST }

    private final long[] millis;
    private long fastest = Long.MAX_VALUE;
    private long slowest = Long.MIN_VALUE;

    StopwatchSplits(List<Long> totals) {
        millis = new long[totals.size()];
        long previous = 0;
        for (int i = totals.size() - 1; i >= 0; i--) {
            long total = totals.get(i);
            millis[i] = Math.max(0, total - previous);
            previous = total;
            // Times that look identical at hundredths precision should tie.
            long centiseconds = millis[i] / 10;
            fastest = Math.min(fastest, centiseconds);
            slowest = Math.max(slowest, centiseconds);
        }
    }

    long millisAt(int index) {
        return millis[index];
    }

    Highlight highlightAt(int index) {
        if (fastest == slowest) return Highlight.NONE;
        long centiseconds = millis[index] / 10;
        if (centiseconds == fastest) return Highlight.FASTEST;
        if (centiseconds == slowest) return Highlight.SLOWEST;
        return Highlight.NONE;
    }
}
