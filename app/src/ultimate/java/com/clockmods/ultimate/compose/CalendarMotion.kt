package com.clockmods.ultimate.compose

import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.clockmods.sdk.style.MarqueeSpec
import kotlinx.coroutines.delay

internal val LocalCalendarMarquee = staticCompositionLocalOf { MarqueeSpec.DEFAULT }
internal val LocalCalendarMotionActive = staticCompositionLocalOf { false }
internal val LocalCalendarCarouselTimeline = staticCompositionLocalOf<CalendarCarouselTimeline?> { null }

/** The host owns motion activation; previews and disposed pages do not keep ticking. */
@Composable
internal fun CalendarMotionProvider(spec: MarqueeSpec, content: @Composable () -> Unit) {
    val owner = LocalLifecycleOwner.current
    var resumed by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ ->
            resumed = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    CompositionLocalProvider(LocalCalendarMarquee provides spec,
        LocalCalendarMotionActive provides resumed, content = content)
}

/**
 * One clock per visible grid. A round lasts until its slowest field has finished scrolling,
 * so every label turns over at the same moment instead of each cell keeping its own timer.
 */
internal class CalendarCarouselTimeline {
    private val cells = mutableStateMapOf<Any, List<Long>>()

    val hasCyclingCells: Boolean get() = cells.isNotEmpty()

    var round by mutableIntStateOf(0)
        private set
    /** Bumped when the grid's fields change, so a running round re-measures them before it turns. */
    var revision by mutableIntStateOf(0)
        private set

    fun join(key: Any, holds: List<Long>) {
        if (holds.isEmpty()) { leave(key); return }
        if (cells[key] == holds) return
        cells[key] = holds
        revision++
    }

    fun leave(key: Any) {
        if (cells.remove(key) != null) revision++
    }

    /** The longest hold among the labels this round shows, so no field is cut off mid-scroll. */
    fun hold(): Long = cells.values.maxOfOrNull { it[round % it.size] }?.coerceAtLeast(HOLD_MS)
        ?: HOLD_MS

    fun advance() { round++ }

    companion object {
        const val HOLD_MS = 3000L
        const val TRANSITION_MS = 200L
    }
}

/** Gives every cell of one grid the same round clock; each page of the pager keeps its own. */
@Composable
internal fun CalendarCarouselTimelineProvider(content: @Composable () -> Unit) {
    val timeline = remember { CalendarCarouselTimeline() }
    CompositionLocalProvider(LocalCalendarCarouselTimeline provides timeline) { content() }
    CalendarCarouselDriver(timeline)
}

/** A label with no grid around it still needs the clock that turns it over. */
@Composable
internal fun calendarCarouselTimeline(): CalendarCarouselTimeline {
    val shared = LocalCalendarCarouselTimeline.current
    if (shared != null) return shared
    val own = remember { CalendarCarouselTimeline() }
    CalendarCarouselDriver(own)
    return own
}

@Composable
private fun CalendarCarouselDriver(timeline: CalendarCarouselTimeline) {
    if (!LocalCalendarMotionActive.current || !timeline.hasCyclingCells) return
    LaunchedEffect(timeline, timeline.revision) {
        while (true) {
            delay(timeline.hold())
            timeline.advance()
            // The incoming label starts its own marquee once the vertical slide has settled.
            delay(CalendarCarouselTimeline.TRANSITION_MS)
        }
    }
}
