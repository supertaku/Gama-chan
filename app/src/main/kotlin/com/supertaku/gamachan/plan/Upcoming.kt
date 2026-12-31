package com.supertaku.gamachan.plan

import com.supertaku.gamachan.cards.CardBill
import com.supertaku.gamachan.cards.cardBills
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.event
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Budget
import com.supertaku.gamachan.engine.Commitment
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.engine.Paydays
import com.supertaku.gamachan.engine.PlannedItem
import com.supertaku.gamachan.engine.cardDue
import com.supertaku.gamachan.goals.GoalDue
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.goals.goalMoneySetAside
import com.supertaku.gamachan.goals.goalPlans
import java.time.LocalDate

/** A payday that has passed unconfirmed this long ago or less is still asked about. */
private const val LATE_DAYS = 31L

/** The engine's paydays, from what is stored. */
fun Book.paydays(): Paydays = Paydays(
    schedule = settings.paySchedule,
    edits = plans.paydays.mapNotNull { row ->
        row.changedTo?.let { LocalDate.ofEpochDay(row.scheduled) to LocalDate.ofEpochDay(it) }
    }.toMap(),
    received = plans.paydays.mapNotNull { row ->
        row.transactionId?.let { LocalDate.ofEpochDay(row.scheduled) to it }
    }.toMap(),
)

/** True if the money of this payday is recorded, on [today] or before. */
fun Book.isReceived(paydays: Paydays, scheduled: LocalDate, today: LocalDate): Boolean {
    val id = paydays.received[scheduled] ?: return false
    return entries.any { it.transaction.id == id && it.transaction.date <= today }
}

/**
 * Paydays whose money should be in and is not confirmed, today's included, oldest first. Only ones after
 * the day records started, as what came before is in the opening balances, or the pay schedule was changed.
 */
fun Book.latePaydays(today: LocalDate): List<Payday> {
    val since = settings.paydaysSince ?: return emptyList()
    val paydays = paydays()
    return paydays.between(today.minusDays(LATE_DAYS), today)
        .filter { it.date > since && !isReceived(paydays, it.scheduled, today) }
}

/** The payday of tomorrow, not confirmed yet: time to think of how it is split. */
fun Book.paydayTomorrow(today: LocalDate): Payday? {
    val paydays = paydays()
    return paydays.between(today.plusDays(1), today.plusDays(1)).find { !isReceived(paydays, it.scheduled, today) }
}

/** What the last confirmed payday brought in, or null before the first. */
fun Book.lastPay(): Long? {
    val id = plans.paydays.mapNotNull { it.transactionId }.maxOrNull() ?: return null
    val event = entries.find { it.transaction.id == id }?.transaction?.event
    return (event as? Event.Income)?.amount
}

/** What a payday is expected to bring: what the owner said it does, or else what the last one did. */
fun Book.expectedPay(): Long? = settings.usualPay ?: lastPay()

/** What is ahead, by the paydays it falls between. */
data class Upcoming(
    /** The next payday, or null when pay is irregular and no date is ahead. */
    val payday: Payday?,
    /** Paydays due or late, not confirmed. */
    val late: List<Payday>,
    /** Due before [payday], overdue ones included. Everything known when there is no payday. */
    val before: List<Due>,
    /** Due from [payday] up to the day before the payday after it. */
    val after: List<Due>,
    /** The next due date of each item that falls beyond all of that, so it can still be reached. */
    val later: List<Due>,
    /** Goals still waiting for their share of a payday that has come. */
    val goalsNow: List<GoalDue> = emptyList(),
    /** The share of each goal on [payday]. */
    val goalsAfter: List<GoalDue> = emptyList(),
    /** How much of [afterTotal] safe to spend has taken off by now: card debt that is due after [payday]. */
    val heldAlready: Long = 0,
) {
    val beforeTotal: Long get() = total(before, goalsNow)
    val afterTotal: Long get() = total(after, goalsAfter)
}

private fun total(dues: List<Due>, goals: List<GoalDue>): Long =
    dues.sumOf { it.item.amount } + goals.sumOf { it.amount }

fun Book.upcoming(today: LocalDate): Upcoming {
    val paydays = paydays()
    val next = paydays.next(ledger, today)
    val following = next?.let { paydays.next(ledger, it.date) }
    // Up to the day before the payday after. With no such date, a month past the next one.
    val last = following?.date?.minusDays(1) ?: (next?.date ?: today).plusDays(31)

    // Cards come in here and never in [budget]: the engine takes card debt off by itself.
    val (window, beyond) = (openDues(today.plusDays(FAR_DAYS)) + cardBills(today).map { it.due() })
        .sortedWith(compareBy<Due> { it.date.toEpochDay() }.thenBy { it.item.id })
        .partition { it.date <= last }
    val (before, after) = window.partition { next == null || it.date < next.date }
    val shown = window.map { it.item.id }.toSet()
    val later = beyond.distinctBy { it.item.id }.filter { it.item.id !in shown }
    val (goalsNow, goalsAfter) = goalDues(today, next?.date ?: today)
        .partition { next == null || it.date < next.date }
    val held = if (next == null) 0L else after.filter { it.auto }.sumOf { due ->
        val card = accounts.first { it.id == due.item.cardId }
        val now = ledger.cardDue(Account(card.id, card.kind), card.dueDay, today, next.date.minusDays(1))
        minOf(now, due.item.amount)
    }
    return Upcoming(next, latePaydays(today), before, after, later, goalsNow, goalsAfter, held)
}

// Below zero, so that it is never taken for a saved item.
internal fun CardBill.due() = Due(
    PlannedRow(
        id = -cardId,
        name = name,
        amount = amount,
        firstDue = date.toEpochDay(),
        repeats = Repeat.ONCE.code,
        accountId = 0,
        cardId = cardId,
    ),
    date,
    auto = true,
)

/**
 * The engine's [Budget], from what is stored, for safe to spend and usual spending. Planned payments are
 * listed up to [until], or far enough for safe to spend.
 */
fun Book.budget(today: LocalDate, until: LocalDate? = null): Budget {
    val paydays = paydays()
    // Safe to spend takes off only what is due before the next payday, so nothing later is needed for it.
    val last = until ?: paydays.next(ledger, today)?.date ?: today.plusDays(FAR_DAYS)
    val byId = accounts.associate { it.id to Account(it.id, it.kind) }
    val made = entries.associate { it.transaction.id to it.transaction }

    // Paid ones stay listed, so that they never count as usual spending.
    val paid = plans.settled.mapNotNull { row ->
        val id = row.transactionId ?: return@mapNotNull null
        val transaction = made[id] ?: return@mapNotNull null
        Commitment(PlannedItem(LocalDate.ofEpochDay(row.due), transaction.event), confirmedAs = id)
    }
    // Further ahead only what has money set aside matters, as that is held back from now on.
    val money = billMoney()
    val far = money.keys.maxOfOrNull { LocalDate.ofEpochDay(it.due) }?.plusDays(MOVED_DAYS)
    val open = openDues(maxOf(last, far ?: last))
        .filter { it.date <= last || it.bill in money }
        .map { due ->
            Commitment(
                PlannedItem(due.date, due.item.event(byId)),
                setAside = money[due.bill].orEmpty().toSetAside(byId),
            )
        }

    fun account(id: Long, kind: AccountKind) = Account(id, kind)
    return Budget(
        spendingAccounts = accounts.filter { it.forSpending && it.kind.isMoney }
            .map { account(it.id, it.kind) }.toSet(),
        paydays = paydays,
        commitments = paid + open,
        cardDueDays = accounts.filter { it.kind.isCard }
            .mapNotNull { row -> row.dueDay?.let { account(row.id, row.kind) to it } }.toMap(),
        fixedCategories = accounts.filter { it.kind == AccountKind.EXPENSE && it.neverFlexible }
            .map { account(it.id, it.kind) }.toSet(),
        recordsSince = settings.recordsSince,
        setAside = goalMoneySetAside(),
        goalPlans = goalPlans(today, last),
        cushion = settings.cushion,
        familyCategories = accounts
            .filter { it.kind == AccountKind.EXPENSE && it.isStarter("Family") }
            .map { account(it.id, it.kind) }.toSet(),
    )
}
