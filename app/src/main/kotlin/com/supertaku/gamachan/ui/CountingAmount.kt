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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlin.math.pow
import kotlin.math.roundToLong

// Fast at first, then slowly onto the exact amount.
private val CountEasing = Easing { 1f - (1f - it).pow(4) }

/** An amount part of the way from [from] to [to]. In whole centavos, and exactly [to] at the end. */
internal fun counted(from: Long, to: Long, progress: Float): Long =
    if (progress >= 1f) to else from + ((to - from) * progress.toDouble()).roundToLong()

/** Counts up when its screen is opened, and from the old amount to the new one when it changes. */
@Composable
fun CountingAmount(centavos: Long, style: TextStyle, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    val entering = LocalEntrance.current && motion
    var from by remember { mutableLongStateOf(if (entering) 0L else centavos) }
    var to by remember { mutableLongStateOf(centavos) }
    val progress = remember { Animatable(if (entering) 0f else 1f) }

    LaunchedEffect(centavos) {
        if (centavos != to) {
            from = counted(from, to, progress.value)
            to = centavos
            progress.snapTo(0f)
        }
        if (progress.value < 1f) progress.animateTo(1f, tween(if (from == 0L) 1_000 else 700, easing = CountEasing))
    }

    // A screen reader is told the amount itself, never one on the way to it.
    val exact = formatPesos(centavos)
    Text(
        if (motion) formatPesos(counted(from, to, progress.value)) else exact,
        style = style,
        modifier = modifier.semantics { contentDescription = exact },
    )
}
