package com.supertaku.gamachan

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.RubberBand
import com.supertaku.gamachan.ui.floatingBar
import com.supertaku.gamachan.ui.playedWhen
import com.supertaku.gamachan.ui.pulls
import com.supertaku.gamachan.ui.theme.SlideEasing
import kotlin.math.abs

/** Four names side by side have no room for letters larger than this. */
private const val LARGEST_LETTERS = 1.3f

/** The four tabs in a floating bar. A drag moves the bar a little on its [band]; only a tap changes tabs. */
@Composable
fun TabBar(selected: Tab, onSelect: (Tab) -> Unit, band: RubberBand, modifier: Modifier = Modifier) {
    val place by animateFloatAsState(selected.ordinal.toFloat(), tween(420, easing = SlideEasing), label = "tab")
    val highlight = MaterialTheme.colorScheme.primaryContainer
    val density = LocalDensity.current
    val capped = Density(density.density, density.fontScale.coerceAtMost(LARGEST_LETTERS))

    CompositionLocalProvider(LocalDensity provides capped) {
        Row(
            modifier
                .pulls(band)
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
                    val tab = Size(size.width / Tab.entries.size, size.height)
                    drawRoundRect(
                        highlight,
                        topLeft = Offset(place * tab.width, 0f),
                        size = tab,
                        cornerRadius = CornerRadius(18.dp.toPx()),
                    )
                },
        ) {
            Tab.entries.forEach { tab -> TabButton(tab, tab == selected, { onSelect(tab) }, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TabButton(tab: Tab, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val color by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "tab",
    )
    Column(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .selectable(selected = selected, role = Role.Tab, onClick = onClick)
            .heightIn(min = 58.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LiveIcon(tab.icon, playedWhen(selected), color, size = 23.dp)
        Text(
            stringResource(tab.label),
            style = MaterialTheme.typography.labelMedium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
