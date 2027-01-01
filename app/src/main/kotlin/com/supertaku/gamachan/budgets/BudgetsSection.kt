package com.supertaku.gamachan.budgets

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.BudgetRow
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.plan.DateButton
import com.supertaku.gamachan.plan.MoneyField
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.HeadingAdd
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate
import kotlin.math.abs

/** "₱250 left", or "₱250 over": the word says it as well as the colour. */
@Composable
internal fun leftText(left: Long): String =
    stringResource(if (left < 0) R.string.budget_over else R.string.budget_left, formatPesos(abs(left)))

/** The Budgets part of the Plan tab: what is left of each, this month and until the next payday. */
@Composable
fun BudgetsList(book: Book, onAdd: () -> Unit, onChange: (BudgetState) -> Unit) {
    val today = currentDay()
    val budgets = remember(book, today) { book.budgets(today) }
    val add = HeadingAdd(stringResource(R.string.budget_add), "add_budget", onAdd)

    if (budgets.rows.isEmpty()) {
        EmptyNote(book, stringResource(R.string.budgets_empty), Clip.COIN_COUNT, "budgets_empty")
        // Always there, as it has spending in it before anything else is set.
        budgets.none?.let { none -> FloatingCard(Modifier.rise(1)) { NoneRow(none) { onChange(none) } } }
    } else {
        val period = budgets.period
        val safe = remember(book, today) { book.safeNow(today) }
        if (safe != null) SafeLine(safe, budgets)
        // One + is enough, on the first card: the form asks which of them it is for.
        if (budgets.eachPayday.isNotEmpty()) {
            val to = period?.to
            val title = when {
                period == null -> stringResource(R.string.budget_payday)
                to == null -> stringResource(R.string.budget_since, shortDay(period.from, today))
                else -> stringResource(R.string.budget_period, shortDay(period.from, today), shortDay(to, today))
            }
            BudgetCard(title, budgets.eachPayday, "budgets_left_payday", add, onChange, Modifier.rise(0), budgets.none?.takeIf { it.eachPayday })
        }
        if (budgets.monthly.isNotEmpty()) {
            val first = add.takeIf { budgets.eachPayday.isEmpty() }
            val none = budgets.none?.takeIf { !it.eachPayday }
            BudgetCard(fullMonth(budgets.month), budgets.monthly, "budgets_left", first, onChange, Modifier.rise(1), none)
        }
        if (budgets.someDays.isNotEmpty()) {
            val first = add.takeIf { budgets.rows.size == budgets.someDays.size }
            BudgetCard(stringResource(R.string.budget_days), budgets.someDays, "budgets_left_days", first, onChange, Modifier.rise(2))
        }
        val shown = budgets.none?.let { none -> if (none.eachPayday) budgets.eachPayday.isNotEmpty() else budgets.monthly.isNotEmpty() }
        if (shown == false) {
            val none = checkNotNull(budgets.none)
            FloatingCard(Modifier.rise(3)) { NoneRow(none) { onChange(none) } }
        }
    }
    if (budgets.rows.isEmpty()) WideButton(add.name, onAdd, Modifier.rise(2).testTag("add_budget"))
}

/** What the budgets divide, and how much of it is in none of them. */
@Composable
private fun SafeLine(safe: Long, budgets: Budgets) {
    val rest = budgets.slice(safe)?.rest ?: safe
    Text(
        when {
            rest > 0 -> stringResource(R.string.budgets_rest, formatPesos(safe), formatPesos(rest))
            rest == 0L -> stringResource(R.string.budgets_all, formatPesos(safe))
            else -> stringResource(R.string.budgets_over, formatPesos(-rest), formatPesos(safe))
        },
        Modifier.padding(horizontal = 4.dp).testTag("budgets_safe"),
        style = MaterialTheme.typography.bodyMedium,
        color = softer(),
    )
}

/** "Jan 10 to Jan 15", for a budget of some days only. */
@Composable
private fun BudgetRow.days(today: LocalDate): String? {
    val from = LocalDate.ofEpochDay(startsOn ?: return null)
    val to = LocalDate.ofEpochDay(endsOn ?: return null)
    return stringResource(R.string.budget_period, shortDay(from, today), shortDay(to, today))
}

/** What was spent in no other budget, while that has no limit. A tap sets one. */
@Composable
private fun NoneRow(none: BudgetState, onClick: () -> Unit) {
    ItemRow(
        name = none.name,
        note = stringResource(R.string.budget_none_unset),
        amount = stringResource(R.string.budget_none_spent, formatPesos(maxOf(0L, none.spent))),
        onClick = onClick,
        modifier = Modifier.testTag("budget_none_row"),
    ) { CategoryTile(none.category.look) }
}

/** The budgets of one stretch of time, with what is left of them together. */
@Composable
private fun BudgetCard(
    title: String,
    rows: List<BudgetState>,
    tag: String,
    add: HeadingAdd?,
    onChange: (BudgetState) -> Unit,
    modifier: Modifier,
    /** Spending in no other budget, while it has no limit. */
    none: BudgetState? = null,
) {
    FloatingCard(modifier) {
        CardHeading(title, leftText(rows.left), tag, add)
        rows.forEach { budget ->
            val look = budget.category.look
            val bad = MaterialTheme.colorScheme.error
            val spent = stringResource(R.string.budget_spent, formatPesos(budget.spent), formatPesos(budget.amount))
            ItemRow(
                name = budget.name,
                note = listOfNotNull(
                    budget.budget.days(currentDay()),
                    spent,
                    budget.category.name.takeIf { it != budget.name },
                ).joinToString(" · "),
                amount = leftText(budget.left),
                onClick = { onChange(budget) },
                modifier = Modifier.testTag("budget_${budget.budget.id}"),
                amountColor = if (budget.over) bad else MaterialTheme.colorScheme.onSurface,
                // Full to start with, and shorter with everything spent. The words say when it is over.
                bar = { GrowBar(budget.full, look.color) },
            ) { CategoryTile(look) }
        }
        none?.let { NoneRow(it) { onChange(it) } }
    }
}

/** How long a budget lasts before it starts over, or is gone. */
private enum class BudgetTime(@StringRes val label: Int, val tag: String) {
    PAYDAY(R.string.budget_payday, "budget_each_payday"),
    MONTH(R.string.budget_month, "budget_each_month"),
    DAYS(R.string.budget_days, "budget_days"),
}

private val BudgetDraft.time: BudgetTime
    get() = if (someDays) BudgetTime.DAYS else if (eachPayday) BudgetTime.PAYDAY else BudgetTime.MONTH

/** For some days it starts with the week from [today], to be changed. */
private fun BudgetDraft.lasting(time: BudgetTime, today: LocalDate): BudgetDraft = copy(
    eachPayday = time == BudgetTime.PAYDAY,
    startsOn = today.toEpochDay().takeIf { time == BudgetTime.DAYS },
    endsOn = today.plusDays(6).toEpochDay().takeIf { time == BudgetTime.DAYS },
)

/** Setting the budget of a category, or changing or removing it. */
@Composable
fun BudgetScreen(
    form: Form.Budget,
    book: Book,
    message: String?,
    onChange: (Form.Budget) -> Unit,
    onSave: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    // With irregular pay and no date typed yet, there is no payday to count from.
    val period = remember(book, today) { book.payPeriod(today) }
    val time = draft.time
    val stuck = time == BudgetTime.PAYDAY && period == null
    val category = book.accounts.find { it.id == draft.categoryId }
    val spent = remember(book, draft.copy(amount = ""), today) { book.spentSoFar(draft, today) }
    fun change(next: BudgetDraft) = onChange(form.copy(draft = next))
    FormScreen(
        title = stringResource(if (draft.saved || draft.isNone) R.string.budget_edit else R.string.budget_new),
        tag = "screen_Budget",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
        canSave = !stuck,
    ) {
        if (draft.isNone) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(RANDOM, style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.budget_none_note),
                    Modifier.testTag("budget_none_note"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = softer(),
                )
            }
        } else if (draft.saved) {
            Text(category?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
        } else {
            CategoryChoice(stringResource(R.string.field_category), book.budgetCategories(), draft.categoryId) {
                change(draft.copy(categoryId = it))
            }
        }
        if (!draft.isNone) OutlinedTextField(
            value = draft.name,
            onValueChange = { change(draft.copy(name = it.take(30))) },
            label = { Text(stringResource(R.string.budget_name)) },
            placeholder = { Text(stringResource(R.string.budget_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            isError = troubled(Spot.NAME),
            modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("budget_name"),
        )
        MoneyField(draft.amount, R.string.budget_limit, "budget_amount") { change(draft.copy(amount = it)) }
        val room = remember(book, draft, today) { book.roomFor(draft, today) }
        if (room != null) {
            Text(
                if (room.over) {
                    stringResource(R.string.budget_room_over, formatPesos(room.takes - room.free))
                } else {
                    stringResource(R.string.budget_room, formatPesos(maxOf(0L, room.free)))
                },
                Modifier.testTag("budget_room"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SectionSwitch(
            options = if (draft.isNone) BudgetTime.entries - BudgetTime.DAYS else BudgetTime.entries,
            selected = time,
            name = { stringResource(it.label) },
            tag = { it.tag },
            onPick = { change(draft.lasting(it, today)) },
            inset = true,
        )
        if (draft.startsOn != null && draft.endsOn != null) {
            val from = LocalDate.ofEpochDay(draft.startsOn)
            val to = LocalDate.ofEpochDay(draft.endsOn)
            DateButton(R.string.budget_first_day, from, minOf(from, today.minusMonths(1)), today.plusYears(1), "budget_from") {
                // The last day is never left before the first.
                change(draft.copy(startsOn = it.toEpochDay(), endsOn = maxOf(it, to).toEpochDay()))
            }
            DateButton(R.string.budget_last_day, to, maxOf(from, today), today.plusYears(1), "budget_to") {
                change(draft.copy(endsOn = it.toEpochDay()))
            }
        }
        // Said while it is typed, as rent and food are thought of by the month.
        val each = parseCentavos(draft.amount)?.takeIf { it > 0 && time == BudgetTime.PAYDAY }
        val monthly = each?.let { book.settings.paySchedule.inAMonth(it) }
        if (monthly != null && monthly != each) {
            Text(
                stringResource(R.string.budget_a_month, formatTypedPesos(monthly)),
                Modifier.testTag("budget_a_month"),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        // What the budget starts with is not a surprise after Save.
        if (spent != null && spent > 0 && !stuck) {
            val since = when (time) {
                BudgetTime.PAYDAY -> R.string.budget_already_payday
                BudgetTime.MONTH -> R.string.budget_already_month
                BudgetTime.DAYS -> R.string.budget_already_days
            }
            Text(
                stringResource(since, formatPesos(spent)),
                Modifier.testTag("budget_already"),
                style = MaterialTheme.typography.titleSmall,
            )
        }
        Text(
            stringResource(
                when {
                    stuck -> R.string.budget_needs_date
                    time == BudgetTime.PAYDAY -> R.string.budgets_note_payday
                    time == BudgetTime.DAYS -> R.string.budgets_note_days
                    else -> R.string.budgets_note
                },
            ),
            Modifier.testTag("budget_note"),
            style = MaterialTheme.typography.bodySmall,
            color = if (stuck) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (draft.saved) {
            // Nothing recorded is lost, and Undo brings it back, so it does not ask first.
            TextButton(onRemove, Modifier.heightIn(min = 48.dp).testTag("remove_budget"), sound = Sound.DELETE) {
                Text(stringResource(if (draft.isNone) R.string.budget_none_remove else R.string.budget_remove), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
