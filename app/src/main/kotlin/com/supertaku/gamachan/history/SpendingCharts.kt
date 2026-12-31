package com.supertaku.gamachan.history

import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import com.supertaku.gamachan.ui.theme.SettleEasing
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.LocalEntrance
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.monthName
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import java.time.LocalDate

/** What was spent: "₱80.00", or "+₱80.00" when more came back than was spent. */
internal fun spentText(amount: Long): String = if (amount < 0) "+" + formatPesos(-amount) else formatPesos(amount)

/** The days in the short chart. */
private const val WEEK = 7L

/** What was spent this month, with a wide bar for each of its last seven days. The one of today stands out. */
@Composable
fun WeekChart(
    days: MonthDays,
    today: LocalDate,
    /** A search or filter is on, so this is not everything. */
    filtered: Boolean,
    modifier: Modifier = Modifier,
) {
    // In the first week, the days still ahead keep their places.
    val last = maxOf(today, days.month.atDay(WEEK.toInt()))
    val dates = (WEEK - 1 downTo 0L).map { last.minusDays(it) }
    val amounts = dates.map { days.spent(it).coerceAtLeast(0L) }
    val most = amounts.max()
    val said = dates.indices.filter { amounts[it] != 0L }
        .joinToString { shortDay(dates[it], today) + " " + spentText(amounts[it]) }
    val chart = stringResource(R.string.chart_days, said.ifEmpty { stringResource(R.string.calendar_nothing_spent) })

    FloatingCard(modifier, padding = PaddingValues(start = 20.dp, top = 21.dp, end = 20.dp, bottom = 14.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.spent_in, fullMonth(days.month)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = 12.dp).alignByBaseline(),
            )
            Text(
                spentText(days.total),
                style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                modifier = Modifier.alignByBaseline().testTag("month_spent"),
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 18.dp)
                .testTag("month_chart")
                .clearAndSetSemantics { contentDescription = chart },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            dates.forEachIndexed { index, date ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val part = if (most == 0L) 0f else amounts[index].toFloat() / most
                    DayBar(part, index, strong = date == today, blank = date > today)
                    Text(
                        date.dayOfMonth.toString(),
                        Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        if (filtered) {
            Text(
                stringResource(R.string.spent_filtered),
                Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
            )
        }
    }
}

/** Grows from the ground when the tab is opened, and slides when its amount changes. */
@Composable
private fun DayBar(part: Float, turn: Int, strong: Boolean, blank: Boolean) {
    val entering = LocalEntrance.current && LocalMotion.current
    val shown = remember { Animatable(if (entering) 0f else part) }
    LaunchedEffect(part) {
        shown.animateTo(part, tween(600, delayMillis = if (entering) 120 + turn * 40 else 0, SettleEasing))
    }
    val color = if (strong) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer
    Spacer(
        Modifier.fillMaxWidth().height(88.dp).drawBehind {
            if (blank) return@drawBehind
            val tall = maxOf(4.dp.toPx(), size.height * shown.value)
            drawRoundRect(
                color,
                Offset(0f, size.height - tall),
                Size(size.width, tall),
                CornerRadius(minOf(8.dp.toPx(), tall / 2)),
            )
        },
    )
}

/**
 * What was spent in a month, with a bar for each of its days. The bar of [marked] stands out, and its amount is
 * said under them.
 */
@Composable
fun SpendingChart(
    days: MonthDays,
    today: LocalDate,
    marked: LocalDate?,
    /** A search or filter is on, so this is not everything. */
    filtered: Boolean,
    modifier: Modifier = Modifier,
) {
    val month = days.month
    val dates = chartDays(month, today)
    val amounts = dates.map { days.spent(it) }
    val most = amounts.maxOrNull()?.coerceAtLeast(0L) ?: 0L
    val highest = dates.indices.filter { amounts[it] > 0 }.maxByOrNull { amounts[it] }

    val said = dates.indices.filter { amounts[it] != 0L }
        .joinToString { shortDay(dates[it], today) + " " + spentText(amounts[it]) }
    val chart = stringResource(R.string.chart_days, said.ifEmpty { stringResource(R.string.calendar_nothing_spent) })
    val plain = MaterialTheme.colorScheme.primaryContainer
    val strong = MaterialTheme.colorScheme.primary
    val markedIndex = dates.indexOf(marked)
    val name = if (month.year == today.year) fullMonth(month) else monthName(month)

    FloatingCard(modifier, padding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = 14.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.spent_in, name),
                style = MaterialTheme.typography.titleMedium,
                color = softer(),
                modifier = Modifier.padding(end = 12.dp),
            )
            Text(
                spentText(days.total),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.testTag("month_spent"),
            )
        }
        Spacer(
            Modifier
                .fillMaxWidth()
                .height(96.dp)
                .padding(top = 10.dp)
                .testTag("month_chart")
                .semantics { contentDescription = chart }
                .drawBehind {
                    // Always the room of a whole month, so the bars keep their width as it goes on.
                    val slot = size.width / month.lengthOfMonth()
                    val bar = slot * 0.75f
                    val stub = 4.dp.toPx()
                    amounts.forEachIndexed { index, amount ->
                        val part = if (most == 0L) 0f else amount.coerceAtLeast(0L).toFloat() / most
                        val tall = maxOf(stub, size.height * part)
                        drawRoundRect(
                            if (index == markedIndex) strong else plain,
                            topLeft = Offset(index * slot + (slot - bar) / 2, size.height - tall),
                            size = Size(bar, tall),
                            cornerRadius = CornerRadius(minOf(bar / 2, 6.dp.toPx())),
                        )
                    }
                },
        )
        Row(Modifier.fillMaxWidth().padding(top = 6.dp).clearAndSetSemantics {}) {
            Text(
                shortDay(dates.first(), today),
                style = MaterialTheme.typography.labelMedium,
                color = softer(),
                modifier = Modifier.weight(1f),
            )
            Text(shortDay(month.atEndOfMonth(), today), style = MaterialTheme.typography.labelMedium, color = softer())
        }
        if (highest != null) {
            Text(
                stringResource(R.string.spent_highest, formatPesos(amounts[highest]), shortDay(dates[highest], today)),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        if (markedIndex >= 0) {
            // The bar that stands out is named, so that its colour is not the only sign.
            Text(
                stringResource(R.string.spent_on, shortDay(dates[markedIndex], today), spentText(amounts[markedIndex])),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        Text(
            stringResource(R.string.spent_by_day_note),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
            modifier = Modifier.padding(top = 4.dp).testTag("month_note"),
        )
        if (filtered) {
            Text(
                stringResource(R.string.spent_filtered),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
            )
        }
    }
}
