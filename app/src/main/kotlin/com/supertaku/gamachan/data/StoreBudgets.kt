package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule

// What the store saves: budgets.

/** Sets the budget of a category, or changes it: for each month, or with [eachPayday] for each payday. */
fun Store.setBudget(categoryId: Long, amount: Long, eachPayday: Boolean = false): BudgetChange =
    database.runInTransaction<BudgetChange> {
        require(category(categoryId).kind == AccountKind.EXPENSE) { "Only spending has a budget." }
        demand(amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
        val schedule = settings().paySchedule
        require(!eachPayday || schedule !is PaySchedule.Irregular || schedule.dates.isNotEmpty()) {
            "Add a pay date first, in Plan, Upcoming."
        }
        val before = budget(categoryId)
        putBudget(categoryId, BudgetRow(categoryId, amount, eachPayday))
        BudgetChange(categoryId, before)
    }

/** The category and its entries stay. */
fun Store.removeBudget(categoryId: Long): BudgetChange = database.runInTransaction<BudgetChange> {
    val before = budget(categoryId)
    putBudget(categoryId, null)
    BudgetChange(categoryId, before)
}

internal fun Store.budget(categoryId: Long): BudgetRow? = dao.budgets().find { it.categoryId == categoryId }

internal fun Store.putBudget(categoryId: Long, budget: BudgetRow?) {
    if (budget == null) dao.deleteBudget(categoryId) else dao.save(budget)
}
