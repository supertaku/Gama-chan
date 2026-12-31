package com.supertaku.gamachan.budgets

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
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
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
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
    val today = LocalDate.now()
    val budgets = remember(book, today) { book.budgets(today) }
    val add = HeadingAdd(stringResource(R.string.budget_add), "add_budget", onAdd)

    if (budgets.rows.isEmpty()) {
        EmptyNote(book, stringResource(R.string.budgets_empty), Clip.COIN_COUNT, "budgets_empty")
    } else {
        val period = budgets.period
        // One + is enough: the form asks which of the two it is for.
        if (budgets.eachPayday.isNotEmpty()) {
            val to = period?.to
            val title = when {
                period == null -> stringResource(R.string.budget_payday)
                to == null -> stringResource(R.string.budget_since, shortDay(period.from, today))
                else -> stringResource(R.string.budget_period, shortDay(period.from, today), shortDay(to, today))
            }
            BudgetCard(title, budgets.eachPayday, "budgets_left_payday", add, onChange, Modifier.rise(0))
        }
        if (budgets.monthly.isNotEmpty()) {
            val first = add.takeIf { budgets.eachPayday.isEmpty() }
            BudgetCard(fullMonth(budgets.month), budgets.monthly, "budgets_left", first, onChange, Modifier.rise(1))
        }
    }
    if (budgets.rows.isEmpty()) WideButton(add.name, onAdd, Modifier.rise(2).testTag("add_budget"))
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
) {
    FloatingCard(modifier) {
        CardHeading(title, leftText(rows.left), tag, add)
        rows.forEach { budget ->
            val look = budget.category.look
            val bad = MaterialTheme.colorScheme.error
            val spent = stringResource(R.string.budget_spent, formatPesos(budget.spent), formatPesos(budget.amount))
            ItemRow(
                name = budget.name,
                note = if (budget.name == budget.category.name) spent else "$spent · ${budget.category.name}",
                amount = leftText(budget.left),
                onClick = { onChange(budget) },
                modifier = Modifier.testTag("budget_${budget.budget.id}"),
                amountColor = if (budget.over) bad else MaterialTheme.colorScheme.onSurface,
                // Full to start with, and shorter with everything spent. The words say when it is over.
                bar = { GrowBar(budget.full, look.color) },
            ) { CategoryTile(look) }
        }
    }
}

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
    val today = LocalDate.now()
    // With irregular pay and no date typed yet, there is no payday to count from.
    val period = remember(book, today) { book.payPeriod(today) }
    val stuck = draft.eachPayday && period == null
    val category = book.accounts.find { it.id == draft.categoryId }
    val spent = remember(book, draft.copy(amount = ""), today) { book.spentSoFar(draft, today) }
    fun change(next: BudgetDraft) = onChange(form.copy(draft = next))
    FormScreen(
        title = stringResource(if (draft.saved) R.string.budget_edit else R.string.budget_new),
        tag = "screen_Budget",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
        canSave = !stuck,
    ) {
        if (draft.saved) {
            Text(category?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
        } else {
            CategoryChoice(stringResource(R.string.field_category), book.budgetCategories(), draft.categoryId) {
                change(draft.copy(categoryId = it))
            }
        }
        OutlinedTextField(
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
        SectionSwitch(
            options = listOf(true, false),
            selected = draft.eachPayday,
            name = { stringResource(if (it) R.string.budget_payday else R.string.budget_month) },
            tag = { if (it) "budget_each_payday" else "budget_each_month" },
            onPick = { change(draft.copy(eachPayday = it)) },
            inset = true,
        )
        // Said while it is typed, as rent and food are thought of by the month.
        val each = parseCentavos(draft.amount)?.takeIf { it > 0 && draft.eachPayday }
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
            val since = if (draft.eachPayday) R.string.budget_already_payday else R.string.budget_already_month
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
                    draft.eachPayday -> R.string.budgets_note_payday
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
                Text(stringResource(R.string.budget_remove), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
