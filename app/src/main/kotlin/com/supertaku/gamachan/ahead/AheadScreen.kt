package com.supertaku.gamachan.ahead

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.BalanceAhead
import com.supertaku.gamachan.home.LEARNING_DAYS
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** A line of the money for spending up to the day before the payday after next. Always called a guess. */
@Composable
fun AheadScreen(book: Book, onClose: () -> Unit) {
    val today = LocalDate.now()
    val ahead = remember(book, today) { book.ahead(today) }

    FormScreen(
        title = stringResource(R.string.ahead_title),
        tag = "screen_Ahead",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        when (ahead) {
            is Ahead.Learning -> FloatingCard(padding = PaddingValues(20.dp)) {
                Text(stringResource(R.string.pace_learning, ahead.day, LEARNING_DAYS))
            }
            Ahead.NoPayday -> FloatingCard(padding = PaddingValues(20.dp)) {
                Text(stringResource(R.string.no_pay_date))
            }
            is Ahead.Guess -> Guess(ahead, book.settings.cushion, today)
        }
    }
}

@Composable
private fun Guess(guess: Ahead.Guess, cushion: Long, today: LocalDate) {
    val ahead = guess.ahead
    val lowest = ahead.lowest
    val first = ahead.days.first()
    val last = ahead.days.last()

    FloatingCard(spacing = 8.dp) {
        CardHeading(stringResource(R.string.ahead_guess))
        Text(stringResource(R.string.ahead_intro, formatPesos(ahead.usual)))
        Line(ahead)
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            Text(
                stringResource(R.string.today),
                style = MaterialTheme.typography.labelMedium,
                color = softer(),
                modifier = Modifier.weight(1f),
            )
            Text(shortDay(last.date, today), style = MaterialTheme.typography.labelMedium, color = softer())
        }
        // The marks on the line, in words.
        Text(
            stringResource(R.string.ahead_lowest_line, formatPesos(lowest.money), shortDay(lowest.date, today)),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Bold,
            color = if (lowest.money < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("ahead_lowest"),
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(R.string.ahead_today_line, formatPesos(first.money)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(end = 12.dp).testTag("ahead_today"),
            )
            Text(
                stringResource(R.string.ahead_end_line, formatPesos(last.money), shortDay(last.date, today)),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("ahead_end"),
            )
        }
        Text(
            stringResource(R.string.ahead_zero_mark),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
        )
        if (ahead.payday <= last.date) {
            Text(
                stringResource(R.string.ahead_payday_mark, shortDay(ahead.payday, today)),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
            )
        }
    }

    FloatingCard(spacing = 8.dp) {
        CardHeading(stringResource(R.string.ahead_counted))
        val notes = listOfNotNull(
            stringResource(
                R.string.ahead_held,
                formatPesos(ahead.cards),
                formatPesos(ahead.goals),
                formatPesos(cushion),
            ),
            payNote(guess, today),
            stringResource(R.string.ahead_late).takeIf { guess.latePay },
            stringResource(R.string.ahead_until_next).takeIf { guess.stopsEarly },
        )
        notes.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
        Spacer(Modifier.height(2.dp))
    }

    FloatingCard {
        CardHeading(stringResource(R.string.ahead_changes))
        val changes = ahead.days.filter { it.planned != 0L || it.pay != 0L }
        if (changes.isEmpty()) Text(stringResource(R.string.ahead_no_changes), Modifier.padding(bottom = 8.dp))
        val days = ChronoUnit.DAYS
        changes.forEach { day ->
            key(day.date) {
                val left = stringResource(R.string.ahead_after, formatPesos(day.money))
                val number = days.between(today, day.date)
                if (day.pay != 0L) {
                    ItemRow(
                        name = stringResource(R.string.sweldo),
                        note = left,
                        amount = "+" + formatPesos(day.pay),
                        onClick = null,
                        modifier = Modifier.testTag("ahead_pay_$number"),
                    ) { Tile(day.date, today) }
                }
                if (day.planned != 0L) {
                    // Installment shares and goal money have no name of their own.
                    val other = stringResource(R.string.ahead_other).takeIf { day.unnamed != 0L }
                    val names = guess.planned[day.date].orEmpty() + listOfNotNull(other)
                    ItemRow(
                        name = names.joinToString().ifEmpty { stringResource(R.string.ahead_planned) },
                        note = left,
                        amount = formatPesos(-day.planned),
                        onClick = null,
                        modifier = Modifier.testTag("ahead_day_$number"),
                    ) { Tile(day.date, today) }
                }
            }
        }
    }
}

@Composable
private fun Tile(date: LocalDate, today: LocalDate) =
    DateTile(date, today, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)

@Composable
private fun payNote(guess: Ahead.Guess, today: LocalDate): String? {
    // With the guess stopping before payday, there is no pay in it to explain.
    if (guess.stopsEarly) return null
    val day = shortDay(guess.ahead.payday, today)
    return when (val pay = guess.pay) {
        is PayGuess.Counted -> stringResource(R.string.ahead_pay_counted, day, formatPesos(pay.amount))
        PayGuess.NotKnown -> stringResource(R.string.ahead_pay_unknown, day)
        PayGuess.Irregular -> stringResource(R.string.ahead_pay_irregular, day)
        PayGuess.NotForSpending -> stringResource(R.string.ahead_pay_elsewhere, day)
    }
}

/**
 * The line itself. It does not move. The lowest day has a ring round it, payday a dashed line up and nothing
 * left a dashed line across, so that no colour is needed to tell them.
 */
@Composable
private fun Line(ahead: BalanceAhead) {
    val today = ahead.days.first().date
    val lowest = ahead.lowest
    val spoken = stringResource(
        R.string.ahead_chart,
        shortDay(today, today),
        shortDay(ahead.days.last().date, today),
        formatPesos(ahead.days.first().money),
        formatPesos(lowest.money),
        shortDay(lowest.date, today),
        formatPesos(ahead.days.last().money),
    )
    val line = MaterialTheme.colorScheme.primary
    val soft = MaterialTheme.colorScheme.outline
    val card = MaterialTheme.colorScheme.surfaceContainer
    val bad = MaterialTheme.colorScheme.error

    Spacer(
        Modifier
            .fillMaxWidth()
            .height(180.dp)
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag("ahead_line")
            .semantics { contentDescription = spoken }
            .drawBehind {
                val days = ahead.days
                // Nothing left is always on the chart, so that its height means something.
                val top = maxOf(0L, days.maxOf { it.money })
                val floor = minOf(0L, days.minOf { it.money })
                val range = (top - floor).coerceAtLeast(1L).toDouble()
                fun x(index: Int) = if (days.size == 1) 0f else size.width * index / (days.size - 1)
                fun y(money: Long) = (size.height * ((top - money) / range)).toFloat()

                val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()))
                drawLine(soft, Offset(0f, y(0)), Offset(size.width, y(0)), 1.dp.toPx(), pathEffect = dash)
                val payday = days.indexOfFirst { it.date == ahead.payday }
                if (payday >= 0) {
                    drawLine(soft, Offset(x(payday), 0f), Offset(x(payday), size.height), 1.dp.toPx(), pathEffect = dash)
                }

                val path = Path()
                days.forEachIndexed { index, day ->
                    if (index == 0) path.moveTo(x(0), y(day.money)) else path.lineTo(x(index), y(day.money))
                }
                drawPath(path, line, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

                val low = days.indexOf(lowest)
                val at = Offset(x(low), y(lowest.money))
                drawCircle(card, 7.dp.toPx(), at)
                drawCircle(if (lowest.money < 0) bad else line, 7.dp.toPx(), at, style = Stroke(3.dp.toPx()))
            },
    )
}
