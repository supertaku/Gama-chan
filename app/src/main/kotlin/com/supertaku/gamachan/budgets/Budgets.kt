package com.supertaku.gamachan.budgets

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SpendingView
import com.supertaku.gamachan.engine.spendingBetween
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.paydays
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for budgets: nothing here saves anything until Save, and nothing here knows about screens.

/** A category's budget for this month, or with [eachPayday] for the days until the next payday. */
data class BudgetState(
    val category: AccountRow,
    val amount: Long,
    val spent: Long,
    val eachPayday: Boolean = false,
) {
    /** Below zero when over. */
    val left: Long get() = amount - spent
    val over: Boolean get() = left < 0

    /** How much of it is used, from 0 to 1. */
    val used: Float get() = (spent.toDouble() / amount).coerceIn(0.0, 1.0).toFloat()
}

/** The days a payday budget is for: a payday to the day before the next. */
data class PayPeriod(
    val from: LocalDate,
    /** The last day, or null when no payday is known after it. */
    val to: LocalDate?,
)

/** [period] is null when there is no payday to count from. */
data class Budgets(val month: YearMonth, val period: PayPeriod?, val rows: List<BudgetState>) {
    val monthly: List<BudgetState> get() = rows.filter { !it.eachPayday }
    val eachPayday: List<BudgetState> get() = rows.filter { it.eachPayday }
}

/**
 * The pay period [today] is in, by date alone: a payday that is late or not confirmed starts it all the same.
 * Null when pay is irregular and no date is known.
 */
fun Book.payPeriod(today: LocalDate): PayPeriod? {
    val paydays = paydays()
    val last = paydays.between(today.minusDays(FAR_DAYS), today).lastOrNull()?.date
    val next = paydays.between(today.plusDays(1), today.plusDays(FAR_DAYS)).firstOrNull()?.date
    if (last == null && next == null) return null
    return PayPeriod(last ?: settings.recordsSince ?: today.withDayOfMonth(1), next?.minusDays(1))
}

/** What is left of all of them together. Below zero when they are over. */
val List<BudgetState>.left: Long get() = sumOf { it.left }

/** What [amount] each payday comes to in a month, or null when pay is irregular. */
fun PaySchedule.inAMonth(amount: Long): Long? = when (this) {
    is PaySchedule.Monthly -> amount * days.size
    is PaySchedule.Weekly -> amount * WEEKS / MONTHS
    is PaySchedule.Irregular -> null
}

private const val WEEKS = 52
private const val MONTHS = 12

/**
 * The budgets of the month and the pay period [today] is in. What is over comes first. An installment counts
 * only the share of that time, whenever it was bought. Nothing is carried over from the time before.
 */
fun Book.budgets(today: LocalDate): Budgets {
    val month = YearMonth.from(today)
    val period = payPeriod(today)
    val byId = accounts.associateBy { it.id }
    val dueDays = accounts.filter { it.kind.isCard }
        .mapNotNull { card -> card.dueDay?.let { Account(card.id, card.kind) to it } }.toMap()
    val rows = plans.budgets.mapNotNull { budget ->
        val category = byId[budget.categoryId] ?: return@mapNotNull null
        val account = Account(category.id, category.kind)
        // Without a payday to count from, the month has to do.
        val spent = if (budget.eachPayday && period != null) {
            ledger.spendingBetween(period.from, period.to ?: today, account, dueDays)
        } else {
            ledger.spending(month, SpendingView.MONTHLY_SHARE, account)
        }
        BudgetState(category, budget.amount, spent, budget.eachPayday)
    }
    return Budgets(month, period, rows.sortedBy { !it.over })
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
    val eachPayday: Boolean = false,
    /** One that is already there, so its category is settled. */
    val saved: Boolean = false,
) : Serializable {

    /** Throws [IllegalArgumentException] with a message to show. */
    fun save(store: Store): Undoable {
        val category = demandNotNull(categoryId, Spot.CATEGORY) { "Choose a category." }
        val cents = demandNotNull(parseCentavos(amount), Spot.AMOUNT) { "Type the amount like 1,250.50." }
        return store.setBudget(category, cents, eachPayday)
    }
}

fun BudgetState.toDraft() = BudgetDraft(category.id, plainAmount(amount), eachPayday, saved = true)
