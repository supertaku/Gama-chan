package com.supertaku.gamachan.budgets

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.NO_BUDGET
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.ui.Choice
import java.time.LocalDate

/** Which of the budgets of its category an entry counts in. There is nothing to ask with one budget or none. */
@Composable
internal fun BudgetChoice(draft: EntryDraft, book: Book, tag: String = "", onPick: (Long) -> Unit) {
    val category = draft.categoryId ?: return
    val budgets = book.plans.budgets
    val choices = budgets.choicesFor(draft)
    if (choices.isEmpty()) return
    val categoryName = book.accounts.find { it.id == category }?.name.orEmpty()
    val none = stringResource(R.string.budget_none)
    // One saved before there were two is in the first of them.
    val selected = if (draft.id == null) draft.budgetId else budgets.of(category, draft.budgetId, LocalDate.ofEpochDay(draft.date))?.id ?: NO_BUDGET
    Choice(
        label = stringResource(R.string.budget_which),
        options = choices.map { it.id } + NO_BUDGET,
        selected = selected,
        name = { id -> choices.find { it.id == id }?.let { it.name.ifEmpty { categoryName } } ?: none },
        tag = { "${tag}budget_$it" },
        spot = Spot.BUDGET,
        onPick = onPick,
    )
}
