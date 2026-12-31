package com.supertaku.gamachan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.TextUnit
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.flow.first

// Fast at first, then slowly onto the exact amount.
internal val CountEasing = Easing { 1f - (1f - it).pow(4) }

/** An amount part of the way from [from] to [to]. In whole centavos, and exactly [to] at the end. */
internal fun counted(from: Long, to: Long, progress: Float): Long =
    if (progress >= 1f) to else from + ((to - from) * progress.toDouble()).roundToLong()

/** Counts in whole pesos on the way to a whole amount, so that no centavos flicker past. */
private fun steady(shown: Long, to: Long): Long = if (to % 100 == 0L) shown - shown % 100 else shown

/** Where the letters of Figtree stand in a line of their own height. */
private const val ASCENT = 0.95f
private const val DESCENT = 0.25f

/**
 * Gives one line of large text exactly [line] times its size, with the letters in the middle. The peso sign comes
 * from the phone's own font, which would otherwise make the line higher on one phone than on another.
 */
fun Modifier.oneLine(size: TextUnit, line: Float = 1.12f): Modifier = layout { measurable, constraints ->
    val text = measurable.measure(constraints)
    val em = size.toPx()
    val stands = text[FirstBaseline]
    if (stands == AlignmentLine.Unspecified || stands != text[LastBaseline]) {
        return@layout layout(text.width, text.height) { text.place(0, 0) }
    }
    val baseline = (((line - ASCENT - DESCENT) / 2 + ASCENT) * em).roundToInt()
    layout(text.width, (line * em).roundToInt(), mapOf(FirstBaseline to baseline, LastBaseline to baseline)) {
        text.place(0, baseline - stands)
    }
}

/** Counts up when its screen is opened, and from the old amount to the new one when it changes. */
@Composable
fun CountingAmount(centavos: Long, style: TextStyle, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val entering = LocalEntrance.current && motion
    var from by remember { mutableLongStateOf(if (entering) 0L else centavos) }
    var to by remember { mutableLongStateOf(centavos) }
    val progress = remember { Animatable(if (entering) 0f else 1f) }

    val held by rememberUpdatedState(LocalHold.current)
    LaunchedEffect(centavos) {
        if (centavos != to) {
            snapshotFlow { held }.first { !it }
            from = counted(from, to, progress.value)
            to = centavos
            progress.snapTo(0f)
        }
        if (progress.value < 1f) progress.animateTo(1f, tween(if (from == 0L) 1_000 else 700, easing = CountEasing))
    }

    // A screen reader is told the amount itself, never one on the way to it.
    val exact = formatPesos(centavos)
    Text(
        if (motion) formatPesos(steady(counted(from, to, progress.value), to)) else exact,
        style = style,
        modifier = modifier.semantics { contentDescription = exact },
    )
}
