package com.supertaku.gamachan.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The inside of a purse with its metal rim along the top. The rim follows the round corners and thins out
 * down the sides. [edge] is a fine dark line over it, just outside: clip only after this.
 */
fun Modifier.rimmed(
    color: Color,
    corner: Dp,
    rim: Color,
    thick: Dp,
    edge: Color? = null,
    /** The corners at the bottom. */
    foot: Dp = corner,
): Modifier = drawBehind {
    val round = corner.toPx()
    val high = thick.toPx()
    // Only as far down as the corners reach, so that no hair of it shows along the straight sides.
    clipRect(left = 0f, top = -2.dp.toPx(), right = size.width, bottom = round) {
        if (edge != null) {
            drawRoundRect(edge, Offset(0f, -1.5.dp.toPx()), size, CornerRadius(round))
        }
        drawRoundRect(rim, size = size, cornerRadius = CornerRadius(round))
    }
    val top = CornerRadius(round, round - high)
    val below = CornerRadius(foot.toPx())
    val inside = Path().apply {
        addRoundRect(RoundRect(Rect(0f, high, size.width, size.height), top, top, below, below))
    }
    drawPath(inside, color)
}

/** A seam: a dashed line along the middle of this, with a whole stitch at both ends. */
fun Modifier.stitched(color: Color): Modifier = drawBehind {
    val stitch = 4.dp.toPx()
    val least = 2.dp.toPx()
    val count = ((size.width + least) / (stitch + least)).toInt().coerceAtLeast(2)
    val gap = (size.width - count * stitch) / (count - 1)
    if (gap <= 0f) return@drawBehind
    drawLine(
        color,
        Offset(0f, size.height / 2),
        Offset(size.width, size.height / 2),
        strokeWidth = 2.dp.toPx(),
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(stitch, gap)),
    )
}
