package com.supertaku.gamachan.history

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.loans.knownPeople
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.statistics.firstMonth
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.fresh
import com.supertaku.gamachan.ui.headingDay
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.playedByPress
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.SettleEasing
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
    /** Left free before the first row and after the last, for the phone's bar and the tabs. */
    top: Dp,
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val today = LocalDate.now()
    val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
    val looks = remember(book) { book.looks() }
    val shown = remember(book, filter, names) { history(book.entries, filter, names) }
    val days = remember(shown) { shown.groupBy { it.transaction.date } }

    val month = if (view.calendar) view.shownMonth(today) else YearMonth.from(today)
    val inMonth = remember(shown, month) { monthDays(shown, month) }
    // A chart with nothing in it says nothing, so it is left out until something is spent.
    val charted = remember(inMonth) { inMonth.entries.keys.any { inMonth.spent(it) != 0L } }

    var asked by rememberSaveable { mutableStateOf(false) }
    val searching = asked || !filter.isEmpty

    // Search and the filters scroll with the list, so a phone on its side still has room for entries.
    LazyColumn(
        state = scroll,
        modifier = modifier.fillMaxSize().testTag("screen_History"),
        contentPadding = PaddingValues(start = 20.dp, top = top + 12.dp, end = 20.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            // 14dp from the title to the first card.
            Column(
                Modifier.layout { measurable, constraints ->
                    val whole = measurable.measure(constraints)
                    layout(whole.width, whole.height - 2.dp.roundToPx()) { whole.place(0, 0) }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.tab_history),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.weight(1f).semantics { heading() },
                    )
                    HeaderButton(
                        LiveIcons.Search,
                        stringResource(if (searching) R.string.search_close else R.string.search),
                        "search_open",
                        Sound.SEARCH,
                        on = searching,
                    ) {
                        if (searching) onFilter(HistoryFilter())
                        asked = !searching
                    }
                    HeaderButton(
                        LiveIcons.Calendar,
                        stringResource(if (view.calendar) R.string.history_by_day else R.string.history_calendar),
                        if (view.calendar) "history_by_day" else "history_calendar",
                        Sound.CALENDAR,
                        on = view.calendar,
                    ) { onView(view.copy(calendar = !view.calendar)) }
                    HeaderButton(
                        LiveIcons.Statistics,
                        stringResource(R.string.statistics),
                        "statistics",
                        Sound.STATISTICS,
                        onClick = onStatistics,
                    )
                }
                val motion = LocalMotion.current
                AnimatedVisibility(
                    searching,
                    enter = if (motion) expandVertically(tween(420, easing = SettleEasing)) + fadeIn(tween(260)) else EnterTransition.None,
                    exit = if (motion) shrinkVertically(tween(320, easing = SettleEasing)) + fadeOut(tween(180)) else ExitTransition.None,
                ) {
                    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                    }
                }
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
                                headingDay(resources, picked, today),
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
                WeekChart(inMonth, today, !filter.isEmpty, Modifier.rise(0))
            }
        }
        if (days.isEmpty()) {
            item {
                val none = if (book.entries.isEmpty()) R.string.history_empty else R.string.history_no_match
                EmptyNote(book, stringResource(none), Clip.LOOK_AROUND, "history_empty")
            }
        }
        days.entries.forEachIndexed { index, (date, entries) ->
            item(key = "day_${date.toEpochDay()}") {
                FloatingCard(Modifier.rise(index)) {
                    val total = remember(entries) { dayTotal(entries) }?.let(::signedPesos)
                    CardHeading(headingDay(resources, date, today), total, "day_total_${date.toEpochDay()}")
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

/** An icon beside the title. One that is [on] is tinted, and says so to a screen reader by its name. */
@Composable
private fun HeaderButton(
    icon: LiveIcon,
    description: String,
    tag: String,
    sound: Sound,
    on: Boolean = false,
    onClick: () -> Unit,
) {
    val sounds = LocalSounds.current
    val touch = remember { MutableInteractionSource() }
    // The title keeps its height: the round button reaches out above and below it.
    Box(
        Modifier
            .offset(x = 10.dp)
            .width(48.dp)
            .height(36.dp)
            .wrapContentHeight(unbounded = true),
    ) {
        IconButton(
            {
                sounds.play(sound)
                onClick()
            },
            Modifier.size(48.dp).testTag(tag),
            interactionSource = touch,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = if (on) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
            ),
        ) {
            LiveIcon(
                icon,
                playedByPress(touch),
                if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                description = description,
            )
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
        modifier = Modifier.fresh(entry.transaction.id).testTag(tag),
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
