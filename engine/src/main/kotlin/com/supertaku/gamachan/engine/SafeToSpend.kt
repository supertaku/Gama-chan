package com.supertaku.gamachan.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A planned bill, family support or debt repayment. Keep it listed after it is
 * paid, with [confirmedAs] set to the transaction that paid it in full or charged it to a card. That stops
 * it being counted twice, and keeps it out of usual spending. [setAside] is the money put aside for it so far.
 */
data class Commitment(
    val item: PlannedItem,
    val confirmedAs: Long? = null,
    val setAside: List<SetAside> = emptyList(),
)

/** Money already set aside for a goal or a planned payment, and the account it sits in. */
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

    /** There is [amount] too little to get to [payday], the cushion with it. The owner is shown zero. */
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
    /** Set aside in the accounts for spending for payments due on [payday] or after it. */
    val laterBills: Long = 0,
) {
    /** What is left after all of it. Below zero when short, and then nothing is safe to spend. */
    val left: Long =
        listOf(money, -bills, -family, -loans, -cardDebt, -installments, -goals, -cushion, -laterBills).total()

    /** What is still needed before [payday] for what is due. The cushion is no one's to be paid, so it goes first. */
    val toReady: Long get() = maxOf(0L, -left - cushion)

    /** What is there of the cushion once everything else is taken off. */
    val cushionKept: Long get() = (left + cushion).coerceIn(0L, cushion)

    /** There is no money to spend from yet, only things to pay. */
    val noMoneyYet: Boolean get() = money == 0L && left < 0
}

fun Ledger.safeToSpend(budget: Budget, today: LocalDate): SafeToSpend {
    val parts = safeToSpendParts(budget, today) ?: return SafeToSpend.NoPayday
    if (parts.left < 0) return SafeToSpend.Short(-parts.left, parts.payday)
    val days = ChronoUnit.DAYS.between(today, parts.payday)
    return SafeToSpend.Enough(parts.left, parts.left / days, days, parts.payday)
}

/** Null when there is no payday ahead to count up to. With [until] it counts up to that day instead. */
fun Ledger.safeToSpendParts(budget: Budget, today: LocalDate, until: LocalDate? = null): SafeToSpendParts? {
    val payday = until ?: budget.paydays.next(this, today)?.date ?: return null
    // Anything dated after today has not happened yet.
    val soFar = transactions.filter { it.date <= today }

    val money = soFar.flatMap { it.postings }
        .filter { it.account in budget.spendingAccounts }
        .map { it.amount }.total()
    // "Before payday" leaves out what is due on payday, and takes in everything overdue.
    val (due, later) = budget.commitments
        .filter { !recorded(it.confirmedAs, today) }
        .partition { it.item.date < payday }
    val (repayments, planned) = due.partition { it.item.event is Event.Repay }
    val (family, bills) = planned.partition { it.item.event.plannedCategory() in budget.familyCategories }
    val cards = cardsDue(soFar, budget.cardDueDays, today, payday)
    // Goal money held outside the spending accounts is not in the total, so it is not taken off again.
    val setAside = budget.setAside.filter { it.account in budget.spendingAccounts }.map { it.amount }.total()
    val goalPlans = budget.goalPlans.filter { it.date < payday }.map { it.amount }.total()

    return SafeToSpendParts(
        payday = payday,
        money = money,
        bills = bills.map { it.takenFrom(budget.spendingAccounts) }.total(),
        family = family.map { it.takenFrom(budget.spendingAccounts) }.total(),
        loans = takenForLoans(repayments, budget.spendingAccounts, soFar),
        cardDebt = cards.map { it.purchases }.total(),
        installments = cards.map { it.shares }.total(),
        goals = listOf(setAside, goalPlans).total(),
        cushion = budget.cushion,
        laterBills = later.map { it.heldIn(budget.spendingAccounts) }.total(),
    )
}

/** What is set aside for this payment in the accounts for spending. */
internal fun Commitment.heldIn(spending: Set<Account>): Long =
    setAside.filter { it.account in spending }.map { it.amount }.total()

/**
 * What paying this takes from the accounts for spending. Money set aside for it elsewhere is not in their total,
 * so it is left out, and all that is set aside in them is taken, even if that is more than the payment.
 */
internal fun Commitment.takenFrom(spending: Set<Account>, needed: Long = item.event.moneyNeeded()): Long {
    val here = heldIn(spending)
    val elsewhere = setAside.map { it.amount }.total() - here
    return maxOf(here, needed - elsewhere)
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
    // Only the interest. The principal is limited per lender, in Owed.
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

/**
 * What is still owed to each lender as planned repayments use it up, the earliest first. Together they never come to
 * more than is owed today, so a part payment made early is not taken off a second time.
 */
internal class Owed(private val soFar: List<Transaction>) {
    private val left = HashMap<Account, Long>()

    /** The principal of [repay] that is still owed. */
    fun principalOf(repay: Event.Repay): Long {
        val owed = left.getOrPut(repay.lender) {
            -soFar.flatMap { it.postings }.filter { it.account == repay.lender }.map { it.amount }.total()
        }
        val principal = maxOf(0L, minOf(repay.principal, owed))
        left[repay.lender] = owed - principal
        return principal
    }
}

private fun takenForLoans(repayments: List<Commitment>, spending: Set<Account>, soFar: List<Transaction>): Long {
    val owed = Owed(soFar)
    return repayments.sortedBy { it.item.date }.map {
        val event = it.item.event as Event.Repay
        it.takenFrom(spending, Math.addExact(event.moneyNeeded(), owed.principalOf(event)))
    }.total()
}

// What each card has due before [payday]: its normal purchases in full and the shares due by then.
private fun cardsDue(
    soFar: List<Transaction>,
    dueDays: Map<Account, Int>,
    today: LocalDate,
    payday: LocalDate,
): List<CardDebt> =
    soFar.flatMap { it.postings }
        .map { it.account }
        .filter { it.kind.isCard }
        .distinct()
        .map { card -> debtOnCard(soFar, card, dueDays[card] ?: 1, today, payday.minusDays(1)) }
