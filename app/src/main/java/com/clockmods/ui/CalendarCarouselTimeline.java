package com.clockmods.ui;

import java.util.LinkedHashSet;
import java.util.Set;

/** One clock per visible calendar grid. Each round waits for its slowest current label. */
public final class CalendarCarouselTimeline {
    static final long HOLD_MS = 3000L;
    static final long TRANSITION_MS = 200L;

    interface Cell {
        long holdForRound(long round);
        void invalidate();
    }

    private final Set<Cell> cells = new LinkedHashSet<>();
    private long round;
    private long startedAt;
    private long hold;
    private boolean dirty = true;

    void join(Cell cell, long now) {
        if (cells.isEmpty()) {
            round = 0;
            startedAt = now;
        }
        if (cells.add(cell)) changed();
    }

    void leave(Cell cell) {
        if (cells.remove(cell)) changed();
    }

    void changed() {
        if (dirty) return;
        dirty = true;
        for (Cell cell : cells) cell.invalidate();
    }

    void update(long now) {
        if (dirty) measureHold();
        if (now - startedAt >= hold + TRANSITION_MS) {
            startedAt = now;
            round++;
            measureHold();
        }
    }

    private void measureHold() {
        hold = HOLD_MS;
        for (Cell cell : cells) hold = Math.max(hold, cell.holdForRound(round));
        dirty = false;
    }

    long round() { return round; }
    long hold() { return hold; }
    long elapsed(long now) { return Math.max(0L, now - startedAt); }
}
