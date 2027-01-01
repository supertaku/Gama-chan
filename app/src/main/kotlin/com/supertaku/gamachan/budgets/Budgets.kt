package com.supertaku.gamachan.budgets

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.BudgetRow
import com.supertaku.gamachan.data.NO_BUDGET
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.data.isRandom
import com.supertaku.gamachan.data.saveBudget
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.paydays
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for budgets: nothing here saves anything until Save, and nothing here knows about screens.

/** A budget and what was spent of it this month, or for one of each payday since the last one. */
data class BudgetState(val budget: BudgetRow, val category: AccountRow, val spent: Long) {
    /** What it is for, which without a name of its own is the category. */
    val name: String get() = budget.name.ifEmpty { category.name }
    val amount: Long get() = budget.amount
    val eachPayday: Boolean get() = budget.eachPayday

    /** Below zero when over. */
    val left: Long get() = amount - spent
    val over: Boolean get() = left < 0

    /** How much of it is still there, from 1 when nothing is spent to 0. */
    val full: Float get() = (left.toDouble() / amount).coerceIn(0.0, 1.0).toFloat()
}

/** What the budget for all that is in no other one is called. */
const val RANDOM = "Random"

/** Stands where the category of a budget does, for [RANDOM]. It is never saved. */
val NONE_CATEGORY = AccountRow(id = NO_BUDGET, kind = AccountKind.EXPENSE, name = RANDOM)

val BudgetRow.isNone: Boolean get() = categoryId == NO_BUDGET

/** Whether it is for some days only, and gone after them. */
val BudgetRow.someDays: Boolean get() = startsOn != null && endsOn != null

/** Whether spending on [date] can count in it. */
fun BudgetRow.covers(date: LocalDate): Boolean =
    startsOn == null || endsOn == null || date.toEpochDay() in startsOn..endsOn

/** Those that are not over yet. One that starts later is among them. */
fun List<BudgetRow>.open(today: LocalDate): List<BudgetRow> = filter { it.endsOn == null || it.endsOn >= today.toEpochDay() }

/** The days a payday budget is for: a payday to the day before the next. */
data class PayPeriod(
    val from: LocalDate,
    /** The last day, or null when no payday is known after it. */
    val to: LocalDate?,
)

/** [period] is null when there is no payday to count from. */
data class Budgets(
    val today: LocalDate,
    val period: PayPeriod?,
    val rows: List<BudgetState>,
    /** What was spent in no budget, while that has no limit and so is not in [rows]. Its amount is then zero. */
    val none: BudgetState? = null,
) {
    val month: YearMonth get() = YearMonth.from(today)
    val monthly: List<BudgetState> get() = rows.filter { !it.eachPayday && !it.budget.someDays }
    val someDays: List<BudgetState> get() = rows.filter { it.budget.someDays }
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
 * The budgets of the month and the pay period [today] is in. What is over comes first. Bills and installments count
 * in none of them: they are taken off safe to spend before anything is left to budget. Nothing is carried over from
 * the time before.
 */
fun Book.budgets(today: LocalDate): Budgets {
    val month = YearMonth.from(today)
    val period = payPeriod(today)
    val byId = accounts.associateBy { it.id }
    val spending = budgetSpending()
    val rows = plans.budgets.open(today).mapNotNull { budget ->
        val category = (if (budget.isNone) NONE_CATEGORY else byId[budget.categoryId]) ?: return@mapNotNull null
        // Without a payday to count from, the month has to do.
        val from = budget.startsOn?.let(LocalDate::ofEpochDay) ?: period?.from?.takeIf { budget.eachPayday } ?: month.atDay(1)
        val spent = spending.filter { it.budgetId == budget.id && it.date >= from && it.date <= today }.sumOf { it.amount }
        BudgetState(budget, category, spent)
    }
    val none = if (rows.any { it.budget.isNone }) {
        null
    } else {
        val from = period?.from ?: month.atDay(1)
        val spent = spending.filter { it.budgetId == NO_BUDGET && it.date >= from && it.date <= today }.sumOf { it.amount }
        BudgetState(BudgetRow(categoryId = NO_BUDGET, amount = 0, eachPayday = period != null), NONE_CATEGORY, spent)
    }
    return Budgets(today, period, rows.sortedWith(compareBy({ !it.over }, { it.budget.isNone })), none)
}

/** Something that counts in a budget. Below zero for money that came back. */
private data class Counted(val budgetId: Long, val date: LocalDate, val amount: Long)

private fun Book.budgetSpending(): List<Counted> {
    val none = plans.budgets.find { it.isNone }?.id ?: NO_BUDGET
    val planned = plans.settled.mapNotNull { it.transactionId }.toSet()
    return entries
        .filter { it.transaction.id !in planned && it.transaction.event !is Event.Installment }
        .flatMap { entry ->
            val date = entry.transaction.date
            val event = entry.transaction.event
            // Fees, a balance that is set right and a loan given up are in None no more than bills are.
            val bought = event is Event.Expense || event is Event.CardPurchase || event is Event.Refund
            entry.transaction.postings.mapNotNull { posting ->
                val budget = plans.budgets.of(posting.account.id, entry.budgetId, date)?.id
                    ?: none.takeIf { bought && posting.account.kind == AccountKind.EXPENSE }
                budget?.let { Counted(it, date, posting.amount) }
            }
        }
}

/**
 * The budget that spending on a category counts in. [said] is what the owner picked for the entry, or null when it
 * was never asked: then it is the oldest budget of the category, which is the only one there was at the time.
 */
internal fun List<BudgetRow>.of(categoryId: Long, said: Long?, date: LocalDate): BudgetRow? {
    val own = filter { it.categoryId == categoryId && it.covers(date) }
    return when (said) {
        null -> own.minByOrNull { it.id }
        NO_BUDGET -> null
        // One that is gone was part of its category, so only a budget of the whole category still counts it.
        else -> own.find { it.id == said } ?: own.find { it.name.isEmpty() }
    }
}

/** What was already spent of the budget being typed, in the period it would have. Null until its category is picked. */
fun Book.spentSoFar(draft: BudgetDraft, today: LocalDate): Long? {
    val categoryId = draft.categoryId ?: return null
    // A new one is the newest, so what counts in another budget of the category already does not count here too.
    val id = if (draft.id == 0L) Long.MAX_VALUE else draft.id
    val typed = BudgetRow(id, categoryId, draft.name.trim(), amount = 1, draft.eachPayday && !draft.someDays, draft.startsOn, draft.endsOn)
    val others = plans.budgets.filter { it.id != id }
    return trying(plans.copy(budgets = others + typed)).budgets(today).rows.find { it.budget.id == id }?.spent
}

/**
 * The budgets this entry may count in when the owner has to say which: only with more than one of its category.
 * Bills and installments count in none.
 */
fun List<BudgetRow>.choicesFor(draft: EntryDraft): List<BudgetRow> {
    val spends = draft.type == EntryType.EXPENSE && !draft.installment || draft.type == EntryType.REFUND
    if (!spends || draft.categoryId == null) return emptyList()
    val date = LocalDate.ofEpochDay(draft.date)
    return filter { it.categoryId == draft.categoryId && it.covers(date) }.takeIf { it.size > 1 }.orEmpty()
}

/** Whether it still has to be said which budget this entry counts in. A saved one that never said so has its answer. */
fun List<BudgetRow>.unclearFor(draft: EntryDraft): Boolean {
    val choices = choicesFor(draft)
    return choices.isNotEmpty() && draft.id == null && draft.budgetId != NO_BUDGET && choices.none { it.id == draft.budgetId }
}

/** The budget to save with this entry, or null when none was said for the category it has now. */
fun List<BudgetRow>.saidFor(draft: EntryDraft): Long? =
    draft.budgetId?.takeIf { said ->
        said == NO_BUDGET || any { it.id == said && it.categoryId == draft.categoryId }
    }

/** What safe to spend is made up of, once the budgets have their part of it. */
data class Slices(
    /** The budgets with anything left. */
    val budgets: List<BudgetState>,
    /** What is safe to spend and in no budget. Below zero when the budgets come to more than there is. */
    val rest: Long,
)

/** How what is [safe] to spend is divided over the budgets, or null when there are none. */
fun Budgets.slice(safe: Long): Slices? {
    val started = rows.filter { it.budget.startsOn == null || it.budget.startsOn <= today.toEpochDay() }
    if (started.isEmpty()) return null
    val open = started.filter { it.left > 0 }
    return Slices(open, safe - open.sumOf { it.left })
}

/** How much of what is safe to spend a budget can still have. */
data class BudgetRoom(
    /** Safe to spend, less what is left in the other budgets. Below zero when they already come to more. */
    val free: Long,
    /** What would be left in this one, after what is spent of it already. */
    val takes: Long,
    /** It asks for more than there is, and for more than it did before. It can be saved all the same. */
    val over: Boolean,
)

/** What is safe to spend, as it is shown: never below zero. Null when there is no payday to count up to. */
fun Book.safeNow(today: LocalDate): Long? = when (val now = ledger.safeToSpend(budget(today), today)) {
    is SafeToSpend.Enough -> now.amount
    is SafeToSpend.Short -> 0L
    SafeToSpend.NoPayday -> null
}

/** Null for a budget that has not started, and when there is no payday to say what is safe to spend. */
fun Book.roomFor(draft: BudgetDraft, today: LocalDate): BudgetRoom? {
    if (draft.startsOn != null && draft.startsOn > today.toEpochDay()) return null
    val safe = safeNow(today) ?: return null
    val started = budgets(today).slice(safe)?.budgets.orEmpty()
    val free = safe - started.filter { it.budget.id != draft.id }.sumOf { it.left }
    val takes = maxOf(0L, (parseCentavos(draft.amount) ?: 0L) - (spentSoFar(draft, today) ?: 0L))
    val before = started.find { it.budget.id == draft.id }?.left ?: 0L
    return BudgetRoom(free, takes, over = takes > maxOf(free, before))
}

/** The categories a budget can be for. Bills are paid before there is anything to budget, so not that one. What has no category is in [RANDOM]. */
fun Book.budgetCategories(): List<AccountRow> =
    accounts.filter { it.kind == AccountKind.EXPENSE && !it.hidden && !it.isStarter("Bills") && !it.isRandom }

/** A budget as typed. */
data class BudgetDraft(
    /** 0 for a new one. */
    val id: Long = 0,
    val categoryId: Long? = null,
    /** What it is for. Empty for the category itself. */
    val name: String = "",
    val amount: String = "",
    val eachPayday: Boolean = true,
    /** For some days only: the first and the last, as days since 1970-01-01. */
    val startsOn: Long? = null,
    val endsOn: Long? = null,
) : Serializable {
    val someDays: Boolean get() = startsOn != null && endsOn != null
    val saved: Boolean get() = id != 0L
    val isNone: Boolean get() = categoryId == NO_BUDGET

    /** Throws [IllegalArgumentException] with a message to show. */
    fun save(store: Store, today: LocalDate = LocalDate.now()): Undoable {
        val category = demandNotNull(categoryId, Spot.CATEGORY) { "Choose a category." }
        val cents = demandNotNull(parseCentavos(amount), Spot.AMOUNT) { "Type the amount like 1,250.50." }
        return store.saveBudget(BudgetRow(id, category, name, cents, eachPayday && !someDays, startsOn, endsOn), today)
    }
}

/** A new budget, for each payday unless none is known to count from. */
fun Book.newBudget(today: LocalDate) = BudgetDraft(eachPayday = payPeriod(today) != null)

fun BudgetState.toDraft() = BudgetDraft(budget.id, category.id, budget.name, if (amount == 0L) "" else plainAmount(amount), eachPayday, budget.startsOn, budget.endsOn)
