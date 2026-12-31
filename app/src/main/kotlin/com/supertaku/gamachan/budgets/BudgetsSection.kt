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
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.softer
import java.time.LocalDate
import kotlin.math.abs

/** The bar of a budget that is used up. */
private val OverBar = Color(0xFFC4503B)

/** "₱250 left", or "₱250 over": the word says it as well as the colour. */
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
        EmptyNote(book, stringResource(R.string.budgets_empty), Clip.COIN_COUNT, "budgets_empty")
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
                    // A sliver as soon as anything is spent.
                    bar = {
                        val used = if (budget.spent > 0) maxOf(0.02f, budget.used) else 0f
                        GrowBar(used, if (budget.over) OverBar else look.color)
                    },
                ) { CategoryTile(look) }
            }
        }
    }
    if (canAdd) WideButton(stringResource(R.string.budget_add), onAdd, Modifier.rise(1).testTag("add_budget"))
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
