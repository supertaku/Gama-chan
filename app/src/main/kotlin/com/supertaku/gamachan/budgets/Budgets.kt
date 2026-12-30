package com.supertaku.gamachan.budgets

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.SpendingView
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for budgets: nothing here saves anything until Save, and nothing here knows about screens.

/** A category's budget for one month. */
data class BudgetState(val category: AccountRow, val amount: Long, val spent: Long) {
    /** Below zero when over. */
    val left: Long get() = amount - spent
    val over: Boolean get() = left < 0

    /** How much of it is used, from 0 to 1. */
    val used: Float get() = (spent.toDouble() / amount).coerceIn(0.0, 1.0).toFloat()
}

data class Budgets(val month: YearMonth, val rows: List<BudgetState>) {
    /** Below zero when all of them together are over. */
    val left: Long get() = rows.sumOf { it.left }
}

/**
 * The budgets of the month [today] is in. What is over comes first. An installment counts only this month's
 * share, whichever month it was bought in. Nothing is carried over from the month before.
 */
fun Book.budgets(today: LocalDate): Budgets {
    val month = YearMonth.from(today)
    val byId = accounts.associateBy { it.id }
    val rows = plans.budgets.mapNotNull { budget ->
        val category = byId[budget.categoryId] ?: return@mapNotNull null
        val spent = ledger.spending(month, SpendingView.MONTHLY_SHARE, Account(category.id, category.kind))
        BudgetState(category, budget.amount, spent)
    }
    return Budgets(month, rows.sortedBy { !it.over })
}

/** The categories a new budget can be for: showing, and without one yet. */
fun Book.unbudgeted(): List<AccountRow> {
    val taken = plans.budgets.map { it.categoryId }.toSet()
    return accounts.filter { it.kind == AccountKind.EXPENSE && !it.hidden && it.id !in taken }
}

/** A budget as typed. */
data class BudgetDraft(
    val categoryId: Long? = null,
    val amount: String = "",
    /** One that is already there, so its category is settled. */
    val saved: Boolean = false,
) : Serializable {

    /** Throws [IllegalArgumentException] with a message to show. */
    fun save(store: Store): Undoable {
        val category = requireNotNull(categoryId) { "Choose a category." }
        return store.setBudget(category, requireNotNull(parseCentavos(amount)) { "Type the amount like 1,250.50." })
    }
}

fun BudgetState.toDraft() = BudgetDraft(category.id, plainAmount(amount), saved = true)
