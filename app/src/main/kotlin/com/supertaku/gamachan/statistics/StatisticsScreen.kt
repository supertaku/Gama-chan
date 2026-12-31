package com.supertaku.gamachan.statistics

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.history.accountNames
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.MonthSwitch
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.monthName
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.YearMonth

/** One month's spending by category, money in and out, and the last few months side by side. */
@Composable
fun StatisticsScreen(
    form: Form.Statistics,
    book: Book,
    onChange: (Form.Statistics) -> Unit,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current
    val today = currentDay()
    val asked = YearMonth.parse(form.month)
    val statistics = remember(book, asked, today) { book.statistics(asked, today) }
    val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
    val looks = remember(book) { book.looks() }
    fun show(month: YearMonth) = onChange(Form.Statistics(month.toString()))

    FormScreen(
        title = stringResource(R.string.statistics),
        tag = "screen_Statistics",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        MonthSwitch(statistics.month, statistics.first, statistics.last, ::show)

        FloatingCard {
            CardHeading(stringResource(R.string.stats_money))
            ItemRow(
                name = stringResource(R.string.stats_in),
                note = "",
                amount = signed(statistics.income),
                onClick = null,
                modifier = Modifier.testTag("stats_in"),
                amountColor = MaterialTheme.colorScheme.primary,
            ) {}
            ItemRow(
                name = stringResource(R.string.stats_out),
                note = "",
                amount = signed(-statistics.spent),
                onClick = null,
                modifier = Modifier.testTag("stats_out"),
            ) {}
        }

        FloatingCard {
            CardHeading(stringResource(R.string.stats_categories), formatPesos(statistics.spent), "stats_total")
            if (statistics.categories.isEmpty()) {
                Text(
                    stringResource(R.string.stats_nothing, monthName(statistics.month)),
                    Modifier.padding(bottom = 8.dp).testTag("stats_nothing"),
                )
            }
            val most = statistics.categories.maxOfOrNull { it.spent } ?: 0L
            val positive = statistics.categories.filter { it.spent > 0 }.sumOf { it.spent }
            statistics.categories.forEach { row ->
                val id = row.category.id
                key(id) {
                    val look = looks[id] ?: CategoryLook.OTHER
                    val hidden = book.accounts.any { it.id == id && it.hidden }
                    val share = if (row.spent > 0) {
                        stringResource(R.string.stats_share, percent(row.spent, positive))
                    } else {
                        stringResource(R.string.stats_back)
                    }
                    val note = if (hidden) share + " · " + stringResource(R.string.stats_hidden) else share
                    ItemRow(
                        name = names[id].orEmpty(),
                        note = note,
                        amount = if (row.spent < 0) signed(-row.spent) else formatPesos(row.spent),
                        onClick = null,
                        modifier = Modifier.testTag("stats_category_$id"),
                        bar = { GrowBar(fraction(row.spent, most), look.color) },
                    ) { CategoryTile(look) }
                }
            }
        }

        FloatingCard {
            CardHeading(stringResource(R.string.stats_months))
            val most = statistics.months.maxOfOrNull { it.spent } ?: 0L
            statistics.months.forEach { total ->
                key(total.month) {
                    val shown = total.month == statistics.month
                    val name = monthName(total.month)
                    // Said in words as well as drawn, so that the colour is not the only sign.
                    val title = if (shown) stringResource(R.string.stats_shown, name) else name
                    val color = if (shown) MaterialTheme.colorScheme.primary else softer()
                    ItemRow(
                        name = title,
                        note = stringResource(R.string.stats_month_in, signed(total.income)),
                        amount = formatPesos(total.spent),
                        onClick = { show(total.month) },
                        modifier = Modifier.testTag("stats_month_${total.month}"),
                        bar = { GrowBar(fraction(total.spent, most), color) },
                    ) {}
                }
            }
        }

        Text(
            stringResource(R.string.stats_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("stats_note"),
        )
    }
}

private fun signed(amount: Long): String = if (amount > 0) "+" + formatPesos(amount) else formatPesos(amount)

private fun fraction(part: Long, whole: Long): Float =
    if (whole <= 0) 0f else (part.toDouble() / whole).coerceIn(0.0, 1.0).toFloat()

/** Rounded to the nearest whole number. */
private fun percent(part: Long, whole: Long): Int = Math.round(part * 100.0 / whole).toInt()
