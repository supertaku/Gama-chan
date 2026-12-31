package com.supertaku.gamachan.budgets

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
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
import java.time.LocalDate
import kotlin.math.abs

/** The bar of a budget that is used up. */
private val OverBar = Color(0xFFC4503B)

/** "₱250 left", or "₱250 over": the word says it as well as the colour. */
@Composable
private fun leftText(left: Long): String =
    stringResource(if (left < 0) R.string.budget_over else R.string.budget_left, formatPesos(abs(left)))

/** The Budgets part of the Plan tab: what is left of each, this month and until the next payday. */
@Composable
fun BudgetsList(book: Book, onAdd: (Boolean) -> Unit, onChange: (BudgetState) -> Unit) {
    val today = LocalDate.now()
    val budgets = remember(book, today) { book.budgets(today) }
    val canAdd = remember(book) { book.unbudgeted().isNotEmpty() }
    val adds = stringResource(R.string.budget_add)

    if (budgets.rows.isEmpty()) {
        EmptyNote(book, stringResource(R.string.budgets_empty), Clip.COIN_COUNT, "budgets_empty")
    } else {
        val period = budgets.period
        if (budgets.monthly.isNotEmpty()) {
            val add = HeadingAdd(adds, "add_budget") { onAdd(false) }.takeIf { canAdd }
            BudgetCard(fullMonth(budgets.month), budgets.monthly, "budgets_left", add, onChange, Modifier.rise(0))
        }
        if (budgets.eachPayday.isNotEmpty()) {
            val add = HeadingAdd(adds, "add_budget_payday") { onAdd(true) }.takeIf { canAdd }
            val to = period?.to
            val title = when {
                period == null -> stringResource(R.string.budget_payday)
                to == null -> stringResource(R.string.budget_since, shortDay(period.from, today))
                else -> stringResource(R.string.budget_period, shortDay(period.from, today), shortDay(to, today))
            }
            BudgetCard(title, budgets.eachPayday, "budgets_left_payday", add, onChange, Modifier.rise(1))
        }
    }
    if (canAdd && budgets.rows.isEmpty()) {
        WideButton(adds, { onAdd(false) }, Modifier.rise(2).testTag("add_budget"))
    }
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
            ItemRow(
                name = budget.category.name,
                note = stringResource(R.string.budget_spent, formatPesos(budget.spent), formatPesos(budget.amount)),
                amount = leftText(budget.left),
                onClick = { onChange(budget) },
                modifier = Modifier.testTag("budget_${budget.category.id}"),
                amountColor = if (budget.over) bad else MaterialTheme.colorScheme.onSurface,
                // A sliver as soon as anything is spent.
                bar = {
                    val used = if (budget.spent > 0) maxOf(0.02f, budget.used) else 0f
                    GrowBar(used, if (budget.over) OverBar else look.color)
                },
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
            val name = book.accounts.find { it.id == draft.categoryId }?.name.orEmpty()
            Text(name, style = MaterialTheme.typography.titleMedium)
        } else {
            CategoryChoice(stringResource(R.string.field_category), book.unbudgeted(), draft.categoryId) {
                onChange(form.copy(draft = draft.copy(categoryId = it)))
            }
        }
        SectionSwitch(
            options = listOf(false, true),
            selected = draft.eachPayday,
            name = { stringResource(if (it) R.string.budget_payday else R.string.budget_month) },
            tag = { if (it) "budget_each_payday" else "budget_each_month" },
            onPick = { onChange(form.copy(draft = draft.copy(eachPayday = it))) },
            inset = true,
        )
        MoneyField(draft.amount, R.string.field_amount, "budget_amount") {
            onChange(form.copy(draft = draft.copy(amount = it)))
        }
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
