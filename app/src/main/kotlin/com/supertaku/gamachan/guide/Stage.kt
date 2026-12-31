package com.supertaku.gamachan.guide

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.SettleEasing

// What every demo is made of: its clock, the finger that taps, and what is typed and tapped.

internal val Stage = RoundedCornerShape(22.dp)

/**
 * The seconds of a demo that plays over and over while [playing], from 0 up to [length]. On a phone that shows no
 * animations it stands at [still], where the most can be seen.
 */
@Composable
internal fun rememberClock(playing: Boolean, length: Float, still: Float): FloatState {
    val motion = LocalMotion.current
    val clock = remember { mutableFloatStateOf(if (motion) 0f else still) }
    LaunchedEffect(playing, motion) {
        clock.floatValue = if (motion) 0f else still
        if (!motion || !playing) return@LaunchedEffect
        val began = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { clock.floatValue = (it - began) / 1e9f % length }
    }
    return clock
}

/** How much of the time between two moments is over, from 0 to 1. */
internal fun FloatState.part(from: Float, to: Float): Float = ((floatValue - from) / (to - from)).coerceIn(0f, 1f)

internal fun FloatState.settled(from: Float, to: Float): Float = SettleEasing.transform(part(from, to))

/** 1 while the finger is down at [at], for as long as a tap takes. */
internal fun FloatState.tap(at: Float): Float = part(at - 0.14f, at) * (1f - part(at + 0.12f, at + 0.34f))

/** Where a finger is. It says nothing to a screen reader, like all of a demo. */
@Composable
internal fun Finger(down: () -> Float, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Spacer(
        modifier.size(44.dp).graphicsLayer {
            val by = down()
            alpha = by
            scaleX = 1.35f - 0.35f * by
            scaleY = scaleX
        }.background(ink.copy(alpha = 0.22f), CircleShape).border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
    )
}

/** Something of a demo that is there from one moment to another, and fades in and out. */
internal fun Modifier.during(clock: FloatState, from: Float, to: Float = Float.MAX_VALUE) =
    graphicsLayer { alpha = clock.part(from, from + 0.3f) * (1f - clock.part(to, to + 0.25f)) }

/** A box to type in, with [text] typed into it from one moment to another. */
@Composable
internal fun TypedField(clock: FloatState, label: String, text: String, from: Float, to: Float, modifier: Modifier = Modifier) {
    val typed by remember(text) { derivedStateOf { text.take((text.length * clock.part(from, to)).toInt()) } }
    val typing by remember { derivedStateOf { clock.floatValue in from - 0.2f..to } }
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .border(if (typing) 2.dp else 1.dp, if (typing) colors.primary else colors.outlineVariant, RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (typing) colors.primary else colors.onSurfaceVariant)
        Text(typed, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** A button that is tapped at [at]. A [quiet] one is the lesser of two. */
@Composable
internal fun TappedButton(clock: FloatState, text: String, at: Float, modifier: Modifier = Modifier, quiet: Boolean = false) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .height(48.dp)
            .background(if (quiet) colors.primaryContainer else colors.primary, RoundedCornerShape(24.dp)),
        Alignment.Center,
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 12.dp),
            style = MaterialTheme.typography.titleSmall,
            color = if (quiet) colors.onPrimaryContainer else colors.onPrimary,
            maxLines = 1,
        )
        Finger({ clock.tap(at) })
    }
}

/** The bar of a budget, from full at 1 down to empty. */
@Composable
internal fun DemoBar(full: () -> Float) {
    val track = MaterialTheme.colorScheme.outlineVariant
    val color = MaterialTheme.colorScheme.primary
    Spacer(
        Modifier.fillMaxWidth().height(9.dp).drawBehind {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = round)
            val part = full()
            if (part > 0f) drawRoundRect(color, size = Size(size.width * part, size.height), cornerRadius = round)
        },
    )
}

/** What to do, in order, with the one the clock is at standing out. [starts] is when each of them begins. */
@Composable
internal fun StepsOf(clock: FloatState, steps: List<Int>, starts: List<Float>) {
    val now by remember { derivedStateOf { starts.indexOfLast { clock.floatValue >= it }.coerceAtLeast(0) } }
    Steps(steps, if (LocalMotion.current) now else null)
}

/** What to do, in order. The one being shown stands out. */
@Composable
internal fun Steps(steps: List<Int>, now: Int?) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp)) {
        steps.forEachIndexed { index, step ->
            val on = now == index
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(26.dp).background(if (on) colors.primary else colors.primaryContainer, CircleShape),
                    Alignment.Center,
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (on) colors.onPrimary else colors.onPrimaryContainer,
                    )
                }
                Text(
                    stringResource(step),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
}
