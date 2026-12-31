package com.supertaku.gamachan

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.RubberBand
import com.supertaku.gamachan.ui.floatingBar
import com.supertaku.gamachan.ui.playedWhen
import com.supertaku.gamachan.ui.pulls
import com.supertaku.gamachan.ui.theme.SlideEasing
import kotlin.math.abs
import kotlin.math.roundToInt

/** Four names side by side have no room for letters larger than this. */
private const val LARGEST_LETTERS = 1.3f

/** Between the second tab and the third, for the +. */
private val PLUS_ROOM = 72.dp

/**
 * The four tabs in a floating bar. A drag moves the bar a little on its [band]; only a tap changes tabs. How much
 * of the room for the + is there comes from [room], from 0 to 1. Without [onSelect] it is only a picture of the tabs.
 */
@Composable
fun TabBar(
    selected: Tab,
    onSelect: ((Tab) -> Unit)?,
    band: RubberBand,
    modifier: Modifier = Modifier,
    room: () -> Float = { 0f },
) {
    val place by animateFloatAsState(selected.ordinal.toFloat(), tween(460, easing = SlideEasing), label = "tab")
    val highlight = MaterialTheme.colorScheme.primaryContainer
    val density = LocalDensity.current
    val sounds = LocalSounds.current
    val capped = Density(density.density, density.fontScale.coerceAtMost(LARGEST_LETTERS))

    CompositionLocalProvider(LocalDensity provides capped) {
        Row(
            modifier
                .then(if (onSelect == null) Modifier.clearAndSetSemantics {} else Modifier.pulls(band))
                .graphicsLayer {
                    translationX = band.offset.x
                    translationY = band.offset.y
                    // Stretched a very little as it is pulled sideways.
                    val pulled = abs(band.offset.x) / density.density
                    scaleX = 1f + pulled / 1400f
                    scaleY = 1f - pulled / 700f
                }
                .floatingBar(RoundedCornerShape(24.dp))
                .fillMaxWidth()
                .heightIn(min = 70.dp)
                .padding(6.dp)
                .selectableGroup()
                .drawBehind {
                    val gap = PLUS_ROOM.toPx() * room()
                    val tab = Size((size.width - gap) / Tab.entries.size, size.height)
                    drawRoundRect(
                        highlight,
                        topLeft = Offset(place * tab.width + gap * (place - 1f).coerceIn(0f, 1f), 0f),
                        size = tab,
                        cornerRadius = CornerRadius(18.dp.toPx()),
                    )
                },
        ) {
            Tab.entries.forEach { tab ->
                if (tab == Tab.Plan) {
                    Spacer(
                        Modifier.layout { measurable, _ ->
                            val wide = (PLUS_ROOM.toPx() * room()).roundToInt().coerceAtLeast(0)
                            val none = measurable.measure(Constraints.fixed(wide, 0))
                            layout(wide, 0) { none.place(0, 0) }
                        },
                    )
                }
                TabButton(
                    tab,
                    tab == selected,
                    onSelect?.let {
                        {
                            sounds.play(tab.sound)
                            it(tab)
                        }
                    },
                    Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun TabButton(tab: Tab, selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier) {
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tab",
    )
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier.selectable(selected = selected, role = Role.Tab, onClick = onClick)
                },
            )
            .heightIn(min = 58.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LiveIcon(tab.icon, playedWhen(selected), color, size = 23.dp)
        Text(
            stringResource(tab.label),
            // With very large letters it stops growing where the longest name would no longer fit.
            style = MaterialTheme.typography.labelMedium.let {
                it.copy(fontSize = it.fontSize * minOf(1f, 1.2f / LocalDensity.current.fontScale))
            },
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
