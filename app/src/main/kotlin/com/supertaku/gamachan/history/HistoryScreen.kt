package com.supertaku.gamachan.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.statistics.firstMonth
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.loans.knownPeople
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.theme.CategoryLook
import java.time.LocalDate
import java.time.YearMonth

/** The colour that goes with a sign. */
@Composable
fun Way.color(): Color = when (this) {
    Way.IN -> MaterialTheme.colorScheme.primary
    // Red is only for what is over budget or overdue. Spending is neither.
    Way.OUT, Way.NONE -> MaterialTheme.colorScheme.onSurface
}

@Composable
fun HistoryScreen(
    book: Book,
    filter: HistoryFilter,
    onFilter: (HistoryFilter) -> Unit,
    scroll: LazyListState,
    view: HistoryView,
    onView: (HistoryView) -> Unit,
    onOpen: (Entry) -> Unit,
    onStatistics: () -> Unit,
    /** Left free after the last row, for the bars that float over it. */
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val today = LocalDate.now()
    val names = remember(book, resources) { accountNames(resources, book.accounts) }
    val looks = remember(book) { book.looks() }
    val shown = remember(book, filter, names) { history(book.entries, filter, names) }
    val days = remember(shown) { shown.groupBy { it.transaction.date } }

    val month = if (view.calendar) view.shownMonth(today) else YearMonth.from(today)
    val inMonth = remember(shown, month) { monthDays(shown, month) }
    // A chart with nothing in it says nothing, so it is left out until something is spent.
    val charted = remember(inMonth) { inMonth.entries.keys.any { inMonth.spent(it) != 0L } }

    // Search and the filters scroll with the list, so a phone on its side still has room for entries.
    LazyColumn(
        state = scroll,
        modifier = modifier.fillMaxSize().testTag("screen_History"),
        contentPadding = PaddingValues(start = 20.dp, top = 16.dp, end = 20.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // The button moves under the title when the letters are too large for both.
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        stringResource(R.string.tab_history),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(end = 12.dp).semantics { heading() },
                    )
                    FilledTonalButton(onStatistics, Modifier.heightIn(min = 48.dp).testTag("statistics")) {
                        Text(stringResource(R.string.statistics))
                    }
                }
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { onFilter(filter.copy(query = it)) },
                    label = { Text(stringResource(R.string.search)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("search"),
                )
                Filters(book, names, filter, onFilter)
                SectionSwitch(
                    options = listOf(false, true),
                    selected = view.calendar,
                    name = { stringResource(if (it) R.string.history_calendar else R.string.history_by_day) },
                    tag = { if (it) "history_calendar" else "history_by_day" },
                    onPick = { onView(view.copy(calendar = it)) },
                )
            }
        }
        if (view.calendar) {
            item(key = "calendar") {
                val last = YearMonth.from(today)
                val first = remember(book, today) { book.firstMonth(today) }
                val picked = view.shownDay(today)
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    MonthCalendar(
                        days = inMonth,
                        first = first,
                        last = last,
                        today = today,
                        picked = picked,
                        onMonth = { onView(view.copy(month = it.toString(), day = null)) },
                        onDay = { onView(view.copy(day = it.toEpochDay())) },
                        modifier = Modifier.rise(0),
                    )
                    FloatingCard(Modifier.rise(1).testTag("picked_day")) {
                        if (picked == null) {
                            Text(stringResource(R.string.calendar_pick), Modifier.padding(bottom = 8.dp))
                        } else {
                            val entries = inMonth.entries[picked].orEmpty()
                            val spent = inMonth.spent(picked)
                            CardHeading(
                                formatDay(resources, picked, today),
                                if (entries.isEmpty()) null else stringResource(R.string.calendar_spent, spentText(spent)),
                                "picked_spent",
                            )
                            if (entries.isEmpty()) {
                                val none = if (filter.isEmpty) R.string.calendar_empty_day else R.string.history_no_match
                                Text(stringResource(none), Modifier.padding(bottom = 8.dp))
                            }
                            entries.forEach { entry ->
                                key(entry.transaction.id) {
                                    EntryRow(entry, describe(resources, entry, names, today), looks) { onOpen(entry) }
                                }
                            }
                        }
                    }
                    if (charted) SpendingChart(inMonth, today, picked, !filter.isEmpty, Modifier.rise(2))
                }
            }
            return@LazyColumn
        }
        if (charted) {
            item(key = "chart") {
                SpendingChart(inMonth, today, today, !filter.isEmpty, Modifier.rise(0))
            }
        }
        if (days.isEmpty()) {
            item {
                Text(stringResource(if (book.entries.isEmpty()) R.string.history_empty else R.string.history_no_match))
            }
        }
        days.entries.forEachIndexed { index, (date, entries) ->
            item(key = "day_${date.toEpochDay()}") {
                FloatingCard(Modifier.rise(index)) {
                    val total = remember(entries) { dayTotal(entries) }?.let(::signedPesos)
                    CardHeading(formatDay(resources, date, today), total, "day_total_${date.toEpochDay()}")
                    entries.forEach { entry ->
                        key(entry.transaction.id) {
                            EntryRow(entry, describe(resources, entry, names, today), looks) { onOpen(entry) }
                        }
                    }
                }
            }
        }
    }
}

/** [looks] comes from `Book.looks`. */
@Composable
internal fun EntryRow(
    entry: Entry,
    words: EntryText,
    looks: Map<Long, CategoryLook>,
    tag: String = "entry_${entry.transaction.id}",
    onClick: () -> Unit,
) {
    ItemRow(
        name = words.title,
        note = words.detail,
        amount = words.amount,
        onClick = onClick,
        modifier = Modifier.testTag(tag),
        amountColor = words.way.color(),
    ) { CategoryTile(entry.transaction.event.category()?.let { looks[it.id] } ?: CategoryLook.OTHER) }
}

@Composable
private fun Filters(book: Book, names: Map<Long, String>, filter: HistoryFilter, onFilter: (HistoryFilter) -> Unit) {
    val resources = LocalResources.current

    // People only once something is recorded with them, and by side when one name is on both.
    val people = remember(book) { book.knownPeople() }
    val accounts = book.accounts.filter { it.kind.countsInNetWorth && (!it.kind.isLoan || it in people) }.map {
        val both = it.kind.isLoan && people.count { other -> other.name.equals(it.name, ignoreCase = true) } > 1
        val side = if (it.kind == AccountKind.I_OWE) R.string.person_i_owe else R.string.person_owes_me
        it.id to if (both) resources.getString(side, it.name) else it.name
    }
    // Every category, and any of the app's own, such as fees, that some entry has or that is picked.
    val categories = remember(book, names, filter.categoryId) {
        val saved = book.accounts
            .filter { it.kind == AccountKind.EXPENSE || it.kind == AccountKind.INCOME }
            .map { it.id }
        val own = book.entries
            .flatMap { it.transaction.event.named() }
            .filter { it.id < 0 && it.kind == AccountKind.EXPENSE }
            .map { it.id }
        val picked = listOfNotNull(filter.categoryId?.takeIf { it < 0 })
        (saved + (own + picked).distinct()).map { it to names[it].orEmpty() }
    }
    // The four the form makes, and whatever else is there or picked.
    val used = remember(book) { book.entries.map { it.transaction.event.group() }.toSet() }
    val types = TypeGroup.entries.filter { it <= TypeGroup.REFUND || it in used || it == filter.type }

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Picker(R.string.filter_account, "filter_account", accounts, filter.accountId) {
            onFilter(filter.copy(accountId = it))
        }
        Picker(R.string.filter_category, "filter_category", categories, filter.categoryId) {
            onFilter(filter.copy(categoryId = it))
        }
        Picker(
            R.string.filter_type,
            "filter_type",
            types.map { it to resources.getString(it.label) },
            filter.type,
        ) { onFilter(filter.copy(type = it)) }
        if (!filter.isEmpty) {
            TextButton({ onFilter(HistoryFilter()) }, Modifier.heightIn(min = 48.dp).testTag("filter_clear")) {
                Text(stringResource(R.string.filter_clear))
            }
        }
    }
}

/** A chip that opens a list to pick from, with "All" first. */
@Composable
private fun <T : Any> Picker(
    label: Int,
    tag: String,
    options: List<Pair<T, String>>,
    selected: T?,
    onPick: (T?) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val picked = options.find { it.first == selected }?.second

    Box {
        PillChip(
            picked ?: stringResource(label),
            selected = picked != null,
            onClick = { open = true },
            modifier = Modifier.testTag(tag),
            color = MaterialTheme.colorScheme.surfaceContainer,
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.filter_all)) },
                onClick = {
                    onPick(null)
                    open = false
                },
            )
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        onPick(value)
                        open = false
                    },
                    modifier = Modifier.testTag("${tag}_$value"),
                )
            }
        }
    }
}
