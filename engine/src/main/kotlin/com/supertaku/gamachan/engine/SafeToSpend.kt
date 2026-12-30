package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A planned bill, family support or debt repayment. Keep it listed after it is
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
    /** The expense categories shown as family support instead of bills. They change no total. */
    val familyCategories: Set<Account> = emptySet(),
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

/**
 * How safe to spend was worked out: [money] in the accounts for spending, then each amount taken off it.
 * Only [money] can be below zero.
 */
data class SafeToSpendParts(
    val payday: LocalDate,
    val money: Long,
    val bills: Long,
    val family: Long,
    /** Planned loan repayments, with their interest. */
    val loans: Long,
    /** Unpaid card debt that is not part of an installment. */
    val cardDebt: Long,
    /** Unpaid installment shares, overdue or due before [payday]. */
    val installments: Long,
    /** Set aside for goals in the accounts for spending, and still planned for them before [payday]. */
    val goals: Long,
    val cushion: Long,
) {
    /** What is safe to spend. Below zero when short. */
    val left: Long =
        listOf(money, -bills, -family, -loans, -cardDebt, -installments, -goals, -cushion).total()
}

fun Ledger.safeToSpend(budget: Budget, today: LocalDate): SafeToSpend {
    val parts = safeToSpendParts(budget, today) ?: return SafeToSpend.NoPayday
    if (parts.left < 0) return SafeToSpend.Short(-parts.left, parts.payday)
    val days = ChronoUnit.DAYS.between(today, parts.payday)
    return SafeToSpend.Enough(parts.left, parts.left / days, days, parts.payday)
}

/** Null when there is no payday ahead to count up to. */
fun Ledger.safeToSpendParts(budget: Budget, today: LocalDate): SafeToSpendParts? {
    val payday = budget.paydays.next(this, today)?.date ?: return null
    // Anything dated after today has not happened yet.
    val soFar = transactions.filter { it.date <= today }

    val money = soFar.flatMap { it.postings }
        .filter { it.account in budget.spendingAccounts }
        .map { it.amount }.total()
    // "Before payday" leaves out what is due on payday, and takes in everything overdue.
    val due = budget.commitments
        .filter { it.item.date < payday && !recorded(it.confirmedAs, today) }
        .map { it.item.event }
    val (repayments, planned) = due.partition { it is Event.Repay }
    val (family, bills) = planned.partition { it.plannedCategory() in budget.familyCategories }
    val cards = cardsDue(soFar, budget.cardDueDays, today, payday)
    // Goal money held outside the spending accounts is not in the total, so it is not taken off again.
    val setAside = budget.setAside.filter { it.account in budget.spendingAccounts }.map { it.amount }.total()
    val goalPlans = budget.goalPlans.filter { it.date < payday }.map { it.amount }.total()

    return SafeToSpendParts(
        payday = payday,
        money = money,
        bills = bills.map { it.moneyNeeded() }.total(),
        family = family.map { it.moneyNeeded() }.total(),
        loans = listOf(repayments.map { it.moneyNeeded() }.total(), principalDue(due, soFar)).total(),
        cardDebt = cards.map { it.purchases }.total(),
        installments = cards.map { it.shares }.total(),
        goals = listOf(setAside, goalPlans).total(),
        cushion = budget.cushion,
    )
}

private fun Event.plannedCategory(): Account? = when (this) {
    is Event.Expense -> category
    is Event.CardPurchase -> category
    is Event.CardCharge -> category
    else -> null
}

/** True if transaction [id] is in the ledger and dated [today] or earlier. */
internal fun Ledger.recorded(id: Long?, today: LocalDate): Boolean =
    id != null && transactions.any { it.id == id && it.date <= today }

internal fun Iterable<Long>.total(): Long = fold(0L) { sum, amount -> Math.addExact(sum, amount) }

// Money a planned item will use up. A card payment is 0 because the card debt is already counted.
internal fun Event.moneyNeeded(): Long = when (this) {
    is Event.Expense -> amount
    is Event.CardPurchase -> amount
    is Event.CardCharge -> amount
    // Only the interest. The principal is limited per lender, in principalDue.
    is Event.Repay -> interest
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

// What each card has due before [payday]: its normal purchases in full and the shares due by then.
private fun cardsDue(
    soFar: List<Transaction>,
    dueDays: Map<Account, Int>,
    today: LocalDate,
    payday: LocalDate,
): List<CardDebt> =
    soFar.flatMap { it.postings }
        .map { it.account }
        .filter { it.kind == AccountKind.CREDIT_CARD }
        .distinct()
        .map { card -> debtOnCard(soFar, card, dueDays[card] ?: 1, today, payday.minusDays(1)) }
