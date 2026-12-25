package com.clockmods.ultimate.compose

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.clockmods.ui.compose.TimeText

@Composable
internal fun StopwatchFace(time: String, width: Dp) {
    val prefix = time.dropLast("00:00.00".length)
    // Animate the space for the hours, keeping live hundredths outside the transition.
    val columns by animateFloatAsState(time.length.toFloat(), tween(360), label = "stopwatch width")
    val size = (width.value / (columns * .59f) / LocalDensity.current.fontScale).coerceAtMost(96f).sp
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { text = AnnotatedString(time) },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = prefix.isNotEmpty(),
            enter = expandHorizontally(tween(360), expandFrom = Alignment.End) + fadeIn(tween(300)),
            exit = ExitTransition.None,
        ) {
            TimeText(prefix, fontSize = size, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        TimeText(time.removePrefix(prefix), fontSize = size, fontWeight = FontWeight.SemiBold,
            fractionFontWeight = FontWeight.Normal, maxLines = 1)
    }
}
