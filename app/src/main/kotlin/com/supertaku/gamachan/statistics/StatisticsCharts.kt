package com.supertaku.gamachan.statistics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.monthName
import com.supertaku.gamachan.ui.shortMonth
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToInt

/** Money in and money out beside each other. Told apart with every kind of colour blindness, in light and dark. */
internal val MoneyIn = Color(0xFF2F8449)
internal val MoneyOut = Color(0xFF7C62C9)

private val SIDE = 6.dp
private const val GRID = 3

/**
 * What was spent up to each day of the month, against the month before. A finger that slides along it picks a day,
 * which the words over it are about until it is lifted.
 */
@Composable
internal fun SpendingLine(statistics: Statistics, modifier: Modifier = Modifier) {
    val line = statistics.line
    val before = statistics.before
    val last = line.days.size
    var held by remember(statistics) { mutableStateOf<Int?>(null) }
    val day = held ?: last
    val month = fullMonth(statistics.month)
    val now = line.by(day)
    val title = if (day == last) stringResource(R.string.stats_spent_in, month) else stringResource(R.string.stats_spent_by, "$month $day")
    val difference = before?.let { it.by(day) - now }
    val compared = when {
        before == null || difference == null -> stringResource(R.string.stats_no_before)
        difference == 0L -> stringResource(R.string.stats_same_by_day, fullMonth(before.month))
        else -> stringResource(
            if (difference > 0) R.string.stats_less_by_day else R.string.stats_more_by_day,
            formatPesos(abs(difference)),
            fullMonth(before.month),
        )
    }
    val colors = MaterialTheme.colorScheme
    val said = stringResource(R.string.stats_chart, title, formatPesos(now), compared)
    val next = stringResource(R.string.stats_next_day)
    val previous = stringResource(R.string.stats_previous_day)

    FloatingCard(modifier, padding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 16.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = colors.onSurfaceVariant)
        Text(
            formatPesos(now),
            Modifier.testTag("stats_spent"),
            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 42.sp, lineHeight = 48.sp, letterSpacing = (-1.4).sp),
            fontWeight = FontWeight.Bold,
        )
        Text(
            compared,
            Modifier.testTag("stats_compared"),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = when {
                difference == null -> colors.onSurfaceVariant
                difference < 0 -> colors.error
                else -> colors.primary
            },
        )

        val long = statistics.month.lengthOfMonth()
        val most = maxOf(line.days.maxOrNull() ?: 0L, before?.days?.maxOrNull() ?: 0L, 1L)
        val faint = colors.outline
        Canvas(
            Modifier
                .padding(top = 10.dp)
                .fillMaxWidth()
                .height(162.dp)
                .testTag("stats_line")
                .semantics {
                    contentDescription = said
                    customActions = listOf(
                        CustomAccessibilityAction(previous) { held = (day - 1).coerceAtLeast(1); true },
                        CustomAccessibilityAction(next) { held = (day + 1).coerceAtMost(last); true },
                    )
                }
                .pointerInput(statistics) {
                    fun at(x: Float) = ((x - SIDE.toPx()) / ((size.width - 2 * SIDE.toPx()) / (long - 1))).roundToInt().plus(1).coerceIn(1, last)
                    detectHorizontalDragGestures(
                        onDragStart = { held = at(it.x) },
                        onDragEnd = { held = null },
                        onDragCancel = { held = null },
                    ) { change, _ ->
                        change.consume()
                        held = at(change.position.x)
                    }
                }
                .pointerInput(statistics) {
                    fun at(x: Float) = ((x - SIDE.toPx()) / ((size.width - 2 * SIDE.toPx()) / (long - 1))).roundToInt().plus(1).coerceIn(1, last)
                    detectTapGestures(onPress = {
                        held = at(it.x)
                        if (tryAwaitRelease()) held = null
                    })
                },
        ) {
            val top = 12.dp.toPx()
            val ground = size.height
            val step = (size.width - 2 * SIDE.toPx()) / (long - 1)
            fun x(day: Int) = SIDE.toPx() + (day - 1).coerceAtMost(long - 1) * step
            fun y(amount: Long) = ground - (amount.coerceAtLeast(0L).toFloat() / most) * (ground - top)
            fun pathOf(days: List<Long>) = Path().apply {
                days.take(long).forEachIndexed { at, amount -> if (at == 0) moveTo(x(1), y(amount)) else lineTo(x(at + 1), y(amount)) }
            }
            repeat(GRID + 1) { at ->
                val high = ground - (ground - top) * at / GRID
                drawLine(colors.outlineVariant, Offset(x(1), high), Offset(x(long), high), 1.dp.toPx())
            }
            val path = pathOf(line.days)
            val under = Path().apply {
                addPath(path)
                lineTo(x(last), ground)
                lineTo(x(1), ground)
                close()
            }
            drawPath(under, colors.primary.copy(alpha = 0.1f))
            if (before != null) {
                drawPath(
                    pathOf(before.days),
                    faint,
                    style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 5.dp.toPx()))),
                )
            }
            drawPath(path, colors.primary, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val at = x(day)
            drawLine(colors.onSurfaceVariant.copy(alpha = 0.5f), Offset(at, 8.dp.toPx()), Offset(at, ground), 1.dp.toPx())
            if (before != null) {
                val old = Offset(at, y(before.by(day)))
                drawCircle(colors.surfaceContainer, 5.dp.toPx(), old)
                drawCircle(faint, 4.dp.toPx(), old)
            }
            drawCircle(colors.surfaceContainer, 7.5.dp.toPx(), Offset(at, y(now)))
            drawCircle(colors.primary, 4.5.dp.toPx(), Offset(at, y(now)))
        }
        DayNames(last, long)
        FlowRow(
            Modifier.padding(top = 6.dp).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LineKey(month, colors.primary, dashed = false)
            if (before != null) LineKey(fullMonth(before.month), faint, dashed = true)
        }
    }
}

/** The first and last day, and the one the line has come to, unless it would touch another. */
@Composable
private fun DayNames(last: Int, long: Int) {
    val style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val days = listOfNotNull(1, last.takeIf { it in 4..long - 3 }, long)
    Layout(
        content = { days.forEach { Text(it.toString(), style = style, color = color, maxLines = 1) } },
        modifier = Modifier.fillMaxWidth().padding(start = SIDE, top = 6.dp, end = SIDE).clearAndSetSemantics {},
    ) { measurables, constraints ->
        val names = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        layout(constraints.maxWidth, names.maxOf { it.height }) {
            names.forEachIndexed { at, name ->
                val middle = constraints.maxWidth * (days[at] - 1) / (long - 1)
                name.place((middle - name.width / 2).coerceIn(0, constraints.maxWidth - name.width), 0)
            }
        }
    }
}

/** A short piece of a line and the month it is for. */
@Composable
private fun LineKey(name: String, color: Color, dashed: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(18.dp, 4.dp)) {
            val dots = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 5.dp.toPx())).takeIf { dashed }
            val middle = size.height / 2
            drawLine(color, Offset(0f, middle), Offset(size.width, middle), if (dashed) 2.dp.toPx() else 3.5.dp.toPx(), StrokeCap.Round, dots)
        }
        Text(name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Money in and money out of each month, side by side. A tap on a month shows it above. */
@Composable
internal fun MonthPairs(months: List<MonthTotal>, shown: YearMonth, onMonth: (YearMonth) -> Unit) {
    val most = months.maxOf { maxOf(it.income, it.spent) }.coerceAtLeast(1L)
    FlowRow(Modifier.padding(top = 6.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        LineKey(stringResource(R.string.stats_in), MoneyIn, dashed = false)
        LineKey(stringResource(R.string.stats_out), MoneyOut, dashed = false)
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        months.forEach { total ->
            val said = stringResource(R.string.stats_month_said, monthName(total.month), formatPesos(total.income), formatPesos(total.spent))
            val here = total.month == shown
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { onMonth(total.month) }
                    .clearAndSetSemantics {
                        contentDescription = said
                        selected = here
                    }
                    .testTag("stats_month_${total.month}"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                    val gap = 2.dp.toPx()
                    // Few months do not make wide bars.
                    val wide = minOf((size.width - gap) / 2, 24.dp.toPx())
                    val left = (size.width - 2 * wide - gap) / 2
                    val round = CornerRadius(4.dp.toPx())
                    listOf(total.income to MoneyIn, total.spent to MoneyOut).forEachIndexed { at, (amount, color) ->
                        val high = size.height * (amount.coerceAtLeast(0L).toFloat() / most)
                        if (high <= 0f) return@forEachIndexed
                        val start = left + at * (wide + gap)
                        // Round above and straight on the ground.
                        val path = Path().apply {
                            addRoundRect(
                                RoundRect(
                                    start, size.height - high, start + wide, size.height,
                                    topLeftCornerRadius = round, topRightCornerRadius = round,
                                ),
                            )
                        }
                        drawPath(path, color)
                    }
                }
                Text(
                    shortMonth(total.month),
                    Modifier.padding(top = 5.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
                    fontWeight = if (here) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (here) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
