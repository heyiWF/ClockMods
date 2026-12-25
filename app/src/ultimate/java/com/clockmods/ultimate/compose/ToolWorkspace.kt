package com.clockmods.ultimate.compose

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.clockmods.R
import com.clockmods.ui.compose.TimeColon
import com.clockmods.ui.compose.TimeText

/** Width and height constraints, rather than physical pixels, decide the two-pane layout. */
@Composable
internal fun ToolWorkspace(
    modifier: Modifier,
    time: String,
    phase: String? = null,
    detailsVisible: Boolean? = null,
    rollDigits: Boolean = false,
    details: @Composable () -> Unit,
    actions: @Composable () -> Unit,
) {
    BoxWithConstraints(modifier.fillMaxSize().padding(24.dp)) {
        val wide = maxWidth >= 472.dp && maxWidth > maxHeight
        val paneSpacing = 24.dp
        val face: @Composable (Modifier) -> Unit = { faceModifier ->
            Column(faceModifier) {
                if (phase != null) Text(phase, color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
                BoxWithConstraints(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                    val size = (maxWidth.value / (time.length * .59f) / LocalDensity.current.fontScale)
                        .coerceAtMost(96f).coerceAtLeast(24f)
                    if (rollDigits) RollingTime(time, size) else
                        TimeText(time, Modifier.fillMaxWidth(), fontSize = size.sp,
                            fontWeight = FontWeight.Light, maxLines = 1, textAlign = TextAlign.Center)
                }
            }
        }
        val panel: @Composable (Modifier) -> Unit = { panelModifier ->
            Column(panelModifier, verticalArrangement = if (wide) Arrangement.Center else Arrangement.Top) {
                if (detailsVisible == null) {
                    details()
                } else {
                    // Let the list claim space as it expands so the controls move with it.
                    AnimatedVisibility(
                        visible = detailsVisible,
                        modifier = Modifier.weight(1f, fill = false),
                        enter = expandVertically(tween(320), expandFrom = Alignment.Top) + fadeIn(tween(220)),
                        exit = shrinkVertically(tween(320), shrinkTowards = Alignment.Top) + fadeOut(tween(180)),
                    ) {
                        details()
                    }
                }
                actions()
            }
        }
        if (wide) {
            Row(Modifier.widthIn(max = 1100.dp).fillMaxSize().align(Alignment.Center), horizontalArrangement = Arrangement.spacedBy(paneSpacing)) {
                face(Modifier.weight(1f).fillMaxHeight())
                panel(Modifier.weight(1f).fillMaxHeight())
            }
        } else {
            val panelModifier = if (detailsVisible == null) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.fillMaxWidth().heightIn(max = ((maxHeight - paneSpacing) / 2).coerceAtLeast(0.dp))
            }
            Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(paneSpacing)) {
                face(Modifier.weight(1f).fillMaxWidth())
                panel(panelModifier)
            }
        }
    }
}

@Composable
internal fun ToolActions(running: Boolean, enabled: Boolean = true, showSecondary: Boolean = true,
    onToggle: () -> Unit, onReset: () -> Unit, extra: ImageVector? = null,
    extraLabel: String = "", onExtra: () -> Unit = {},
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 20.dp else 36.dp, tween(if (pressed) 150 else 220), label = "button shape")
    val background by animateColorAsState(if (running) Color(0xFFF4C95D) else MaterialTheme.colorScheme.primary, tween(240), label = "running color")
    val foreground by animateColorAsState(if (running) Color(0xFF302500) else MaterialTheme.colorScheme.onPrimary, tween(240), label = "running text")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(showSecondary, enter = expandHorizontally(tween(300)) + fadeIn(tween(200)), exit = shrinkHorizontally(tween(240)) + fadeOut(tween(180))) {
            ToolIconButton(Icons.Default.RestartAlt, stringResource(R.string.timer_reset), onReset)
        }
        Button(onClick = onToggle, enabled = enabled,
            modifier = Modifier.weight(1f).heightIn(min = 72.dp), contentPadding = PaddingValues(12.dp),
            interactionSource = interaction, shape = RoundedCornerShape(corner),
            colors = ButtonDefaults.buttonColors(containerColor = background, contentColor = foreground)) {
            Icon(if (running) Icons.Default.Pause else Icons.Default.PlayArrow, null, Modifier.size(28.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (running) R.string.timer_pause else R.string.timer_start),
                style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
        if (extra != null) AnimatedVisibility(showSecondary,
            enter = expandHorizontally(tween(300)) + fadeIn(tween(200)), exit = shrinkHorizontally(tween(240)) + fadeOut(tween(180))) {
            ToolIconButton(extra, extraLabel, onExtra)
        }
    }
}

@Composable
private fun ToolIconButton(icon: ImageVector, label: String, action: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) 20.dp else 36.dp, tween(180), label = "secondary shape")
    FilledTonalIconButton(action, Modifier.size(width = 64.dp, height = 72.dp),
        shape = RoundedCornerShape(corner), interactionSource = interaction) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(28.dp))
    }
}

@Composable
internal fun StopwatchLaps(
    laps: List<Long>,
    listState: LazyListState,
    animatePlacement: Boolean,
    modifier: Modifier = Modifier,
) {
    val splits = remember(laps) { StopwatchSplits(laps) }
    val light = MaterialTheme.colorScheme.surface.luminance() > 0.5f
    val fastest = if (light) Color(0xFF137333) else Color(0xFF65DC91)
    val slowest = if (light) Color(0xFFC5221F) else Color(0xFFFF8078)
    Column(modifier.padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            Text(stringResource(R.string.stopwatch_lap), Modifier.width(48.dp), style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.stopwatch_split), Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelMedium)
            Text(stringResource(R.string.stopwatch_total), Modifier.weight(1f), textAlign = TextAlign.End,
                style = MaterialTheme.typography.labelMedium)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        LazyColumn(Modifier.fillMaxWidth().weight(1f), state = listState) {
            itemsIndexed(laps, key = { index, _ -> laps.size - index }) { index, lap ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).animateItem(
                    fadeInSpec = if (animatePlacement) tween(140) else null,
                    placementSpec = if (animatePlacement) tween(200) else snap(),
                    fadeOutSpec = null,
                ),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text((laps.size - index).toString(), Modifier.width(48.dp), style = MaterialTheme.typography.bodyMedium)
                    val splitColor = when (splits.highlightAt(index)) {
                        StopwatchSplits.Highlight.FASTEST -> fastest
                        StopwatchSplits.Highlight.SLOWEST -> slowest
                        StopwatchSplits.Highlight.NONE -> Color.Unspecified
                    }
                    TimeText(formatStopwatch(splits.millisAt(index)), Modifier.weight(1f),
                        color = splitColor, textAlign = TextAlign.End, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    TimeText(formatStopwatch(lap), Modifier.weight(1f), textAlign = TextAlign.End,
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
            }
        }
    }
}

@Composable
internal fun RollingTime(time: String, size: Float) {
    Row(Modifier.semantics(mergeDescendants = true) { contentDescription = time },
        verticalAlignment = Alignment.CenterVertically) {
        time.forEach { character ->
            if (character.isDigit()) AnimatedContent(character,
                modifier = Modifier.clipToBounds().clearAndSetSemantics {},
                transitionSpec = {
                    (slideInVertically(tween(240)) { it } + fadeIn(tween(160))) togetherWith
                        (slideOutVertically(tween(240)) { -it } + fadeOut(tween(160)))
                }, label = "timer digit") { digit ->
                TimeText(digit.toString(), fontSize = size.sp, fontWeight = FontWeight.Light, maxLines = 1)
            } else if (character == ':') {
                TimeColon(Modifier.clearAndSetSemantics {}, size.sp, FontWeight.Light)
            } else TimeText(character.toString(), Modifier.clearAndSetSemantics {},
                fontSize = size.sp, fontWeight = FontWeight.Light, maxLines = 1)
        }
    }
}
