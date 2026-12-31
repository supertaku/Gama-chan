package com.supertaku.gamachan.engine

import java.time.LocalDate

/** One day of the guess. [money] is what is left at the end of it. */
data class AheadDay(
    val date: LocalDate,
    val money: Long,
    /** Planned payments, goal money and installment shares taken off on this day. */
    val planned: Long,
    /** Pay expected on this day. Zero when its amount is not known. */
    val pay: Long,
    /** The part of [planned] that no planned payment names: installment shares and goal money. */
    val unnamed: Long = 0,
)

/** A guess of the money in the accounts for spending, day by day. It is never more than a guess. */
data class BalanceAhead(
    /** What is in the accounts for spending now. */
    val money: Long,
    /** Card debt held back from today: all of the normal purchases, and the shares due before [payday]. */
    val cards: Long,
    /** Money already set aside in those accounts, for goals and for payments still to make. */
    val setAside: Long,
    /** Usual spending a day, or zero when there is none. */
    val usual: Long,
    val payday: LocalDate,
    /** From today to the last day, in order. */
    val days: List<AheadDay>,
) {
    /** The first of the lowest days. */
    val lowest: AheadDay get() = days.minBy { it.money }
}

/**
 * The money for spending from today to [end], both included, with [pay] added on [payday] (zero when it is
 * not known). [budget] must list every planned payment still open up to [end].
 *
 * It is worked out the way safe to spend is, so that the two agree: card debt is held back at once, the
 * installment shares of the pay period after [payday] from that day, a planned card payment is not counted
 * again, and a planned repayment never takes more than is still owed. Unlike safe to spend it keeps the
 * cushion in, and takes usual spending off each day, less what was already spent today.
 */
fun Ledger.balanceAhead(budget: Budget, today: LocalDate, end: LocalDate, payday: LocalDate, pay: Long): BalanceAhead {
    require(end >= today) { "The guess cannot end before today" }
    require(pay >= 0) { "Pay cannot be below zero" }
    val soFar = transactions.filter { it.date <= today }

    val money = soFar.flatMap { it.postings }
        .filter { it.account in budget.spendingAccounts }
        .map { it.amount }.total()
    val cardAccounts = soFar.flatMap { it.postings }
        .map { it.account }
        .filter { it.kind.isCard }
        .distinct()

    fun dueBy(by: LocalDate) =
        cardAccounts.map { dueOnCard(soFar, it, budget.cardDueDays[it] ?: 1, today, by) }.total()
    val heldNow = dueBy(minOf(end, payday.minusDays(1)))

    // What leaves on each day. Anything overdue leaves today.
    val leaving = HashMap<LocalDate, Long>()
    val unnamed = HashMap<LocalDate, Long>()
    fun leave(date: LocalDate, amount: Long, into: HashMap<LocalDate, Long> = leaving) {
        if (date <= end && amount != 0L) into.merge(maxOf(date, today), amount, Math::addExact)
    }

    // The shares that safe to spend starts to hold back on payday.
    if (payday <= end) leave(payday, dueBy(end) - heldNow, unnamed)

    val owed = HashMap<Account, Long>()
    budget.commitments
        .filter { !recorded(it.confirmedAs, today) }
        .sortedBy { it.item.date.toEpochDay() }
        .forEach { commitment ->
            val item = commitment.item
            val event = item.event
            // What is set aside for it is held back from the start.
            var amount = commitment.takenFrom(budget.spendingAccounts) - commitment.heldIn(budget.spendingAccounts)
            if (event is Event.Repay && item.date <= end) {
                val left = owed.getOrPut(event.lender) {
                    -soFar.flatMap { it.postings }.filter { it.account == event.lender }.map { it.amount }.total()
                }
                val principal = maxOf(0L, minOf(event.principal, left))
                owed[event.lender] = left - principal
                amount = Math.addExact(amount, principal)
            }
            leave(item.date, amount)
        }
    budget.goalPlans.forEach { leave(it.date, it.amount, unnamed) }

    val setAside = listOf(
        budget.setAside.filter { it.account in budget.spendingAccounts }.map { it.amount }.total(),
        budget.commitments.filter { !recorded(it.confirmedAs, today) }.map { it.heldIn(budget.spendingAccounts) }.total(),
    ).total()
    val usual = usualDailySpending(budget, today) ?: 0L
    // What was already spent today is in the money above.
    val paidBills = budget.commitments.mapNotNull { it.confirmedAs }.toSet()
    val spentToday = soFar.filter { it.date == today && it.id !in paidBills }
        .map { it.flexibleSpending(budget.fixedCategories) }.total()

    var left = money - heldNow - setAside
    val days = generateSequence(today) { it.plusDays(1) }
        .takeWhile { it <= end }
        .map { date ->
            val other = unnamed[date] ?: 0L
            val planned = Math.addExact(leaving[date] ?: 0L, other)
            val received = if (date == payday) pay else 0L
            val spending = if (date == today) (usual - spentToday).coerceIn(0L, usual) else usual
            left = listOf(left, received, -planned, -spending).total()
            AheadDay(date, left, planned, received, other)
        }
        .toList()

    return BalanceAhead(money, heldNow, setAside, usual, payday, days)
}
