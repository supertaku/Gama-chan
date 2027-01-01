package com.supertaku.gamachan.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.isRandom
import com.supertaku.gamachan.history.accountNames
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.MonthSwitch
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.monthName
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.YearMonth
import kotlin.math.abs

/** One month: what was spent up to each day, where it went and where money came from, and the last months side by side. */
@Composable
fun StatisticsScreen(
    form: Form.Statistics,
    book: Book,
    onChange: (Form.Statistics) -> Unit,
    /** Shows the entries of a category in a month. */
    onEntries: (Long, YearMonth) -> Unit,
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

        SpendingLine(statistics)

        FloatingCard(padding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 10.dp)) {
            CardHeading(stringResource(R.string.stats_categories))
            if (statistics.categories.isEmpty()) {
                Text(
                    stringResource(R.string.stats_nothing, monthName(statistics.month)),
                    Modifier.padding(bottom = 8.dp).testTag("stats_nothing"),
                )
            }
            val most = statistics.categories.maxOfOrNull { it.spent } ?: 0L
            val earlier = statistics.before?.let { fullMonth(it.month) }
            statistics.categories.forEach { row ->
                val id = row.category.id
                key(id) {
                    val look = looks[id] ?: CategoryLook.OTHER
                    val saved = book.accounts.find { it.id == id }
                    val inside = saved?.isRandom == true && statistics.inRandom.isNotEmpty()
                    var open by rememberSaveable(statistics.month.toString()) { mutableStateOf(false) }
                    val change = if (row.spent < 0) stringResource(R.string.stats_back) else changeText(row, earlier)
                    val note = listOfNotNull(change, stringResource(R.string.stats_hidden).takeIf { saved?.hidden == true })
                    val label = stringResource(if (inside) R.string.stats_see_inside else R.string.stats_see_entries)
                    ItemRow(
                        name = names[id].orEmpty(),
                        note = note.joinToString(" · "),
                        amount = if (row.spent < 0) signed(-row.spent) else formatPesos(row.spent),
                        onClick = { if (inside) open = !open else onEntries(id, statistics.month) },
                        modifier = Modifier.testTag("stats_category_$id").semantics { onClick(label, null) },
                        bar = { GrowBar(fraction(row.spent, most), look.color) },
                    ) { CategoryTile(look) }
                    if (inside && open) InRandom(statistics.inRandom) { onEntries(id, statistics.month) }
                }
            }
        }

        FloatingCard(padding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 10.dp)) {
            CardHeading(stringResource(R.string.stats_sources))
            if (statistics.sources.isEmpty()) {
                Text(
                    stringResource(R.string.stats_no_income, monthName(statistics.month)),
                    Modifier.padding(bottom = 8.dp).testTag("stats_no_income"),
                )
            }
            val most = statistics.sources.maxOfOrNull { it.amount } ?: 0L
            val all = statistics.sources.sumOf { it.amount }
            statistics.sources.forEachIndexed { index, source ->
                val look = looks[source.category.id] ?: CategoryLook.OTHER
                ItemRow(
                    name = source.name ?: names[source.category.id].orEmpty(),
                    note = stringResource(R.string.stats_share, percent(source.amount, all)),
                    amount = signed(source.amount),
                    onClick = null,
                    modifier = Modifier.testTag("stats_source_$index"),
                    bar = { GrowBar(fraction(source.amount, most), look.color) },
                ) { CategoryTile(look) }
            }
        }

        FloatingCard(padding = PaddingValues(start = 20.dp, top = 18.dp, end = 20.dp, bottom = 10.dp)) {
            CardHeading(stringResource(R.string.stats_months))
            MonthPairs(statistics.months, statistics.month, ::show)
        }

        Text(
            stringResource(R.string.stats_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("stats_note"),
        )
    }
}

/** How a category changed from the month before, named [earlier]. Null when there is nothing to compare with. */
@Composable
private fun changeText(row: CategorySpending, earlier: String?): String? {
    val before = row.before ?: return null
    if (earlier == null) return null
    val more = row.spent - before
    return when {
        before == 0L -> stringResource(R.string.stats_new, earlier)
        more == 0L -> stringResource(R.string.stats_same, earlier)
        else -> stringResource(if (more > 0) R.string.stats_more else R.string.stats_less, formatPesos(abs(more)), earlier)
    }
}

/** How many things in Random are named before the rest is one line. */
private const val NAMED = 5

/** What Random is made of, under its row. */
@Composable
private fun InRandom(items: List<ItemSpending>, onEntries: () -> Unit) {
    val line = MaterialTheme.colorScheme.outlineVariant
    val resources = LocalResources.current
    val (named, unnamed) = items.partition { it.item.isNotEmpty() }
    val rest = (named.drop(NAMED) + unnamed).sumOf { it.spent }
    Column(
        Modifier
            .padding(start = 60.dp, bottom = 8.dp)
            .fillMaxWidth()
            .drawBehind { drawLine(line, Offset.Zero, Offset(0f, size.height), 2.dp.toPx()) }
            .padding(start = 14.dp)
            .testTag("stats_in_random"),
    ) {
        named.take(NAMED).forEach { Inside(resources.getQuantityString(R.plurals.stats_item, it.times, it.item, it.times), it.spent) }
        if (rest != 0L) Inside(stringResource(R.string.stats_item_other), rest)
        TextButton(onEntries, Modifier.offset(x = (-12).dp).heightIn(min = 48.dp).testTag("stats_random_entries")) {
            Text(stringResource(R.string.stats_all_entries))
        }
    }
}

@Composable
private fun Inside(name: String, spent: Long) {
    FlowRow(
        Modifier.fillMaxWidth().heightIn(min = 34.dp).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.Center,
    ) {
        val style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp)
        Text(name, Modifier.padding(end = 10.dp), style = style)
        Text(if (spent < 0) signed(-spent) else formatPesos(spent), style = style)
    }
}

private fun signed(amount: Long): String = if (amount > 0) "+" + formatPesos(amount) else formatPesos(amount)

private fun fraction(part: Long, whole: Long): Float =
    if (whole <= 0) 0f else (part.toDouble() / whole).coerceIn(0.0, 1.0).toFloat()

/** Rounded to the nearest whole number. */
private fun percent(part: Long, whole: Long): Int = Math.round(part * 100.0 / whole).toInt()
