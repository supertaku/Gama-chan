package com.supertaku.gamachan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.ui.theme.LocalLook

/** The background of a card: a soft shadow in light mode, a thin outline in dark. */
@Composable
fun Modifier.floating(shape: Shape, color: Color = MaterialTheme.colorScheme.surfaceContainer): Modifier {
    val look = LocalLook.current
    return look.cardShadows
        .fold(this) { modifier, shadow -> modifier.dropShadow(shape, shadow) }
        .edged(look.cardEdge, shape)
        .background(color, shape)
}

/** A line of 1dp just outside [shape]. */
private fun Modifier.edged(color: Color, shape: Shape): Modifier = if (color.alpha == 0f) {
    this
} else {
    drawWithCache {
        val wide = 1.dp.toPx()
        val outline = shape.createOutline(Size(size.width + wide, size.height + wide), layoutDirection, this)
        onDrawBehind {
            translate(-wide / 2, -wide / 2) { drawOutline(outline, color, style = Stroke(wide)) }
        }
    }
}

/** The background of a bar that floats over the content. What it covers cannot be tapped through it. */
@Composable
fun Modifier.floatingBar(shape: Shape, color: Color = MaterialTheme.colorScheme.surfaceContainer): Modifier {
    val look = LocalLook.current
    return look.barShadows
        .fold(this) { modifier, shadow -> modifier.dropShadow(shape, shadow) }
        .edged(look.barEdge, shape)
        .background(color, shape)
        .pointerInput(Unit) {}
}

/** Most content sits on one of these. */
@Composable
fun FloatingCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    padding: PaddingValues = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 8.dp),
    spacing: Dp = 0.dp,
    /** What it is made of, when a colour is not enough. */
    material: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Column(
            modifier.fillMaxWidth().floating(MaterialTheme.shapes.large, color).then(material).padding(padding),
            verticalArrangement = Arrangement.spacedBy(spacing),
            content = content,
        )
    }
}

/** The small + beside a heading, which adds to the list under it. [name] says to a screen reader what it adds. */
class HeadingAdd(val name: String, val tag: String, val onClick: () -> Unit)

/** What a card is about and, unless [total] is null, what it adds up to. With [add], a + stands at the end. */
@Composable
fun CardHeading(title: String, total: String? = null, totalTag: String = "", add: HeadingAdd? = null) {
    if (add == null) return HeadingWords(title, total, totalTag, Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth()) {
        HeadingWords(title, total, totalTag, Modifier.weight(1f))
        // The heading keeps its height: the button reaches out above and below it.
        Box(
            Modifier.padding(start = 4.dp).offset(x = 8.dp).width(48.dp).height(26.dp).wrapContentHeight(unbounded = true),
        ) {
            RoundIcon(LiveIcons.Plus, add.name, Sound.OPEN, add.onClick, Modifier.testTag(add.tag), filled = true)
        }
    }
}

@Composable
private fun HeadingWords(title: String, total: String?, totalTag: String, modifier: Modifier) {
    // Side by side, or one under the other when the letters are large.
    FlowRow(
        modifier.padding(bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(end = 12.dp).alignByBaseline().semantics { heading() },
        )
        if (total != null) {
            Text(
                total,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = LocalContentColor.current.copy(alpha = 0.82f),
                modifier = Modifier.alignByBaseline().testTag(totalTag),
            )
        }
    }
}

/** For the second line of something, on whatever colour of card it is. */
@Composable
internal fun softer(): Color = LocalContentColor.current.copy(alpha = 0.78f)
