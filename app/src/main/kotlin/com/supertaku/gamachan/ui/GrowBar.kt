package com.supertaku.gamachan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.SettleEasing

/**
 * How much of something is used, from 0 to 1. It grows when its screen is opened and slides when it changes.
 * It says nothing to a screen reader, so the amounts must stand beside it in words. For budgets and goals.
 */
@Composable
fun GrowBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    val entering = LocalEntrance.current && LocalMotion.current
    val target = fraction.coerceIn(0f, 1f)
    val shown = remember { Animatable(if (entering) 0f else target) }
    LaunchedEffect(target) {
        val time = if (entering) 800 else 600
        shown.animateTo(target, tween(time, delayMillis = if (entering) 160 else 0, SettleEasing))
    }

    val track = MaterialTheme.colorScheme.outlineVariant
    Spacer(
        modifier.fillMaxWidth().height(9.dp).drawBehind {
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(track, cornerRadius = corner)
            if (shown.value > 0f) {
                drawRoundRect(color, size = Size(size.width * shown.value, size.height), cornerRadius = corner)
            }
        },
    )
}
