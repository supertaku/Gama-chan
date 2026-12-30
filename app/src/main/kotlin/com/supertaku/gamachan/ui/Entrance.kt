package com.supertaku.gamachan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.PopEasing
import com.supertaku.gamachan.ui.theme.SettleEasing

/**
 * True only for the first frame of a screen just opened. What is first shown then makes an entrance; a row
 * scrolled to later, or a tab seen again after closing a form, is simply there.
 */
val LocalEntrance = compositionLocalOf { false }

/** Later cards do not wait longer than this many turns. */
private const val LAST_TURN = 6

/** Rises into place when a screen is opened, one [turn] after another. It can be tapped all the while. */
@Composable
fun Modifier.rise(turn: Int): Modifier {
    val entering = LocalEntrance.current && LocalMotion.current
    val progress = remember { Animatable(if (entering) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) {
            progress.animateTo(1f, tween(520, delayMillis = 60 + turn.coerceAtMost(LAST_TURN) * 70, SettleEasing))
        }
    }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 22.dp.toPx()
        // Fades without cutting off the shadow outside the card.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}

/** Pops up when it is first shown, one [turn] after another. For chips and the "Saved" line. */
@Composable
fun Modifier.popIn(turn: Int = 0): Modifier {
    val motion = LocalMotion.current
    val progress = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) {
            progress.animateTo(1f, tween(340, delayMillis = turn.coerceAtMost(LAST_TURN) * 45, PopEasing))
        }
    }
    return graphicsLayer {
        val size = 0.9f + 0.1f * progress.value
        scaleX = size
        scaleY = size
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (1f - progress.value) * 10.dp.toPx()
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
}
