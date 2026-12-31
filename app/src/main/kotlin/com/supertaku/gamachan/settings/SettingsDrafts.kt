package com.supertaku.gamachan.settings

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.CategoryUse
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.Settings
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addCategory
import com.supertaku.gamachan.data.changeCategory
import com.supertaku.gamachan.data.changeCushion
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.changeUsualPay
import com.supertaku.gamachan.data.demand
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.goals.SAVINGS
import com.supertaku.gamachan.goals.savingsGoal
import com.supertaku.gamachan.history.named
import com.supertaku.gamachan.setup.PayChoice
import com.supertaku.gamachan.setup.SetupDraft
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

// What the settings have typed into them. Nothing is saved from any of these until Save.

/** The payday fields of first-run setup, filled in from what is saved. */
fun Settings.toPayDraft(): SetupDraft = when (val schedule = paySchedule) {
    is PaySchedule.Irregular -> SetupDraft(pay = PayChoice.IRREGULAR)
    is PaySchedule.Weekly -> SetupDraft(pay = PayChoice.WEEKLY, weekday = schedule.day)
    is PaySchedule.Monthly -> SetupDraft(pay = PayChoice.MONTHLY, monthDays = schedule.days)
}.copy(usualPay = usualPay?.let(::plainAmount).orEmpty())

/** The same in the setup, which also asks what to save each payday. */
fun Book.toSetupPay(): SetupDraft =
    settings.toPayDraft().copy(savings = savingsGoal()?.goal?.perPayday?.let(::plainAmount).orEmpty())

/** Throws [IllegalArgumentException] with a message to show. */
fun SetupDraft.savePayday(store: Store, today: LocalDate = LocalDate.now()) {
    require(payProblem() == null) { "Tap at least one payday." }
    val usual = demandNotNull(parseCentavos(usualPay), Spot.USUAL_PAY) { "Type the amount like 1,250.50, or leave it empty." }
    val each = demandNotNull(parseCentavos(savings.orEmpty()), Spot.EACH_PAYDAY) { "Type the amount like 1,250.50, or leave it empty." }
    demand(usual == 0L || each <= usual, Spot.EACH_PAYDAY) { "That is more than your usual pay." }
    store.together {
        store.changeSchedule(paySchedule(), today)
        store.changeUsualPay(usual.takeIf { it > 0 })
        if (savings != null) store.saveEachPayday(each.takeIf { it > 0 }, today)
    }
}

/** Throws [IllegalArgumentException] with a message to show. A blank cushion is none. */
fun saveCushion(typed: String, store: Store) =
    store.changeCushion(requireNotNull(parseCentavos(typed)) { "Type the amount like 1,250.50." })

/** Plans [amount] for Savings on each payday. One planned by a date is left as it is. */
private fun Store.saveEachPayday(amount: Long?, today: LocalDate) {
    val goal = snapshot().savingsGoal()?.goal
    if (goal == null && amount != null) saveGoal(GoalRow(name = SAVINGS, target = 0, perPayday = amount), today)
    if (goal != null && goal.perPayday != amount) saveGoal(goal.copy(perPayday = amount), today)
}

/** The cushion as the form starts with it. */
fun cushionText(cushion: Long): String = if (cushion == 0L) "" else plainAmount(cushion)

/** A day of the month as it is said, such as "15th". */
fun ordinal(day: Int): String = day.toString() + when {
    day in 11..13 -> "th"
    day % 10 == 1 -> "st"
    day % 10 == 2 -> "nd"
    day % 10 == 3 -> "rd"
    else -> "th"
}

/** The records and plans that would move if this category were deleted, and whether a budget would go. */
fun Book.useOf(category: AccountRow) = CategoryUse(
    entries = entries.count { entry -> entry.transaction.event.named().any { it.id == category.id } },
    bills = plans.planned.count { it.categoryId == category.id },
    budget = plans.budgets.any { it.categoryId == category.id },
)

/** A category as typed. */
data class CategoryDraft(
    /** 0 for a new one. */
    val id: Long = 0,
    val name: String = "",
    val income: Boolean = false,
    /** Kept out of usual spending, like bills. Only for spending. */
    val fixed: Boolean = false,
) : Serializable {

    fun save(store: Store) {
        if (id != 0L) return store.changeCategory(id, name, fixed)
        store.addCategory(if (income) AccountKind.INCOME else AccountKind.EXPENSE, name, fixed)
    }
}

fun AccountRow.toCategoryDraft() = CategoryDraft(id, name, kind == AccountKind.INCOME, neverFlexible)
