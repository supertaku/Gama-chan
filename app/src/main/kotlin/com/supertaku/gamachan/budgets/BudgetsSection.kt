package com.supertaku.gamachan.budgets

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.plan.MoneyField
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.softer
import java.time.LocalDate
import kotlin.math.abs

/** "₱250.00 left", or "₱250.00 over": the word says it as well as the colour. */
@Composable
private fun leftText(left: Long): String =
    stringResource(if (left < 0) R.string.budget_over else R.string.budget_left, formatPesos(abs(left)))

/** The Budgets part of the Plan tab: what is left of each this month. */
@Composable
fun BudgetsList(book: Book, onAdd: () -> Unit, onChange: (BudgetState) -> Unit) {
    val today = LocalDate.now()
    val budgets = remember(book, today) { book.budgets(today) }
    val canAdd = remember(book) { book.unbudgeted().isNotEmpty() }

    if (budgets.rows.isEmpty()) {
        FloatingCard(Modifier.rise(0), padding = PaddingValues(20.dp)) {
            Text(stringResource(R.string.budgets_empty), Modifier.testTag("budgets_empty"))
        }
    } else {
        FloatingCard(Modifier.rise(0)) {
            CardHeading(fullMonth(budgets.month), leftText(budgets.left), "budgets_left")
            budgets.rows.forEach { budget ->
                val look = budget.category.look
                val bad = MaterialTheme.colorScheme.error
                ItemRow(
                    name = budget.category.name,
                    note = stringResource(R.string.budget_spent, formatPesos(budget.spent), formatPesos(budget.amount)),
                    amount = leftText(budget.left),
                    onClick = { onChange(budget) },
                    modifier = Modifier.testTag("budget_${budget.category.id}"),
                    amountColor = if (budget.over) bad else MaterialTheme.colorScheme.onSurface,
                    // A sliver even when nothing is spent, so that it is seen to be a bar.
                    bar = { GrowBar(maxOf(0.02f, budget.used), if (budget.over) bad else look.color) },
                ) { CategoryTile(look) }
            }
            Text(
                stringResource(R.string.budgets_note),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
                modifier = Modifier.padding(top = 6.dp, bottom = 8.dp),
            )
        }
    }
    if (canAdd) {
        FilledTonalButton(onAdd, Modifier.rise(1).fillMaxWidth().heightIn(min = 54.dp).testTag("add_budget")) {
            Text(stringResource(R.string.budget_add))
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
    FormScreen(
        title = stringResource(if (draft.saved) R.string.budget_edit else R.string.budget_new),
        tag = "screen_Budget",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
    ) {
        if (draft.saved) {
            val name = book.accounts.find { it.id == draft.categoryId }?.name.orEmpty()
            Text(name, style = MaterialTheme.typography.titleMedium)
        } else {
            CategoryChoice(stringResource(R.string.field_category), book.unbudgeted(), draft.categoryId) {
                onChange(form.copy(draft = draft.copy(categoryId = it)))
            }
        }
        MoneyField(draft.amount, R.string.budget_amount, "budget_amount") {
            onChange(form.copy(draft = draft.copy(amount = it)))
        }
        Text(
            stringResource(R.string.budgets_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (draft.saved) {
            // Nothing recorded is lost, and Undo brings it back, so it does not ask first.
            TextButton(onRemove, Modifier.heightIn(min = 48.dp).testTag("remove_budget")) {
                Text(stringResource(R.string.budget_remove), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
