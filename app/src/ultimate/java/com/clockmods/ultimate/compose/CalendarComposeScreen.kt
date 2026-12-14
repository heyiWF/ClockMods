package com.clockmods.ultimate.compose
import androidx.compose.foundation.layout.fillMaxSize

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import com.clockmods.ultimate.navigation.PredictiveAlertDialog as AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified
import com.clockmods.LocaleManager
import com.clockmods.R
import com.clockmods.background.BackgroundRepository
import com.clockmods.background.ClockPreferences
import com.clockmods.background.FontCatalog
import com.clockmods.calendar.CalendarMonth
import com.clockmods.calendar.HolidayRepository
import com.clockmods.pro.LunarAlmanac
import com.clockmods.pro.schedule.ScheduleItem
import com.clockmods.pro.schedule.ScheduleStore
import com.clockmods.ui.ClockTypefaceResolver
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

internal data class CalendarCellInfo(
    val day: CalendarMonth.Day,
    val lunar: String,
    val festivals: List<String>,
    val holiday: HolidayRepository.HolidayStatus?,
    val suitable: List<String>,
    val avoid: List<String>,
    val hasSchedule: Boolean,
    val showChineseCalendar: Boolean = true,
    val eventLabels: List<String> = emptyList(),
    val importedSchedules: List<ScheduleItem> = emptyList(),
)

internal data class CalendarTypography(
    val family: String,
    val weight: Int,
    val emphasizedWeight: Int,
    val displayFamily: FontFamily,
    val emphasizedDisplayFamily: FontFamily,
    val timeScale: Float,
    val dateScale: Float,
    val supportingScale: Float,
) {
    fun timeStyle(base: TextStyle, text: String, emphasized: Boolean = false): TextStyle =
        style(base, text, timeScale / ClockPreferences.DEFAULT_TIME_FONT_SCALE, emphasized)

    fun dateStyle(base: TextStyle, text: String, emphasized: Boolean = false): TextStyle =
        style(base, text, dateScale / ClockPreferences.DEFAULT_DATE_FONT_SCALE, emphasized)

    fun supportingStyle(base: TextStyle, text: String, emphasized: Boolean = false): TextStyle =
        style(base, text, supportingScale, emphasized)

    private fun style(
        base: TextStyle,
        text: String,
        scale: Float,
        emphasized: Boolean,
    ): TextStyle = base.copy(
        fontSize = base.fontSize * scale,
        lineHeight = if (base.lineHeight.isSpecified) base.lineHeight * scale else base.lineHeight,
        // Let Android fall back per missing glyph. A Chinese character in a mixed string must
        // not force its year, temperature, Latin labels and digits back to the system face.
        fontFamily = if (emphasized) emphasizedDisplayFamily else displayFamily,
        fontWeight = FontWeight(if (emphasized) emphasizedWeight else weight),
    )
}

private fun dayKey(year: Int, month: Int, day: Int): String = "$year-$month-$day"

@Composable
internal fun CalendarScreen(
    modifier: Modifier,
    refreshGeneration: Int,
    immersive: Boolean = false,
    onToggleChrome: () -> Unit = {},
) {
    val context = LocalContext.current
    val preferences = remember(context, refreshGeneration) { ClockPreferences(context) }
    val studioId = preferences.getCalendarTheme()
    val studioVersion = com.clockmods.ultimate.themes.StoreThemes.version(studioId)
    if (org.mods.themes.StudioFiles.installed(context,studioId,studioVersion)) {
        androidx.compose.runtime.key(studioId, studioVersion, refreshGeneration) {
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { org.mods.themes.StudioSurface(it, studioId, studioVersion) },
                modifier = modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(onTap = { onToggleChrome() })
                }, onRelease = { it.release() }, update = {}
            )
        }
        return
    }
    val scheduleStore = remember(context) { ScheduleStore(context) }
    val calendarStore = remember(context) { com.clockmods.calendar.imports.UserCalendarStore.get(context) }
    var importRevision by remember { mutableLongStateOf(0L) }
    DisposableEffect(calendarStore) {
        val observer = androidx.lifecycle.Observer<Long> { importRevision = it }
        calendarStore.changes.observeForever(observer)
        onDispose { calendarStore.changes.removeObserver(observer) }
    }
    val holidayRepository = remember(context) { HolidayRepository(context) }
    val timeZone = remember(refreshGeneration) {
        preferences.getTimeZoneId().takeIf(String::isNotBlank)?.let(TimeZone::getTimeZone)
            ?: TimeZone.getDefault()
    }
    var todayMillis by remember(timeZone) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timeZone) {
        while (true) {
            val now = System.currentTimeMillis()
            todayMillis = now
            val nextMidnight = Calendar.getInstance(timeZone).apply {
                timeInMillis = now
                add(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            kotlinx.coroutines.delay((nextMidnight - now + 250L).coerceAtLeast(1_000L))
        }
    }
    val today = remember(timeZone, todayMillis) {
        Calendar.getInstance(timeZone).apply { timeInMillis = todayMillis }
    }
    val todayKey = dayKey(
        today.get(Calendar.YEAR),
        today.get(Calendar.MONTH),
        today.get(Calendar.DAY_OF_MONTH),
    )
    var year by rememberSaveable { mutableIntStateOf(today.get(Calendar.YEAR)) }
    var month by rememberSaveable { mutableIntStateOf(today.get(Calendar.MONTH)) }
    var selectedKey by rememberSaveable {
        mutableStateOf(todayKey)
    }
    var previouslyObservedToday by rememberSaveable(timeZone.id) { mutableStateOf(todayKey) }
    LaunchedEffect(todayKey) {
        if (todayKey != previouslyObservedToday && selectedKey == previouslyObservedToday) {
            year = today.get(Calendar.YEAR)
            month = today.get(Calendar.MONTH)
            selectedKey = todayKey
        }
        previouslyObservedToday = todayKey
    }
    var scheduleRevision by rememberSaveable { mutableIntStateOf(0) }
    val theme = remember(preferences.getCalendarTheme(), refreshGeneration) {
        CalendarThemeCatalog.resolve(preferences.getCalendarTheme())
    }
    val typographyScope = remember(theme.id) { ClockPreferences.calendarScope(theme.id) }
    val typography = remember(context, preferences, typographyScope, refreshGeneration) {
        val family = preferences.getRenderFontFamily(typographyScope)
        val option = FontCatalog.optionFor(family)
        val weight = option.nearestWeight(preferences.getFontWeight(typographyScope))
        val emphasizedWeight = option.emphasizedWeight(weight)
        CalendarTypography(
            family = family,
            weight = weight,
            emphasizedWeight = emphasizedWeight,
            displayFamily = FontFamily(ClockTypefaceResolver.resolve(context, family, weight)),
            emphasizedDisplayFamily = FontFamily(
                ClockTypefaceResolver.resolve(context, family, emphasizedWeight),
            ),
            timeScale = preferences.getTimeFontScale(typographyScope),
            dateScale = preferences.getDateFontScale(typographyScope),
            supportingScale = preferences.getSupportingFontScale(typographyScope),
        )
    }
    val monthData = remember(year, month, refreshGeneration, todayKey) {
        CalendarMonth.create(
            year,
            month,
            timeZone,
            todayMillis,
            preferences.getCalendarWeekStart(),
        )
    }
    val weatherRepository = remember(context) { BackgroundRepository(context) }
    val weatherState = if (theme.showWeather) rememberWeatherState(
        weatherRepository,
        refreshGeneration,
        detailedOverride = if (theme.layout == CalendarLayout.DASHBOARD) true else null,
    ) else null
    // Keep the same state instance when todayMillis is refreshed on entry or at midnight.
    // The effect below must keep writing to the state observed by the dashboard clock.
    var clockTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockTick = System.currentTimeMillis()
            kotlinx.coroutines.delay(1_000L)
        }
    }
    val showChineseCalendar = preferences.isChineseCalendarEnabled()
    val cellCache = remember(holidayRepository, scheduleStore, refreshGeneration, scheduleRevision, showChineseCalendar, importRevision, timeZone) {
        CalendarCellCache { day ->
            val almanac = if (showChineseCalendar) LunarAlmanac.of(day.year, day.month, day.dayOfMonth) else null
            val date = String.format(
                Locale.US,
                "%04d-%02d-%02d",
                day.year,
                day.month + 1,
                day.dayOfMonth,
            )
            val imported = com.clockmods.calendar.imports.ImportedSchedules.on(context, calendarStore,
                day.year, day.month, day.dayOfMonth, timeZone)
            CalendarCellInfo(
                day = day,
                lunar = almanac?.shortLabel().orEmpty(),
                festivals = almanac?.festivals().orEmpty(),
                holiday = if (showChineseCalendar) holidayRepository.statusOn(date) else null,
                suitable = almanac?.suitable().orEmpty(),
                avoid = almanac?.avoid().orEmpty(),
                hasSchedule = imported.isNotEmpty() || scheduleStore.itemsFor(day.year, day.month, day.dayOfMonth).isNotEmpty(),
                eventLabels = if (calendarStore.showInDateCarousel()) com.clockmods.calendar.imports.ImportedSchedules.labels(imported) else emptyList(),
                importedSchedules = imported,
                showChineseCalendar = showChineseCalendar,
            )
        }
    }
    val cells = remember(monthData, cellCache) { cellCache.cells(monthData) }
    val selected = cells.firstOrNull {
        selectedKey == dayKey(it.day.year, it.day.month, it.day.dayOfMonth)
    } ?: cells.first { it.day.currentMonth }
    val weekStart = preferences.getCalendarWeekStart()
    // Capture values before launching prefetch; a worker must not read a changing UI cursor.
    val pageYear = year
    val pageMonth = month
    val pageTodayMillis = todayMillis
    val adjacentCells: (Int) -> List<CalendarCellInfo> = remember(
        year, month, selectedKey, theme.layout, timeZone, todayKey, weekStart, cellCache,
    ) { { direction ->
        val cursor = Calendar.getInstance(timeZone).apply {
            clear()
            if (theme.layout == CalendarLayout.AGENDA) {
                set(selected.day.year, selected.day.month, selected.day.dayOfMonth)
                add(Calendar.DAY_OF_MONTH, direction * 7)
            } else {
                set(pageYear, pageMonth, 1)
                add(Calendar.MONTH, direction)
            }
        }
        val page = if (theme.layout == CalendarLayout.AGENDA) {
            CalendarMonth.createWeek(cursor.get(Calendar.YEAR), cursor.get(Calendar.MONTH),
                cursor.get(Calendar.DAY_OF_MONTH), timeZone, pageTodayMillis,
                weekStart)
        } else {
            CalendarMonth.create(cursor.get(Calendar.YEAR), cursor.get(Calendar.MONTH), timeZone,
                pageTodayMillis, weekStart)
        }
        cellCache.cells(page)
    } }
    LaunchedEffect(adjacentCells) {
        withContext(Dispatchers.Default) {
            adjacentCells(-1)
            adjacentCells(1)
        }
    }
    var selectedSchedule by remember { mutableStateOf(emptyList<ScheduleItem>()) }
    var monthPickerVisible by rememberSaveable { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<ScheduleItem?>(null) }
    var editorVisible by rememberSaveable { mutableStateOf(false) }
    fun reloadSelectedSchedule() {
        selectedSchedule = com.clockmods.calendar.imports.ImportedSchedules.merge(scheduleStore.itemsFor(
            selected.day.year,
            selected.day.month,
            selected.day.dayOfMonth,
        ).toList(), selected.importedSchedules)
    }
    LaunchedEffect(selected.day.year, selected.day.month, selected.day.dayOfMonth, refreshGeneration, importRevision) {
        reloadSelectedSchedule()
    }
    val locale = LocaleManager.resolveLocale(context)
    val monthTitle = remember(year, month, locale, refreshGeneration) {
        val anchor = Calendar.getInstance(timeZone).apply { clear(); set(year, month, 1) }
        com.clockmods.ui.DateFormatter.format(
            when (preferences.getClockLanguage()) { "en" -> "MMMM yyyy"; "ko" -> "yyyy년 M월"; else -> "yyyy年M月" }, anchor,
            LocaleManager.dateLang(preferences.getClockLanguage()))
    }

    fun moveMonth(offset: Int) {
        val cursor = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, month, 1)
            add(Calendar.MONTH, offset)
        }
        val newYear = cursor.get(Calendar.YEAR)
        val newMonth = cursor.get(Calendar.MONTH)
        year = newYear
        month = newMonth
        selectedKey = dayKey(newYear, newMonth, selected.day.dayOfMonth.coerceAtMost(cursor.getActualMaximum(Calendar.DAY_OF_MONTH)))
    }
    val weekdays = stringArrayResource(R.array.calendar_weekday_names).toList().let { values ->
        if (preferences.getCalendarWeekStart() == Calendar.MONDAY) values.drop(1) + values.first()
        else values
    }

    fun goToday() {
        year = today.get(Calendar.YEAR)
        month = today.get(Calendar.MONTH)
        selectedKey = todayKey
    }
    fun selectDay(cell: CalendarCellInfo) {
        val key = dayKey(cell.day.year, cell.day.month, cell.day.dayOfMonth)
        selectedKey = key
        year = cell.day.year
        month = cell.day.month
    }
    fun movePage(offset: Int) {
        if (theme.layout != CalendarLayout.AGENDA) { moveMonth(offset); return }
        val cursor = Calendar.getInstance(timeZone).apply {
            clear()
            set(selected.day.year, selected.day.month, selected.day.dayOfMonth)
            add(Calendar.DAY_OF_MONTH, offset * 7)
        }
        year = cursor.get(Calendar.YEAR)
        month = cursor.get(Calendar.MONTH)
        selectedKey = dayKey(year, month, cursor.get(Calendar.DAY_OF_MONTH))
    }
    CalendarMotionProvider(preferences.getCalendarMarquee(theme.id)) {
        UltimateCalendarLayout(
            modifier = modifier.pointerInput(Unit) {
                detectTapGestures(onTap = { onToggleChrome() })
            }, theme = theme, typography = typography,
            preferences = preferences, cells = cells, selected = selected,
            adjacentCells = adjacentCells,
            weekdays = weekdays, monthTitle = monthTitle, timeZone = timeZone,
            clockTick = { clockTick }, weatherState = weatherState,
            refreshGeneration = refreshGeneration, scheduleItems = selectedSchedule,
            immersive = immersive,
            onPrevious = { movePage(-1) }, onNext = { movePage(1) },
            onToday = ::goToday, onSelect = ::selectDay,
            onMonthPicker = { monthPickerVisible = true },
            onAddSchedule = { editingItem = null; editorVisible = true },
            onEditSchedule = { editingItem = it; editorVisible = true },
        )
    }
    if (monthPickerVisible) {
        CalendarMonthPicker(year, month, onDismiss = { monthPickerVisible = false }) { y, m ->
            year = y
            month = m
            selectedKey = dayKey(y, m, 1)
            monthPickerVisible = false
        }
    }
    if (editorVisible && editingItem?.importSource?.isNotEmpty() == true) {
        AlertDialog(onDismissRequest = { editorVisible = false },
            title = { Text(editingItem!!.title) },
            text = { Text(editingItem!!.details, Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { editorVisible = false }) { Text(stringResource(android.R.string.ok)) } })
    } else if (editorVisible) {
        ScheduleEditorDialog(
            existing = editingItem,
            use24Hour = preferences.isUse24Hour(),
            onDismiss = { editorVisible = false },
            onDelete = { item ->
                scheduleStore.remove(selected.day.year, selected.day.month, selected.day.dayOfMonth, item.id)
                scheduleRevision++
                editorVisible = false
                reloadSelectedSchedule()
            },
            onSave = { item, title, hour, minute ->
                scheduleStore.save(
                    selected.day.year,
                    selected.day.month,
                    selected.day.dayOfMonth,
                    item?.id,
                    title,
                    hour,
                    minute,
                ).also { saved ->
                    if (saved) {
                        scheduleRevision++
                        editorVisible = false
                        reloadSelectedSchedule()
                    }
                }
            },
        )
    }
}

/**
 * The lunar line under a day number. When the day carries a solar term or festival the label
 * rolls vertically between the lunar day and that festival, matching the reference 宣纸 card;
 * a plain lunar day stays still.
 *
 * <p>Faithful port of the Java `CalendarLabelCarouselView`: the motion is a pure upward slide
 * of one line height (never a horizontal shift), driven by the shared [CalendarCarouselTimeline].
 * That clock holds every cell of the grid until its slowest label has finished scrolling, so the
 * whole grid turns over together. A label scrolls horizontally when its measured width overflows;
 * fitting labels stay centred.</p>
 */
@Composable
internal fun LunarCarouselText(
    labels: List<String>,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    val distinct = remember(labels) { labels.distinct().filter { it.isNotEmpty() } }
    if (distinct.isEmpty()) return
    val density = LocalDensity.current
    val lineHeight = with(density) {
        val fontSizePx = style.fontSize.toPx()
        val multiplier = if (style.lineHeight.isSpecified && style.lineHeight.value > 0f) {
            style.lineHeight.toPx() / fontSizePx
        } else {
            1.2f
        }
        (fontSizePx * multiplier).coerceAtLeast(1f)
    }
    val lineStyle = style.copy(lineHeight = with(density) { lineHeight.toSp() })
    val lineModifier = modifier.height(with(density) { lineHeight.toDp() }).clipToBounds()
    if (distinct.size == 1) {
        Box(lineModifier, contentAlignment = Alignment.Center) {
            LunarCarouselLine(distinct.single(), color, lineStyle)
        }
        return
    }
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val marquee = LocalCalendarMarquee.current
    var width by remember { mutableIntStateOf(0) }
    val holds = remember(distinct, style, measure, width, marquee, density) {
        distinct.map { label ->
            val pixels = measure.measure(label, style = style, softWrap = false, maxLines = 1).size.width
            marquee.holdMillis((pixels - width).coerceAtLeast(0).toFloat(), density.density)
        }
    }
    val timeline = calendarCarouselTimeline()
    val cellKey = remember { Any() }
    DisposableEffect(timeline, cellKey, holds) {
        timeline.join(cellKey, holds)
        onDispose { timeline.leave(cellKey) }
    }
    val index = timeline.round % distinct.size
    val progress = remember(distinct) { Animatable(0f) }
    var shown by remember(distinct) { mutableIntStateOf(index) }
    var transitioning by remember(distinct) { mutableStateOf(false) }
    LaunchedEffect(index, distinct) {
        if (index == shown) return@LaunchedEffect
        transitioning = true
        progress.snapTo(0f)
        progress.animateTo(1f, tween(CalendarCarouselTimeline.TRANSITION_MS.toInt(), easing = LinearEasing))
        shown = index
        progress.snapTo(0f)
        transitioning = false
    }
    // Static and cycling labels must share the same line box and baseline.
    Box(
        lineModifier.onSizeChanged { width = it.width },
        contentAlignment = Alignment.Center,
    ) {
        LunarCarouselLine(
            distinct[shown],
            color,
            lineStyle,
            Modifier.graphicsLayer { translationY = -progress.value * lineHeight },
        )
        if (transitioning) {
            LunarCarouselLine(
                distinct[index],
                color,
                lineStyle,
                Modifier.graphicsLayer { translationY = (1f - progress.value) * lineHeight },
            )
        }
    }
}

/** One line of a [LunarCarouselText]: centred when short, marquee-scrolled when long. */
@Composable
private fun LunarCarouselLine(
    text: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
) {
    MarqueeText(text, color, style, modifier = modifier.fillMaxWidth(), centerWhenFits = true, singlePass = true)
}

/**
 * A minimal single-line horizontal marquee with no external dependency.  When the text fits it
 * sits still; overflow follows the Ultimate belt, pausing one second after each lap.
 */
@Composable
internal fun MarqueeText(
    text: String,
    color: Color,
    style: TextStyle,
    modifier: Modifier = Modifier,
    centerWhenFits: Boolean = false,
    singlePass: Boolean = false,
) {
    val density = LocalDensity.current
    val marquee = LocalCalendarMarquee.current
    val active = LocalCalendarMotionActive.current
    var containerWidth by remember { mutableIntStateOf(0) }
    var textWidth by remember(text, style) { mutableIntStateOf(0) }
    val overflow = textWidth > containerWidth && containerWidth > 0
    val textSizePx = with(density) { style.fontSize.toPx() }
    val distance = marquee.loopDistance(textWidth.toFloat(), textSizePx, density.density)
    val gapPx = distance - textWidth
    val travel = (textWidth - containerWidth).coerceAtLeast(0).toFloat()
    val position = remember(text, style, containerWidth) { Animatable(0f) }
    var elapsed by remember(text, style, containerWidth) { mutableLongStateOf(0L) }
    LaunchedEffect(text, style, containerWidth, textWidth, overflow, density, marquee, active, singlePass) {
        elapsed = 0L
        if (singlePass) {
            position.snapTo(0f)
            if (overflow && active) {
                delay(marquee.pauseMillis)
                position.animateTo(travel, tween(marquee.scrollMillis(travel, density.density).toInt(), easing = LinearEasing))
            }
            return@LaunchedEffect
        }
        if (!overflow || !active) return@LaunchedEffect
        val start = android.os.SystemClock.uptimeMillis()
        while (true) {
            val wait = marquee.loopFrameDelay(elapsed, distance, density.density)
            if (wait > 16L) delay(wait) else withFrameNanos { }
            elapsed = android.os.SystemClock.uptimeMillis() - start
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            .clipToBounds()
            .onSizeChanged { containerWidth = it.width },
        contentAlignment = if (centerWhenFits && !overflow) Alignment.Center else Alignment.CenterStart,
    ) {
        Row(Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true).graphicsLayer {
            translationX = if (singlePass) -position.value
                else -marquee.loopOffset(elapsed, distance, density.density)
        }) {
            Text(
                text,
                color = color,
                maxLines = 1,
                softWrap = false,
                style = style,
                modifier = Modifier.onSizeChanged { textWidth = it.width },
            )
            if (overflow && !singlePass) {
                Text(
                    text,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                    style = style,
                    modifier = Modifier.padding(start = with(density) { gapPx.toDp() }),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleEditorDialog(
    existing: ScheduleItem?,
    use24Hour: Boolean,
    onDismiss: () -> Unit,
    onDelete: (ScheduleItem) -> Unit,
    onSave: (ScheduleItem?, String, Int, Int) -> Boolean,
) {
    var title by rememberSaveable(existing?.id) { mutableStateOf(existing?.title.orEmpty()) }
    var hasTime by rememberSaveable(existing?.id) { mutableStateOf(existing?.hasTime() == true) }
    var selectedHour by rememberSaveable(existing?.id) { mutableIntStateOf(existing?.hour?.takeIf { it >= 0 } ?: 9) }
    var selectedMinute by rememberSaveable(existing?.id) { mutableIntStateOf(existing?.minute?.takeIf { it >= 0 } ?: 0) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var attemptedEmpty by rememberSaveable(existing?.id) { mutableStateOf(false) }
    var saveRejected by rememberSaveable(existing?.id) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (existing == null) R.string.ultimate_schedule_dialog_add else R.string.ultimate_schedule_dialog_edit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it.take(200)
                        attemptedEmpty = false
                        saveRejected = false
                    },
                    label = { Text(stringResource(R.string.ultimate_schedule_dialog_title_hint)) },
                    singleLine = true,
                    isError = attemptedEmpty,
                )
                if (saveRejected) {
                    Text(
                        pluralStringResource(
                            R.plurals.ultimate_schedule_limit_reached,
                            ScheduleStore.MAX_ITEMS_PER_DAY, ScheduleStore.MAX_ITEMS_PER_DAY,
                        ),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                TextButton(onClick = { showTimePicker = true }) {
                    val locale = LocalConfiguration.current.locales[0]
                    com.clockmods.ui.compose.TimeText(
                        if (hasTime) {
                            String.format(locale, "%02d:%02d", selectedHour, selectedMinute)
                        } else {
                            stringResource(R.string.ultimate_schedule_all_day)
                        },
                    )
                }
                if (hasTime) {
                    TextButton(onClick = { hasTime = false }) { Text(stringResource(R.string.ultimate_schedule_dialog_time)) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (title.trim().isBlank()) attemptedEmpty = true
                else {
                    saveRejected = !onSave(
                        existing,
                        title.trim(),
                        if (hasTime) selectedHour else ScheduleItem.TIME_NONE,
                        if (hasTime) selectedMinute else ScheduleItem.TIME_NONE,
                    )
                }
            }) { Text(stringResource(R.string.ultimate_schedule_save)) }
        },
        dismissButton = {
            Row {
                if (existing != null) {
                    TextButton(onClick = { onDelete(existing) }) {
                        Icon(Icons.Default.Delete, contentDescription = null)
                        Text(stringResource(R.string.ultimate_schedule_dialog_delete))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.ultimate_cancel)) }
            }
        },
    )
    if (showTimePicker) {
        val state = rememberTimePickerState(initialHour = selectedHour, initialMinute = selectedMinute, is24Hour = use24Hour)
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text(stringResource(R.string.ultimate_schedule_dialog_time)) },
            text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state) } },
            confirmButton = {
                TextButton(onClick = {
                    selectedHour = state.hour
                    selectedMinute = state.minute
                    hasTime = true
                    showTimePicker = false
                }) { Text(stringResource(R.string.ultimate_apply)) }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text(stringResource(R.string.ultimate_cancel)) } },
        )
    }
}
