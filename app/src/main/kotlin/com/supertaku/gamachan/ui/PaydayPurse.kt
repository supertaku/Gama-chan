package com.supertaku.gamachan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.ui.theme.AppFont
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.Silver

/** All of it: the coins, one after another, and the last of them coming to rest. */
private const val POUR_MILLIS = 2_100

/** How long one coin falls and settles. */
private const val FALL_MILLIS = 620f

/** The part of a coin's time that it falls. After it, it bounces once. */
private const val LANDS = 0.68f

/** How much of the purse shows above its front, for the coins to lie in. */
private val MOUTH = 44.dp
private val COIN = 34.dp
private val ROUND = 22.dp

private val Leather = Color(0xFF2F7345)
private val Inside = Color(0xFF17402A)
private val CoinEdge = Color(0xFFB08A35)

/** Where a coin ends up: [x] from left to right as a part of the mouth, and [up] in heights of a coin. */
internal class Resting(val x: Float, val up: Float, val turn: Float)

/** The heap, in the order that the coins fall: the lowest first, so that it grows. */
internal val HEAP = listOf(
    Resting(0.50f, 0.00f, -8f), Resting(0.24f, 0.00f, 14f), Resting(0.76f, 0.02f, 24f), Resting(0.10f, -0.08f, -20f),
    Resting(0.90f, -0.08f, 10f), Resting(0.37f, 0.10f, 30f), Resting(0.63f, 0.12f, -16f), Resting(0.17f, 0.22f, 6f),
    Resting(0.83f, 0.24f, -28f), Resting(0.50f, 0.42f, 18f), Resting(0.31f, 0.46f, -12f), Resting(0.69f, 0.48f, 9f),
)

/** How far coin [index] of the heap is, from 0 before it falls to 1 at rest, when [part] of all the time is over. */
internal fun fallen(index: Int, part: Float): Float {
    val last = POUR_MILLIS - FALL_MILLIS
    return ((part * POUR_MILLIS - last * index / (HEAP.size - 1)) / FALL_MILLIS).coerceIn(0f, 1f)
}

/**
 * The pay that has just come, as an open purse that coins fall into while the amount counts up. It happens once, and
 * without motion the purse is full from the start. [text] writes the amount out.
 */
@Composable
fun PaydayPurse(centavos: Long, text: @Composable (centavos: Long) -> String, modifier: Modifier = Modifier) {
    val motion = LocalMotion.current
    var poured by rememberSaveable { mutableStateOf(false) }
    val time = remember { Animatable(if (motion && !poured) 0f else 1f) }
    val view = LocalView.current
    val sounds = LocalSounds.current
    LaunchedEffect(time) {
        poured = true
        if (time.value < 1f) {
            time.animateTo(1f, tween(POUR_MILLIS, delayMillis = 260, LinearEasing))
            sounds.play(Sound.SAVED)
        }
    }
    // Every coin is felt when it lands.
    LaunchedEffect(time) {
        var landed = HEAP.indices.count { fallen(it, time.value) >= LANDS }
        snapshotFlow { HEAP.indices.count { fallen(it, time.value) >= LANDS } }.collect {
            if (it > landed && it < HEAP.size) view.feel(Touch.TICK)
            landed = it
        }
    }

    val measurer = rememberTextMeasurer()
    val whole = text(centavos)
    val style = MaterialTheme.typography.titleLarge
    Box(
        modifier
            .fillMaxWidth()
            .testTag("payday_purse")
            .clearAndSetSemantics { contentDescription = whole }
            .drawWithCache {
                val coin = COIN.toPx()
                val sign = measurer.measure(
                    PESO,
                    TextStyle(fontFamily = AppFont, fontWeight = FontWeight.ExtraBold, fontSize = 17.sp / fontScale),
                )
                val round = CornerRadius(ROUND.toPx())
                onDrawBehind {
                    val mouth = MOUTH.toPx()
                    val side = 14.dp.toPx()
                    // The back of the purse, dark where one looks into it.
                    drawRoundRect(Silver, Offset(side, 6.dp.toPx()), Size(size.width - 2 * side, size.height / 2), round)
                    drawRoundRect(
                        Inside,
                        Offset(side, 10.dp.toPx()),
                        Size(size.width - 2 * side, size.height / 2),
                        round,
                    )
                    val wide = size.width - 2 * side - coin - 16.dp.toPx()
                    HEAP.forEachIndexed { index, rest ->
                        val part = fallen(index, time.value)
                        if (part <= 0f) return@forEachIndexed
                        val floor = mouth - coin * (0.42f + rest.up * 0.8f)
                        val down = if (part < LANDS) {
                            val fall = part / LANDS
                            -(1f - fall * fall) * 220.dp.toPx()
                        } else {
                            val hop = (part - LANDS) / (1f - LANDS)
                            -4f * hop * (1f - hop) * 9.dp.toPx()
                        }
                        val turn = rest.turn + (1f - (part / LANDS).coerceAtMost(1f)) * if (index % 2 == 0) 300f else -260f
                        translate(side + 8.dp.toPx() + wide * rest.x, floor + down) {
                            val middle = Offset(coin / 2, coin / 2)
                            rotate(turn, middle) {
                                val seen = (part / 0.12f).coerceAtMost(1f)
                                drawCircle(CoinEdge, coin / 2, middle, alpha = seen)
                                drawCircle(Gold, coin / 2 - 3.dp.toPx(), middle, alpha = seen)
                                drawCircle(
                                    Color.White,
                                    coin / 2 - 4.5.dp.toPx(),
                                    middle,
                                    alpha = 0.35f * seen,
                                    style = Stroke(1.dp.toPx()),
                                )
                                drawText(
                                    sign,
                                    CoinInk,
                                    Offset(middle.x - sign.size.width / 2f, middle.y - sign.size.height / 2f),
                                    alpha = seen,
                                )
                            }
                        }
                    }
                }
            },
    ) {
        val shape = RoundedCornerShape(ROUND)
        Column(
            Modifier
                .padding(top = MOUTH)
                .fillMaxWidth()
                .heightIn(min = 84.dp)
                .floating(shape, Color.Transparent)
                .rimmed(Leather, ROUND, Silver, 5.dp)
                .clip(shape)
                .padding(start = 18.dp, top = 17.dp, end = 18.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.fillMaxWidth().height(2.dp).stitched(Color.White.copy(alpha = 0.34f)))
            // Counts with the coins, in whole pesos until the last of them.
            val now = if (time.value < 1f) wholePesos((centavos * CountEasing.transform(time.value)).toLong()) else centavos
            Text(
                text(now),
                Modifier.oneLine(style.fontSize),
                style = style,
                color = Color.White,
            )
        }
    }
}
