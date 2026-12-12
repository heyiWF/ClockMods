package com.clockmods.ultimate.compose

import android.content.SharedPreferences
import android.content.res.Configuration
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.clockmods.R
import com.clockmods.pro.timer.CountdownKeypad
import com.clockmods.pro.timer.CountdownTimers
import com.clockmods.ultimate.navigation.PredictiveAlertDialog
import kotlinx.coroutines.delay

private val countdownPresetMinutes = listOf(5, 10, 15, 20, 30, 60)

@Composable
internal fun CountdownScreen(modifier: Modifier) {
    val context = LocalContext.current
    val store = remember(context) { CountdownTimers(context) }
    var timers by remember(store) { mutableStateOf(store.all().toList()) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    val list = rememberLazyListState()
    DisposableEffect(store) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == null || key.startsWith("countdown")) {
                timers = store.all().toList()
                now = System.currentTimeMillis()
            }
        }
        store.preferences.registerOnSharedPreferenceChangeListener(listener)
        timers = store.all().toList()
        onDispose { store.preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(store, timers, lifecycle) {
        if (timers.any { it.running }) lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                timers.filter { it.running && it.deadline <= now }.forEach { store.complete(it.id) }
                delay(250)
            }
        }
    }
    fun start(duration: Long, label: String) {
        store.startNew(duration, label)
        list.requestScrollToItem(0)
    }

    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 680.dp).fillMaxSize().padding(horizontal = 16.dp)) {
            val empty = timers.isEmpty()
            val expansion = animateFloatAsState(if (empty) 1f else 0f, tween(300), label = "preset position")
            AnimatedContent(empty, label = "preset layout",
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).layout { measurable, constraints ->
                    val header = measurable.measure(constraints.copy(minHeight = 0))
                    val top = ((constraints.maxHeight - header.height) * expansion.value / 2).roundToInt()
                    layout(header.width, header.height + top) { header.placeRelative(0, top) }
                }) { expanded ->
                CountdownPresets(expanded, onPreset = { start(it * 60_000L, "") }, onCustom = { adding = true })
            }
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(top = 6.dp, bottom = 12.dp)) {
                items(timers, key = { it.id }) { timer ->
                    CountdownCard(timer, timer.remainingAt(now), store, Modifier.animateItem(), onRename = { renaming = timer.id })
                }
            }
        }
    }
    if (adding) CountdownInput(onDismiss = { adding = false }, onStart = { duration, label ->
        start(duration, label)
        adding = false
    })
    timers.find { it.id == renaming }?.let { timer ->
        var label by rememberSaveable(timer.id) { mutableStateOf(timer.label) }
        PredictiveAlertDialog(onDismissRequest = { renaming = null }, title = { Text(stringResource(R.string.countdown_label)) },
            text = { OutlinedTextField(label, { label = it }, singleLine = true, label = { Text(stringResource(R.string.countdown_label)) }) },
            confirmButton = { TextButton(onClick = { store.rename(timer.id, label); renaming = null }) { Text(stringResource(R.string.apply)) } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text(stringResource(R.string.cancel)) } })
    }
}

@Composable
private fun CountdownPresets(expanded: Boolean, onPreset: (Int) -> Unit, onCustom: () -> Unit) {
    if (expanded) {
        BoxWithConstraints(contentAlignment = Alignment.Center) {
            val columns = if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) 3 else 2
            val rows = remember(columns) { countdownPresetMinutes.chunked(columns) }
            val gap = ((maxHeight - 48.dp * (rows.size + 1)) / rows.size).coerceIn(0.dp, 12.dp)
            val diameter = minOf(96.dp, (maxWidth - gap * (columns - 1)) / columns,
                (maxHeight - gap * rows.size) / (rows.size + 1)).coerceAtLeast(48.dp)
            val density = LocalDensity.current
            val numberSize = with(density) { (diameter * .44f).toSp().value }
                .coerceAtMost(MaterialTheme.typography.headlineLarge.fontSize.value).sp
            val unitSize = with(density) { (diameter * .21f).toSp().value }
                .coerceAtMost(MaterialTheme.typography.bodyMedium.fontSize.value).sp
            val unit = stringResource(R.string.timer_minutes_unit)
            val locale = LocalConfiguration.current.locales[0]
            val numbers = remember(locale) { java.text.NumberFormat.getIntegerInstance(locale) }
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(gap)) {
                for (row in rows) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        for (minutes in row) {
                            val description = stringResource(R.string.timer_minutes, minutes)
                            FilledTonalButton(onClick = { onPreset(minutes) }, shape = CircleShape,
                                modifier = Modifier.size(diameter).semantics { contentDescription = description },
                                contentPadding = PaddingValues(0.dp)) {
                                Column(Modifier.clearAndSetSemantics { },
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(numbers.format(minutes), style = MaterialTheme.typography.headlineLarge,
                                        fontSize = numberSize, lineHeight = numberSize * 1.1f, maxLines = 1)
                                    Text(unit, style = MaterialTheme.typography.bodyMedium,
                                        fontSize = unitSize, lineHeight = unitSize * 1.2f, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Button(onClick = onCustom, shape = CircleShape,
                    modifier = Modifier.size(width = diameter * columns + gap * (columns - 1), height = diameter),
                    contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Icon(Icons.Default.Add, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.timer_custom), maxLines = 2)
                }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                countdownPresetMinutes.forEach { minutes ->
                    AssistChip(onClick = { onPreset(minutes) },
                        label = { Text(stringResource(R.string.timer_minutes, minutes)) })
                }
            }
            Button(onClick = onCustom) {
                Icon(Icons.Default.Add, null)
                Text(stringResource(R.string.timer_custom))
            }
        }
    }
}

@Composable
private fun CountdownCard(timer: CountdownTimers.Timer, remaining: Long, store: CountdownTimers, modifier: Modifier, onRename: () -> Unit) {
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f).heightIn(min = 48.dp).clickable(onClickLabel = stringResource(R.string.countdown_label), onClick = onRename),
                    contentAlignment = Alignment.CenterStart) {
                    Text(timer.name(LocalContext.current), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.titleMedium)
                }
                IconButton(onClick = { store.remove(timer.id) }) { Icon(Icons.Default.Close, stringResource(R.string.countdown_delete)) }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().height(60.dp), contentAlignment = Alignment.Center) {
                val time = CountdownTimers.time(remaining)
                val size = (maxWidth.value / (time.length * .62f) / LocalDensity.current.fontScale).coerceIn(12f, 52f / LocalDensity.current.fontScale)
                RollingTime(time, size)
            }
            Row(Modifier.align(Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { store.reset(timer.id) }) { Icon(Icons.Default.RestartAlt, stringResource(R.string.timer_reset)) }
                Spacer(Modifier.width(12.dp))
                Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                    CountdownRing(remaining, timer.duration, timer.running)
                    FilledIconButton(onClick = { store.toggle(timer.id) }, modifier = Modifier.size(56.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = if (timer.running) Color(0xFFF4C95D) else MaterialTheme.colorScheme.primary,
                            contentColor = if (timer.running) Color(0xFF302500) else MaterialTheme.colorScheme.onPrimary)) {
                        Crossfade(timer.running, label = "countdown control") { running ->
                            Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow,
                                stringResource(if (running) R.string.timer_pause else R.string.timer_start))
                        }
                    }
                }
                androidx.compose.animation.AnimatedVisibility(timer.running,
                    enter = fadeIn() + expandHorizontally(expandFrom = Alignment.Start),
                    exit = fadeOut() + shrinkHorizontally(shrinkTowards = Alignment.Start)) {
                    FilledTonalButton(onClick = { store.addMinute(timer.id) }, enabled = timer.running,
                        modifier = Modifier.padding(start = 12.dp), contentPadding = PaddingValues(horizontal = 10.dp)) {
                        Text(stringResource(R.string.countdown_minute), maxLines = 1)
                    }
                }
            }
        }
    }
}

/**
 * Samples the remaining time once per displayed second and lets the progress spring ease to it
 * instead of stepping. Pausing samples the exact remainder for the same eased settle.
 */
@Composable
private fun CountdownRing(remaining: Long, duration: Long, running: Boolean) {
    val total = duration.coerceAtLeast(1)
    val seconds = (remaining + 999) / 1000
    // Only take a new sample when the displayed second, the run state or the duration changes.
    val sampled = remember(seconds, running, duration) { remaining }
    val target = (sampled.toFloat() / total).coerceIn(0f, 1f)
    val progress by animateFloatAsState(targetValue = target,
        animationSpec = ProgressIndicatorDefaults.ProgressAnimationSpec,
        label = "countdown progress")
    CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(72.dp),
        strokeWidth = 4.dp)
}

@Composable
private fun CountdownInput(onDismiss: () -> Unit, onStart: (Long, String) -> Unit) {
    var digits by rememberSaveable { mutableStateOf("") }
    var label by rememberSaveable { mutableStateOf("") }
    val colors = MaterialTheme.colorScheme
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    PredictiveAlertDialog(onDismissRequest = onDismiss,
        title = if (landscape) null else {{ Text(stringResource(R.string.countdown_new)) }},
        properties = DialogProperties(usePlatformDefaultWidth = !landscape),
        modifier = if (landscape) Modifier.padding(horizontal = 24.dp).widthIn(max = 520.dp).fillMaxWidth()
            else Modifier,
        text = {
            BoxWithConstraints(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                val keypadWidth = if (landscape) (maxWidth / 2).coerceAtMost(196.dp) else maxWidth
                val keypad: @Composable () -> Unit = {
                    AndroidView(modifier = Modifier.width(keypadWidth),
                        factory = { context ->
                            CountdownKeypad(context, digits, colors.surfaceContainerHighest.toArgb(),
                                colors.onSurface.toArgb()) { digits = it }
                        })
                }
                if (landscape) {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        CountdownFields(digits, label, { label = it }, Modifier.weight(1f), showTitle = true)
                        keypad()
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CountdownFields(digits, label, { label = it }, Modifier.fillMaxWidth(), showTitle = false)
                        Spacer(Modifier.height(16.dp))
                        keypad()
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = CountdownTimers.keypadMillis(digits) > 0, onClick = { onStart(CountdownTimers.keypadMillis(digits), label) }) {
                Text(stringResource(R.string.timer_start))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}

@Composable
private fun CountdownFields(digits: String, label: String, onLabelChange: (String) -> Unit,
                            modifier: Modifier, showTitle: Boolean) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        if (showTitle) {
            Text(stringResource(R.string.countdown_new), Modifier.align(Alignment.Start)
                .semantics { heading() }, style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(16.dp))
        }
        val six = digits.padStart(6, '0')
        Box(Modifier.fillMaxWidth().heightIn(min = 60.dp), contentAlignment = Alignment.Center) {
            Text(six.chunked(2).joinToString(":"), maxLines = 1,
                style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(label, onLabelChange, Modifier.fillMaxWidth(), singleLine = true,
            label = { Text(stringResource(R.string.countdown_label)) })
    }
}
