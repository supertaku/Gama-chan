package com.supertaku.gamachan.ui

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Spot
import kotlin.math.PI
import kotlin.math.sin

/** The words over a field or a group of chips. */
@Composable
fun FieldLabel(text: String, spot: Spot? = null) {
    val colors = MaterialTheme.colorScheme
    Text(
        text,
        Modifier.spot(spot),
        style = MaterialTheme.typography.titleSmall,
        color = if (troubled(spot)) colors.error else colors.onSurfaceVariant,
    )
}

/** A round chip. The one picked has a ring as well as a tint. [color] is for one that is not picked. */
@Composable
fun PillChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.background,
) {
    FilterChip(
        selected = selected,
        onClick = heard(Sound.CHOOSE, onClick),
        label = { Text(text, Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.titleSmall) },
        modifier = modifier.heightIn(min = 48.dp),
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = color,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
            selectedBorderWidth = 2.dp,
        ),
    )
}

/** A red line down the side of choices that still need one, as the red outline does for a field that is typed in. */
@Composable
private fun Modifier.ringed(bad: Boolean): Modifier {
    val color = MaterialTheme.colorScheme.error
    if (!bad) return this
    return drawBehind {
        val wide = 3.dp.toPx()
        drawRoundRect(color, Offset(-10.dp.toPx(), 0f), Size(wide, size.height), CornerRadius(wide / 2))
    }
}

/** A labelled row of chips to pick one from. [selected] is null until the owner picks. */
@Composable
fun <T> Choice(
    label: String?,
    options: List<T>,
    selected: T?,
    name: @Composable (T) -> String,
    tag: (T) -> String,
    /** Marked, and gone to, when a save is refused for it. */
    spot: Spot? = null,
    onPick: (T) -> Unit,
) {
    Column(Modifier.spot(spot.takeIf { label == null }), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (label != null) FieldLabel(label, spot)
        FlowRow(
            Modifier.ringed(troubled(spot)),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { option ->
                PillChip(name(option), option == selected, { onPick(option) }, Modifier.testTag(tag(option)))
            }
        }
    }
}

/** The categories as tiles with their icons, in even columns. [selected] is the id of the one picked. */
@Composable
fun CategoryChoice(label: String, options: List<AccountRow>, selected: Long?, onPick: (Long) -> Unit) {
    val columns = if (largeLetters()) 2 else 4
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label, Spot.CATEGORY)
        Column(Modifier.selectableGroup().ringed(troubled(Spot.CATEGORY)), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(columns).forEach { line ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { category ->
                        CategoryOption(
                            category,
                            category.id == selected,
                            { onPick(category.id) },
                            Modifier.weight(1f).fillMaxHeight().testTag("category_${category.id}"),
                        )
                    }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun CategoryOption(category: AccountRow, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val look = category.look
    val shape = RoundedCornerShape(18.dp)
    val card = MaterialTheme.colorScheme.surfaceContainer
    val page = MaterialTheme.colorScheme.background
    val color = if (selected) look.color.copy(alpha = 0.2f).compositeOver(card) else page
    // Only the one picked has its own colour, so that it stands out among the others.
    val onColor = if (selected) look.onTile() else MaterialTheme.colorScheme.onSurfaceVariant
    val touch = remember { MutableInteractionSource() }
    val picked = playedWhen(selected)

    Column(
        modifier
            .givesWay(touch)
            .heightIn(min = 72.dp)
            .clip(shape)
            .background(color)
            // A ring as well as a colour marks the one picked.
            .then(if (selected) Modifier.border(2.dp, look.color, shape) else Modifier)
            .selectable(selected, touch, LocalIndication.current, role = Role.RadioButton, onClick = heard(Sound.CHOOSE, onClick))
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            painterResource(look.icon),
            contentDescription = null,
            Modifier.size(24.dp).graphicsLayer {
                val size = 1f + 0.22f * sin(picked() * PI.toFloat())
                scaleX = size
                scaleY = size
            },
            tint = onColor,
        )
        Text(
            category.name,
            style = MaterialTheme.typography.labelMedium,
            color = onColor,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
