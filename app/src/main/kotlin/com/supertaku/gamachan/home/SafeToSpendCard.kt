package com.supertaku.gamachan.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.SafeToSpendParts
import com.supertaku.gamachan.ui.CountingAmount
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.PopEasing
import com.supertaku.gamachan.ui.theme.SettleEasing
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val CardShape = RoundedCornerShape(30.dp)
private val Rim = Color(0xFFA9B7B2)
private val RimEdge = Color(0xFF5F716A)

/** Small words on the dark green card. */
private val PaleMint = Color(0xFFC4EAD5)

/** What is left at the end of the sum. */
private val LeftGreen = Color(0xFF7FE0AE)

/** How far the clasp stands above the card. */
private val CLASP_ROOM = 24.dp

/** More days than this until payday are too many to draw one by one. */
private const val MOST_DAYS = 31L

/**
 * Safe to spend as a purse. A tap opens the clasp and shows how the amount was worked out. With no payday
 * ahead there is nothing to count up to, so it asks for a pay date instead.
 */
@Composable
internal fun SafeToSpendCard(home: Home, today: LocalDate, onAddPayDate: () -> Unit, modifier: Modifier = Modifier) {
    var opened by rememberSaveable { mutableStateOf(false) }
    val parts = home.parts
    val open = opened && parts != null
    val motion = LocalMotion.current

    Box(modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                Modifier
                    .padding(top = CLASP_ROOM)
                    .fillMaxWidth()
                    .floating(CardShape, LocalLook.current.hero)
                    .clip(CardShape)
                    .drawBehind {
                        drawRect(Rim, size = Size(size.width, 9.dp.toPx()))
                        drawRect(RimEdge, Offset(0f, 9.dp.toPx()), Size(size.width, 1.dp.toPx()))
                    },
            ) {
                if (parts == null) {
                    NoPayday(onAddPayDate)
                } else {
                    Summary(home, parts, today, open) { opened = !opened }
                    AnimatedVisibility(
                        open,
                        enter = if (motion) {
                            expandVertically(tween(420, easing = SettleEasing)) + fadeIn(tween(300))
                        } else {
                            EnterTransition.None
                        },
                        exit = if (motion) {
                            shrinkVertically(tween(320, easing = SettleEasing)) + fadeOut(tween(180))
                        } else {
                            ExitTransition.None
                        },
                    ) { Sum(parts, today) }
                }
            }
        }
        Clasp(open, Modifier.align(Alignment.TopCenter))
    }
}

/** The part that is tapped. A screen reader hears it as one button, and whether the sum is showing. */
@Composable
private fun Summary(home: Home, parts: SafeToSpendParts, today: LocalDate, open: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (open) R.string.sum_open else R.string.sum_closed)
    val payday = shortDay(parts.payday, today)
    val days = ChronoUnit.DAYS.between(today, parts.payday)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .testTag("safe_to_spend")
            .padding(start = 22.dp, top = 26.dp, end = 22.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(if (home.safe is SafeToSpend.Short) R.string.until_payday else R.string.safe_to_spend),
                style = MaterialTheme.typography.titleSmall,
                color = PaleMint,
                modifier = Modifier.padding(end = 12.dp),
            )
            SeeHow(open)
        }
        when (val safe = home.safe) {
            is SafeToSpend.Enough -> {
                val exact = formatPesos(safe.amount)
                Fitted(exact, MaterialTheme.typography.displayLarge) { CountingAmount(safe.amount, it) }
                Text(stringResource(R.string.per_day, formatPesos(safe.perDay), payday))
            }
            is SafeToSpend.Short -> {
                val short = stringResource(R.string.short_by, formatPesos(safe.amount))
                Fitted(short, MaterialTheme.typography.displaySmall) { Text(short, style = it) }
                Text(stringResource(R.string.until_day, payday))
            }
            SafeToSpend.NoPayday -> {}
        }
        DayTrack(days, Modifier.padding(top = 12.dp, bottom = 4.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                when (val pace = home.pace) {
                    is Pace.Learning -> stringResource(R.string.pace_learning, pace.day, LEARNING_DAYS)
                    is Pace.Lasts -> stringResource(R.string.pace_lasts, shortDay(pace.until, today))
                    null -> stringResource(R.string.payday_on, payday)
                },
                style = MaterialTheme.typography.bodySmall,
                color = PaleMint,
                modifier = Modifier.padding(end = 12.dp),
            )
            Text(
                pluralStringResource(R.plurals.days, days.toInt(), days.toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = PaleMint,
            )
        }
    }
}

@Composable
private fun SeeHow(open: Boolean) {
    val turn by animateFloatAsState(
        if (open) 180f else 0f,
        if (LocalMotion.current) tween(320, easing = SettleEasing) else snap(),
        label = "chevron",
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(if (open) R.string.close else R.string.see_how),
            style = MaterialTheme.typography.titleSmall,
            color = PaleMint,
        )
        LiveIcon(LiveIcons.Chevron, { 1f }, PaleMint, Modifier.graphicsLayer { rotationZ = turn }, size = 18.dp)
    }
}

/** Gives [content] the largest of the big sizes, from [largest] down, in which [text] fits on one line. */
@Composable
private fun Fitted(text: String, largest: TextStyle, content: @Composable (TextStyle) -> Unit) {
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = constraints.maxWidth
        val sizes = with(type) { listOf(displayLarge, displayMedium, displaySmall, headlineLarge, titleLarge) }
            .dropWhile { it != largest }
        val style = remember(text, room, sizes, measurer) {
            sizes.firstOrNull { measurer.measure(text, it, softWrap = false, maxLines = 1).size.width <= room }
        }
        content(style ?: sizes.last())
    }
}

/** Today, a mark for each day in between, and the coin of payday. The words under it say the same. */
@Composable
private fun DayTrack(days: Long, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.size(12.dp).drawBehind { drawCircle(Color.White) })
        val marks = if (days in 1..MOST_DAYS) days.toInt() else 1
        repeat(marks) {
            Spacer(
                Modifier.weight(1f).height(6.dp).background(Color.White.copy(alpha = 0.24f), RoundedCornerShape(3.dp)),
            )
        }
        val sign = stringResource(R.string.peso_prefix)
        val measurer = rememberTextMeasurer()
        // A picture of a coin, so it does not grow with the letters.
        val letter = MaterialTheme.typography.labelLarge.copy(color = OnGold)
        Spacer(
            Modifier.size(24.dp).drawBehind {
                drawCircle(Gold)
                val drawn = measurer.measure(sign, letter.copy(fontSize = (14f / fontScale).sp))
                val left = (size.width - drawn.size.width) / 2
                drawText(drawn, topLeft = Offset(left, (size.height - drawn.size.height) / 2))
            },
        )
    }
}

/** How the amount was worked out: one bar, then a line for each part. */
@Composable
private fun Sum(parts: SafeToSpendParts, today: LocalDate) {
    val lines = parts.lines()
    val payday = shortDay(parts.payday, today)
    Column(
        Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 22.dp).testTag("safe_sum"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Spacer(
            Modifier.fillMaxWidth().height(1.dp).drawBehind {
                drawLine(
                    Color.White.copy(alpha = 0.34f),
                    Offset.Zero,
                    Offset(size.width, 0f),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                )
            },
        )
        val pieces = lines.map { it.first.color to it.second } +
            listOfNotNull((LeftGreen to parts.left).takeIf { parts.left > 0 })
        Stacked(pieces)
        SumLine(null, stringResource(R.string.sum_money), formatPesos(parts.money), "sum_money", strong = true)
        lines.forEach { (part, amount) ->
            val label = if (part.dated) stringResource(part.label, payday) else stringResource(part.label)
            SumLine(part.color, label, formatPesos(-amount), "sum_${part.name.lowercase()}")
        }
        SumLine(
            LeftGreen.takeIf { parts.left >= 0 },
            stringResource(if (parts.left < 0) R.string.sum_short else R.string.safe_to_spend),
            formatPesos(if (parts.left < 0) -parts.left else parts.left),
            "sum_left",
            strong = true,
        )
    }
}

/** The pieces side by side, each as long as its share. The lines under it say the same in words. */
@Composable
private fun Stacked(pieces: List<Pair<Color, Long>>) {
    val total = pieces.sumOf { it.second.toDouble() }
    if (total <= 0.0) return
    Spacer(
        Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)).drawBehind {
            var left = 0f
            pieces.forEach { (color, amount) ->
                val width = (size.width * (amount / total)).toFloat()
                drawRect(color, Offset(left, 0f), Size(width, size.height))
                left += width
            }
        },
    )
}

@Composable
private fun SumLine(color: Color?, label: String, amount: String, tag: String, strong: Boolean = false) {
    val weight = if (strong) FontWeight.Bold else FontWeight.Medium
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier.size(10.dp).drawBehind {
                if (color != null) drawRoundRect(color, cornerRadius = CornerRadius(3.dp.toPx()))
            },
        )
        // The amount takes its own line when the letters are large.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontWeight = weight, modifier = Modifier.padding(end = 10.dp))
            Text(amount, fontWeight = weight)
        }
    }
}

/** Irregular pay with no date ahead. */
@Composable
private fun NoPayday(onAddPayDate: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("safe_no_payday")
            .padding(start = 22.dp, top = 26.dp, end = 22.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.safe_to_spend),
            style = MaterialTheme.typography.titleSmall,
            color = PaleMint,
        )
        Text(stringResource(R.string.no_pay_date), style = MaterialTheme.typography.titleMedium)
        TextButton(
            onAddPayDate,
            Modifier.heightIn(min = 48.dp).testTag("home_add_pay_date"),
            colors = ButtonDefaults.textButtonColors(contentColor = LeftGreen),
        ) { Text(stringResource(R.string.add_pay_date)) }
    }
}

/** The two balls of the clasp. They cross when it is shut and swing apart when it opens. */
@Composable
private fun Clasp(open: Boolean, modifier: Modifier = Modifier) {
    val apart by animateFloatAsState(
        if (open) 1f else 0f,
        if (LocalMotion.current) tween(500, easing = PopEasing) else snap(),
        label = "clasp",
    )
    Spacer(
        modifier.size(width = 96.dp, height = CLASP_ROOM + 20.dp).drawBehind {
            val middle = size.width / 2
            val rim = CLASP_ROOM.toPx()
            ball(Offset(middle + (-9f - 15f * apart).dp.toPx(), rim + (-6f + 3f * apart).dp.toPx()))
            ball(Offset(middle + (9f + 15f * apart).dp.toPx(), rim + (-11f + 7f * apart).dp.toPx()))
        },
    )
}

private fun DrawScope.ball(center: Offset) {
    val radius = 12.dp.toPx()
    val shine = Offset(center.x - radius * 0.35f, center.y - radius * 0.4f)
    drawCircle(
        Brush.radialGradient(
            0f to Color.White,
            0.45f to Color(0xFFD3DCD9),
            1f to Color(0xFF84958F),
            center = shine,
            radius = radius * 1.5f,
        ),
        radius,
        center,
    )
    drawCircle(Color(0xFF4C5E57), radius, center, style = Stroke(1.dp.toPx()))
}
