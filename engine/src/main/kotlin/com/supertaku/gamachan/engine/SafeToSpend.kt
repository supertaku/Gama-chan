package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * A planned bill, family support, debt repayment or paluwagan contribution. Keep it listed after it is
 * paid, with [confirmedAs] set to the transaction that paid it in full or charged it to a card. That stops
 * it being counted twice, and keeps it out of usual spending.
 */
data class Commitment(val item: PlannedItem, val confirmedAs: Long? = null)

/** Money already set aside for a goal, and the account it sits in. */
data class SetAside(val account: Account, val amount: Long) {
    init {
        require(amount >= 0) { "Money set aside cannot be negative" }
    }
}

/** An amount still planned for a goal. Once it is set aside, list it as [SetAside] instead. */
data class GoalPlan(val date: LocalDate, val amount: Long) {
    init {
        require(amount >= 0) { "A planned amount cannot be negative" }
    }
}

/** What the owner has set up, besides the transactions. */
data class Budget(
    /** The cash, bank and e-wallet accounts marked "for spending". */
    val spendingAccounts: Set<Account>,
    val paydays: Paydays = Paydays(),
    val commitments: List<Commitment> = emptyList(),
    val setAside: List<SetAside> = emptyList(),
    val goalPlans: List<GoalPlan> = emptyList(),
    /** The day of the month each card's installment share is due. A card not listed is due on the 1st. */
    val cardDueDays: Map<Account, Int> = emptyMap(),
    /** Expense categories that are never flexible spending, such as bills and family support. */
    val fixedCategories: Set<Account> = emptySet(),
    /**
     * The day the owner started recording spending. The app must set this. Without it the oldest
     * transaction is used, so an old-dated entry, such as an installment bought months ago, would
     * make usual spending far too low.
     */
    val recordsSince: LocalDate? = null,
    val cushion: Long = 500_00,
) {
    init {
        require(spendingAccounts.all { it.kind.isMoney }) { "Only cash, bank or e-wallet can be for spending" }
        require(cardDueDays.values.all { it in 1..31 }) { "A due day is from 1 to 31" }
        require(cushion >= 0) { "The cushion cannot be negative" }
    }
}

sealed interface SafeToSpend {
    /** [amount] is zero or more. [days] run from today to the day before [payday]. */
    data class Enough(val amount: Long, val perDay: Long, val days: Long, val payday: LocalDate) : SafeToSpend

    /** There is [amount] too little to get to [payday]. */
    data class Short(val amount: Long, val payday: LocalDate) : SafeToSpend

    /** Pay is irregular and no date is ahead, so there is nothing to count up to. */
    data object NoPayday : SafeToSpend
}

fun Ledger.safeToSpend(budget: Budget, today: LocalDate): SafeToSpend {
    val payday = budget.paydays.next(this, today)?.date ?: return SafeToSpend.NoPayday
    // Anything dated after today has not happened yet.
    val soFar = transactions.filter { it.date <= today }

    val money = soFar.flatMap { it.postings }
        .filter { it.account in budget.spendingAccounts }
        .map { it.amount }.total()
    // "Before payday" leaves out what is due on payday, and takes in everything overdue.
    val due = budget.commitments
        .filter { it.item.date < payday && !recorded(it.confirmedAs, today) }
        .map { it.item.event }
    val commitments = due.map { it.moneyNeeded() }.total()
    val principal = principalDue(due, soFar)
    val cards = cardsDue(soFar, budget.cardDueDays, today, payday)
    // Goal money held outside the spending accounts is not in the total, so it is not taken off again.
    val setAside = budget.setAside.filter { it.account in budget.spendingAccounts }.map { it.amount }.total()
    val goalPlans = budget.goalPlans.filter { it.date < payday }.map { it.amount }.total()

    val left = listOf(money, -commitments, -principal, -cards, -setAside, -goalPlans, -budget.cushion).total()
    if (left < 0) return SafeToSpend.Short(-left, payday)
    val days = ChronoUnit.DAYS.between(today, payday)
    return SafeToSpend.Enough(left, left / days, days, payday)
}

/** True if transaction [id] is in the ledger and dated [today] or earlier. */
internal fun Ledger.recorded(id: Long?, today: LocalDate): Boolean =
    id != null && transactions.any { it.id == id && it.date <= today }

internal fun Iterable<Long>.total(): Long = fold(0L) { sum, amount -> Math.addExact(sum, amount) }

// Money a planned item will use up. A card payment is 0 because the card debt is already counted.
private fun Event.moneyNeeded(): Long = when (this) {
    is Event.Expense -> amount
    is Event.CardPurchase -> amount
    is Event.CardCharge -> amount
    // Only the interest. The principal is limited per lender, in principalDue.
    is Event.Repay -> interest
    is Event.PaluwaganContribution -> amount
    is Event.Income,
    is Event.Transfer,
    is Event.CardPayment,
    is Event.Installment,
    is Event.Refund,
    is Event.Borrow,
    is Event.Lend,
    is Event.Collect,
    is Event.GiveUpLoan,
    is Event.CardPurchaseForSomeone,
    is Event.PaluwaganPayout,
    is Event.BalanceCorrection,
    is Event.OpeningBalance,
    -> 0
}

// The principal of the planned repayments, never more for a lender than is owed to them today.
// So a part payment made early is not taken off a second time.
private fun principalDue(due: List<Event>, soFar: List<Transaction>): Long =
    due.filterIsInstance<Event.Repay>()
        .groupBy({ it.lender }, { it.principal })
        .map { (lender, planned) ->
            val owed = -soFar.flatMap { it.postings }.filter { it.account == lender }.map { it.amount }.total()
            minOf(planned.total(), maxOf(0L, owed))
        }
        .total()

// For each card: all that is owed, less the installment shares not due yet. That leaves the normal
// purchases in full, plus the shares overdue or due before payday, less whatever has been paid.
private fun cardsDue(
    soFar: List<Transaction>,
    dueDays: Map<Account, Int>,
    today: LocalDate,
    payday: LocalDate,
): Long =
    soFar.flatMap { it.postings }
        .filter { it.account.kind == AccountKind.CREDIT_CARD }
        .groupBy({ it.account }, { it.amount })
        .map { (card, amounts) ->
            val notDue = soFar.map { transaction ->
                val event = transaction.event
                if (event is Event.Installment && event.card == card) {
                    event.notDueBefore(today, payday, transaction.date, dueDays[card] ?: 1)
                } else {
                    0L
                }
            }.total()
            // A card paid ahead does not add money, or pay for another card.
            maxOf(0L, -amounts.total() - notDue)
        }
        .total()

// The part of an installment due on [payday] or later. Nothing is, from the day it ended.
private fun Event.Installment.notDueBefore(
    today: LocalDate,
    payday: LocalDate,
    recorded: LocalDate,
    dueDay: Int,
): Long {
    if (endedOn?.let { it <= today } == true) return 0
    val first = firstShareMonth(recorded)
    fun dueIn(month: YearMonth) = month.atDay(minOf(dueDay, month.lengthOfMonth()))
    // A share cannot be due before the purchase. Then every share is due a month later. A running
    // installment was bought before its transaction date, so a share due before that is overdue.
    val wait = if (this is Event.InstallmentPurchase && dueIn(first) < recorded) 1L else 0L
    return (0 until months)
        .map { first.plusMonths(it.toLong()) }
        .filter { dueIn(it.plusMonths(wait)) >= payday }
        // The scheduled share: an end date that has not come yet changes nothing.
        .map { scheduledShare(it, recorded) }
        .total()
}
