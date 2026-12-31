package com.supertaku.gamachan.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.SlideEasing

/** True when the letters are set so large that things side by side need fewer columns. */
@Composable
internal fun largeLetters(): Boolean = LocalDensity.current.fontScale > 1.2f

/** The room for the line before a part that stands apart. */
private val APART = 13.dp

/**
 * The parts of one screen, one shown at a time. The highlight slides to the one picked. [inset] is for one that
 * lies in a card and not over the page. A thin line stands before [apart], a part of another kind than the rest.
 */
@Composable
fun <T> SectionSwitch(
    options: List<T>,
    selected: T,
    name: @Composable (T) -> String,
    tag: (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    inset: Boolean = false,
    apart: T? = null,
) {
    val columns = if (largeLetters()) 2 else options.size
    val rows = (options.size + columns - 1) / columns
    val index = options.indexOf(selected)
    val column by animateFloatAsState((index % columns).toFloat(), tween(420, easing = SlideEasing), label = "column")
    val row by animateFloatAsState((index / columns).toFloat(), tween(420, easing = SlideEasing), label = "row")
    val highlight = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outlineVariant
    // The column [apart] is in keeps its distance in every row, so that the columns stay under each other.
    val gapBefore = options.indexOf(apart).takeIf { it >= 0 }?.rem(columns)
    val gap = if (gapBefore == null) 0.dp else APART
    val around = RoundedCornerShape(26.dp)

    Column(
        modifier
            .fillMaxWidth()
            .then(if (inset) Modifier.background(MaterialTheme.colorScheme.background, around) else Modifier.floating(around))
            .padding(4.dp)
            .selectableGroup()
            .drawBehind {
                val cell = Size((size.width - gap.toPx()) / columns, size.height / rows)
                val past = if (gapBefore == null) 0f else (column - gapBefore + 1).coerceIn(0f, 1f)
                drawRoundRect(
                    highlight,
                    topLeft = Offset(column * cell.width + past * gap.toPx(), row * cell.height),
                    size = cell,
                    cornerRadius = CornerRadius(22.dp.toPx()),
                )
            },
    ) {
        options.chunked(columns).forEach { shown ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                shown.forEachIndexed { index, option ->
                    if (index == gapBefore) {
                        Box(Modifier.width(APART), contentAlignment = Alignment.Center) {
                            if (option == apart) Spacer(Modifier.size(1.5.dp, 22.dp).background(line))
                        }
                    }
                    val on = option == selected
                    val color by animateColorAsState(
                        if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        label = "section",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(22.dp))
                            .selectable(selected = on, role = Role.Tab, onClick = heard(Sound.CHOOSE) { onPick(option) })
                            .heightIn(min = 44.dp)
                            .testTag(tag(option)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            name(option),
                            style = MaterialTheme.typography.titleSmall,
                            color = color,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}
