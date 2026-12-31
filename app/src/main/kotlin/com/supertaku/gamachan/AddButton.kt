package com.supertaku.gamachan

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.givesWay
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlin.math.roundToInt

/** How long the + takes to its other place and back. */
internal const val MOVE_MILLIS = 520

private val CrossEasing = CubicBezierEasing(0.35f, 0.1f, 0.2f, 1f)
private val JumpEasing = CubicBezierEasing(0.2f, 1.35f, 0.4f, 1f)
private val LandEasing = CubicBezierEasing(0.5f, 0f, 0.3f, 1.2f)
private val TurnEasing = CubicBezierEasing(0.3f, 1.35f, 0.5f, 1f)

private val PlusShape = RoundedCornerShape(21.dp)

/** Runs to 1 when [on] and back to 0, or is there at once with animations turned off. */
@Composable
internal fun moving(on: Boolean, millis: Int, easing: Easing, label: String): () -> Float {
    val spec: FiniteAnimationSpec<Float> = if (LocalMotion.current) tween(millis, easing = easing) else snap()
    val state = animateFloatAsState(if (on) 1f else 0f, spec, label = label)
    return remember(state) { { state.value } }
}

/**
 * The + in the middle of the tabs, a little above them. With [open] it moves to the left end of the log bar,
 * a little smaller, and turns into the × that closes it. [moved] says how far it is from its place in the middle,
 * in pixels, given the width there is and how far along it is sideways and upward.
 */
@Composable
internal fun AddButton(
    open: Boolean,
    onClick: () -> Unit,
    moved: Density.(wide: Int, across: Float, up: Float) -> Offset,
    modifier: Modifier = Modifier,
) {
    val across = moving(open, MOVE_MILLIS, CrossEasing, "across")
    val up = moving(open, MOVE_MILLIS, if (open) JumpEasing else LandEasing, "up")
    val turn = moving(open, MOVE_MILLIS, TurnEasing, "turn")
    val soft = moving(open, 360, CrossEasing, "soft")
    val colors = MaterialTheme.colorScheme
    val spec: FiniteAnimationSpec<Color> = if (LocalMotion.current) tween(360) else snap()
    val color by animateColorAsState(if (open) colors.primaryContainer else colors.primary, spec, label = "plus")
    val ink by animateColorAsState(if (open) colors.onPrimaryContainer else colors.onPrimary, spec, label = "ink")
    val page = colors.background
    val touch = remember { MutableInteractionSource() }
    val sounds = LocalSounds.current

    Box(
        modifier
            .layout { measurable, constraints ->
                val plus = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val wide = constraints.maxWidth
                layout(wide, plus.height) {
                    val by = moved(wide, across(), up())
                    plus.place((wide - plus.width) / 2 + by.x.roundToInt(), by.y.roundToInt())
                }
            }
            .graphicsLayer {
                val size = 1f - 0.2f * up()
                scaleX = size
                scaleY = size
            }
            .givesWay(touch)
            .size(60.dp)
            .dropShadow(PlusShape) {
                radius = 24.dp.toPx()
                this.color = Color(0xFF073022)
                alpha = 0.34f * (1f - soft()).coerceIn(0f, 1f)
                offset = Offset(0f, 12.dp.toPx())
            }
            .drawBehind {
                // A ring in the colour of the page sets it apart from the tabs.
                val ring = 6.dp.toPx() * (1f - soft()).coerceIn(0f, 1f)
                if (ring > 0f) {
                    drawRoundRect(
                        page,
                        Offset(-ring, -ring),
                        Size(size.width + 2 * ring, size.height + 2 * ring),
                        CornerRadius(21.dp.toPx() + ring),
                    )
                }
                drawRoundRect(color, cornerRadius = CornerRadius(21.dp.toPx()))
            }
            .clip(PlusShape)
            .clickable(touch, ripple(), role = Role.Button) {
                sounds.play(Sound.PLUS)
                onClick()
            }
            .testTag("add_entry"),
        contentAlignment = Alignment.Center,
    ) {
        LiveIcon(
            LiveIcons.Plus,
            { 1f },
            ink,
            Modifier.graphicsLayer { rotationZ = 135f * turn() },
            description = stringResource(if (open) R.string.close else R.string.add_entry),
            size = 30.dp,
        )
    }
}
