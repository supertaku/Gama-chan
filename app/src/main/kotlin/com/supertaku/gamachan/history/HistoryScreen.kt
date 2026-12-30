package com.supertaku.gamachan.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.formatDay
import java.time.LocalDate

/** The colour that goes with a sign. */
@Composable
fun Way.color(): Color = when (this) {
    Way.IN -> MaterialTheme.colorScheme.primary
    Way.OUT -> MaterialTheme.colorScheme.error
    Way.NONE -> MaterialTheme.colorScheme.onSurface
}

@Composable
fun HistoryScreen(
    book: Book,
    filter: HistoryFilter,
    onFilter: (HistoryFilter) -> Unit,
    scroll: LazyListState,
    onOpen: (Entry) -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val today = LocalDate.now()
    val names = remember(book, resources) { accountNames(resources, book.accounts) }
    val days = remember(book, filter, names) {
        history(book.entries, filter, names).groupBy { it.transaction.date }
    }

    // Search and the filters scroll with the list, so a phone on its side still has room for entries.
    LazyColumn(
        state = scroll,
        modifier = modifier.fillMaxSize().testTag("screen_History"),
        // The space at the bottom keeps the last row clear of the add button.
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 96.dp),
    ) {
        item(key = "header") {
            Column {
                Text(
                    stringResource(R.string.tab_history),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.semantics { heading() },
                )
                OutlinedTextField(
                    value = filter.query,
                    onValueChange = { onFilter(filter.copy(query = it)) },
                    label = { Text(stringResource(R.string.search)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth().testTag("search"),
                )
                Filters(book, names, filter, onFilter)
            }
        }
        if (days.isEmpty()) {
            item {
                Text(
                    stringResource(if (book.entries.isEmpty()) R.string.history_empty else R.string.history_no_match),
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
        days.forEach { (date, entries) ->
            item(key = "day_${date.toEpochDay()}") {
                Text(
                    formatDay(resources, date, today),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 16.dp, bottom = 4.dp).semantics { heading() },
                )
            }
            items(entries, key = { "entry_${it.transaction.id}" }) { entry ->
                EntryRow(entry, describe(resources, entry, names, today)) { onOpen(entry) }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun EntryRow(entry: Entry, words: EntryText, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(vertical = 8.dp)
            .testTag("entry_${entry.transaction.id}"),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(words.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                words.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(words.amount, style = MaterialTheme.typography.titleMedium, color = words.way.color())
    }
}

@Composable
private fun Filters(book: Book, names: Map<Long, String>, filter: HistoryFilter, onFilter: (HistoryFilter) -> Unit) {
    val resources = LocalResources.current

    val accounts = book.accounts.filter { it.kind.countsInNetWorth }.map { it.id to it.name }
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

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
            TextButton({ onFilter(HistoryFilter()) }, Modifier.testTag("filter_clear")) {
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
        FilterChip(
            selected = picked != null,
            onClick = { open = true },
            label = { Text(picked ?: stringResource(label)) },
            modifier = Modifier.testTag(tag),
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
