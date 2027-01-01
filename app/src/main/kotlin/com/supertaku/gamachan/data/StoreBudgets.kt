package com.supertaku.gamachan.data

import com.supertaku.gamachan.budgets.open
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.time.LocalDate

// What the store saves: budgets.

/**
 * Adds a budget, or changes the one with the same id: for each month, for each payday, or for some days only. A category can have more
 * than one, each with a name of its own.
 */
fun Store.saveBudget(budget: BudgetRow, today: LocalDate = LocalDate.now()): BudgetChange = database.runInTransaction<BudgetChange> {
    val none = budget.categoryId == NO_BUDGET
    require(none || category(budget.categoryId).kind == AccountKind.EXPENSE) { "Only spending has a budget." }
    require(!none || budget.name.isBlank() && budget.startsOn == null && budget.endsOn == null) { "None is for all the time." }
    demand(budget.amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
    val schedule = settings().paySchedule
    require(!budget.eachPayday || schedule !is PaySchedule.Irregular || schedule.dates.isNotEmpty()) {
        "Add your next pay date first, in the calendar."
    }
    val first = budget.startsOn
    val last = budget.endsOn
    if (first != null && last != null) {
        require(last >= first) { "The last day has to be after the first." }
        require(last >= today.toEpochDay()) { "Pick a last day that is still to come." }
    }
    val saved = dao.budgets()
    val before = saved.find { it.id == budget.id }
    require(budget.id == 0L || before != null) { "That budget is not saved" }
    // The name of one that is over can be used again.
    val all = saved.open(today)
    val row = if (none) budget.copy(name = "") else budget.copy(name = usedName(budget))
    demand(all.none { it.id != row.id && it.categoryId == row.categoryId && it.name.equals(row.name, ignoreCase = true) }, Spot.NAME) {
        if (none) "None has a limit already." else if (row.name.isEmpty()) "This category has a budget already. Give this one a name." else "Another budget here has that name."
    }
    if (before == null) {
        BudgetChange(dao.insert(row), null)
    } else {
        dao.update(row)
        BudgetChange(row.id, before)
    }
}

// The category's own name is the same as none.
private fun Store.usedName(budget: BudgetRow): String {
    val typed = budget.name.trim()
    return if (typed.equals(category(budget.categoryId).name.trim(), ignoreCase = true)) "" else typed
}

/** The category and its entries stay. */
fun Store.removeBudget(id: Long): BudgetChange = database.runInTransaction<BudgetChange> {
    val before = requireNotNull(dao.budgets().find { it.id == id }) { "That budget is not saved" }
    dao.deleteBudget(id)
    BudgetChange(id, before)
}

/** The budget with this id as it was [before], or gone if there was none. */
internal fun Store.putBudget(id: Long, before: BudgetRow?) {
    when {
        before == null -> dao.deleteBudget(id)
        dao.budgets().any { it.id == id } -> dao.update(before)
        else -> dao.insert(before)
    }
}
