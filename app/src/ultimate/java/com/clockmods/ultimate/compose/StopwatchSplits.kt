package com.clockmods.ultimate.compose

/** Split times for the stopwatch's newest-first list of cumulative readings. */
internal class StopwatchSplits(totals: List<Long>) {
    enum class Highlight { NONE, FASTEST, SLOWEST }

    private val millis = LongArray(totals.size) { i ->
        (totals[i] - (totals.getOrNull(i + 1) ?: 0L)).coerceAtLeast(0L)
    }

    // Times that look identical at hundredths precision should tie.
    private val fastest = millis.minOrNull()?.div(10L)
    private val slowest = millis.maxOrNull()?.div(10L)

    fun millisAt(index: Int) = millis[index]

    fun highlightAt(index: Int): Highlight {
        if (fastest == slowest) return Highlight.NONE
        return when (millis[index] / 10L) {
            fastest -> Highlight.FASTEST
            slowest -> Highlight.SLOWEST
            else -> Highlight.NONE
        }
    }
}
