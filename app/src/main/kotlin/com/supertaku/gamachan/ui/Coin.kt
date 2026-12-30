package com.supertaku.gamachan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val FLIGHT_MILLIS = 720

/** He shuts his mouth on it a moment before it is out of sight. */
private const val CAUGHT_MILLIS = 640L

/** The part of the flight that goes up. */
private const val RISING = 0.72f

/** How far over his mouth the coin turns. */
private val OVER = 65.dp

private val RiseEasing = CubicBezierEasing(0.2f, 0.7f, 0.4f, 1f)
private val FallEasing = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val CoinRim = Color(0xFFB08A35)
internal val CoinInk = Color(0xFF5B4310)

/**
 * A coin thrown from the + up to Gama-chan: from [from] over the bottom edge, in the middle, to [mouth] under the
 * top edge and [side] from the left. [onCaught] is called when it falls in.
 */
@Composable
internal fun FlyingCoin(from: Dp, mouth: Dp, side: Dp, onCaught: () -> Unit) {
    val flight = remember { Animatable(0f) }
    LaunchedEffect(flight) {
        launch { flight.animateTo(1f, tween(FLIGHT_MILLIS, easing = LinearEasing)) }
        delay(CAUGHT_MILLIS)
        onCaught()
    }
    val room = remember { arrayOf(IntSize.Zero) }
    Box(Modifier.fillMaxSize().onSizeChanged { room[0] = it }.clearAndSetSemantics {}) {
        if (flight.value < 1f) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, -(from - 18.dp).roundToPx()) }
                    .graphicsLayer {
                        val part = flight.value
                        val down = -(room[0].height - from.toPx() - mouth.toPx())
                        val top = down - OVER.toPx()
                        translationX = (side.toPx() - room[0].width / 2f) * part
                        if (part < RISING) {
                            val up = RiseEasing.transform(part / RISING)
                            translationY = top * up
                            rotationZ = 420f * up
                        } else {
                            val fall = FallEasing.transform((part - RISING) / (1f - RISING))
                            translationY = top + (down - top) * fall
                            rotationZ = 420f + 120f * fall
                            scaleX = 1f - 0.4f * fall
                            scaleY = scaleX
                        }
                        alpha = ((1f - part) / 0.08f).coerceIn(0f, 1f)
                    }
                    .size(36.dp)
                    .background(Gold, CircleShape)
                    .border(3.dp, CoinRim, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    PESO,
                    style = MaterialTheme.typography.titleMedium.copy(fontSize = 18.sp, fontWeight = FontWeight.ExtraBold),
                    color = CoinInk,
                )
            }
        }
    }
}

/** The entries that were just saved, each to be pointed out once. */
class FreshRows(val ids: Set<Long>) {
    private val shown = mutableSetOf<Long>()

    fun first(id: Long): Boolean = id in ids && shown.add(id)
}

val LocalFresh = staticCompositionLocalOf { FreshRows(emptySet()) }

/** True while something hides the amounts or a coin is on its way: they count to their new value after it. */
val LocalHold = staticCompositionLocalOf { false }

/** Slides the row of an entry that was just saved into place, on a tint that fades. */
@Composable
fun Modifier.fresh(id: Long): Modifier {
    val rows = LocalFresh.current
    val motion = LocalMotion.current
    val tint = MaterialTheme.colorScheme.primaryContainer
    val progress = remember(rows, id) { Animatable(if (motion && rows.first(id)) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) progress.animateTo(1f, tween(1_500, delayMillis = 500, LinearEasing))
    }
    return graphicsLayer {
        val into = EaseOut.transform((progress.value / 0.25f).coerceAtMost(1f))
        alpha = into
        translationX = -10.dp.toPx() * (1f - into)
    }.drawBehind {
        val left = 1f - EaseOut.transform(((progress.value - 0.25f) / 0.75f).coerceIn(0f, 1f))
        if (left > 0f) drawRoundRect(tint, alpha = left, cornerRadius = CornerRadius(14.dp.toPx()))
    }
}

private val EaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
