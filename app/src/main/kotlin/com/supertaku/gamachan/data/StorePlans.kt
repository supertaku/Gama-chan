package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.Route
import com.supertaku.gamachan.plan.made
import com.supertaku.gamachan.plan.noteOf
import com.supertaku.gamachan.plan.on
import com.supertaku.gamachan.plan.payParts
import com.supertaku.gamachan.plan.transferOf
import com.supertaku.gamachan.plan.unsettledDues
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate

// What the store saves: bills and other planned payments, and paydays.

/** A bill with more payments than this is one without an end. */
private const val MOST_PAYMENTS = 999

/** Adds a bill whose closest due date is already paid, so that it starts with the one after. Returns its id. */
fun Store.savePlannedPaidAlready(item: PlannedRow): Long = database.runInTransaction<Long> {
    val id = savePlanned(item)
    val closest = readBook().unsettledDues(LocalDate.ofEpochDay(item.firstDue).plusDays(FAR_DAYS)).find { it.item.id == id }
    checkNotNull(payAlready(id, requireNotNull(closest) { "It has no due date yet, so none can be paid." }.key))
    id
}

/** Adds a planned item, or changes the one with the same id. Returns its id. */
fun Store.savePlanned(item: PlannedRow): Long = database.runInTransaction<Long> {
    // A repayment left without a name is named after the person.
    val lender = item.lenderId?.let { id -> dao.accounts().find { it.id == id }?.name }
    val row = item.copy(name = item.name.trim().ifEmpty { lender?.let { "Repay $it" }.orEmpty() })
    requireUsable(row)
    if (row.id == 0L) {
        dao.insert(row)
    } else {
        val old = requireNotNull(dao.plannedItem(row.id)) { "That bill is not saved" }
        // What the last bill said stays, unless it no longer is an estimate.
        dao.update(if (row.estimated) row.copy(actualDue = old.actualDue, actualAmount = old.actualAmount) else row)
        // With a new date it starts over, so skips from then on no longer mean anything.
        if (old.firstDue != row.firstDue) dao.deleteSkips(row.id, row.firstDue)
        row.id
    }
}

/** Payments already made stay, so they are still known to have been for a bill. */
fun Store.deletePlanned(id: Long): PlannedRemoval = database.runInTransaction<PlannedRemoval> {
    val item = requireNotNull(dao.plannedItem(id)) { "That bill is not saved" }
    val plans = plans()
    val removal = PlannedRemoval(
        item,
        plans.settled.filter { it.plannedId == id && it.transactionId == null },
        plans.billMoney.filter { it.plannedId == id },
    )
    dao.deletePlanned(id)
    dao.deleteSkips(id, Long.MIN_VALUE)
    dao.deleteMoneyOfBill(id)
    removal
}

/**
 * Records that the payment due on [due] was made: saves the entry and marks that date paid, or neither.
 * [date] is when the money moved, so today for a bill paid early. Returns null, saving nothing, if
 * that date was already paid or skipped.
 */
fun Store.confirmPlanned(
    plannedId: Long,
    due: LocalDate,
    date: LocalDate,
    event: Event,
    note: String,
    today: LocalDate = LocalDate.now(),
): Change? = database.runInTransaction<Change?> {
    val item = requireNotNull(dao.plannedItem(plannedId)) { "That bill is not saved" }
    if (isSettled(plannedId, due)) return@runInTransaction null
    requirePays(item, event)
    val transaction = add(date, event, note, today)
    dao.save(SettledRow(plannedId, due.toEpochDay(), transaction.id))
    Change(transaction.id)
}

/** Marks the payment due on [due] as made by an entry that is saved already. */
fun Store.settleWith(entryId: Long, plannedId: Long, due: LocalDate): Tied = database.runInTransaction<Tied> {
    val item = requireNotNull(dao.plannedItem(plannedId)) { "That bill is not saved" }
    require(!isSettled(plannedId, due)) { "That one is already paid." }
    requirePays(item, entry(entryId).transaction.event)
    dao.save(SettledRow(plannedId, due.toEpochDay(), entryId))
    Tied(entryId)
}

/** The same for the payday on [scheduled] and money received that is saved already. */
fun Store.confirmPaydayWith(entryId: Long, scheduled: LocalDate): Tied = database.runInTransaction<Tied> {
    require(entry(entryId).transaction.event is Event.Income) { "A payday is confirmed with money received" }
    val old = dao.payday(scheduled.toEpochDay())
    val confirmedBy = old?.transactionId
    require(confirmedBy == null || dao.transaction(confirmedBy) == null) { "That payday is already confirmed." }
    dao.save((old ?: PaydayRow(scheduled.toEpochDay())).copy(transactionId = entryId))
    Tied(entryId)
}

/** Passes over one due date without recording any spending. Null when it was dealt with already. */
fun Store.skipPlanned(plannedId: Long, due: LocalDate): PlannedSkipped? = database.runInTransaction<PlannedSkipped?> {
    if (dao.plannedItem(plannedId) == null || isSettled(plannedId, due)) return@runInTransaction null
    dao.save(SettledRow(plannedId, due.toEpochDay()))
    PlannedSkipped(plannedId, due.toEpochDay())
}

/**
 * Closes one due date that was paid in advance or by someone else. It takes nothing from any account and is no spending,
 * but it counts as a payment made. Null when it was dealt with already.
 */
fun Store.payAlready(plannedId: Long, due: LocalDate): PaidAlready? = database.runInTransaction<PaidAlready?> {
    val item = dao.plannedItem(plannedId)
    if (item == null || isSettled(plannedId, due)) return@runInTransaction null
    require(item.cardId == null && item.lenderId == null) { "Record what was paid to them as a payment." }
    val key = due.toEpochDay()
    dao.save(SettledRow(plannedId, key, paidAmount = item.on(key).amount))
    PaidAlready(plannedId, key)
}

/** Makes a due date that was marked as already paid due again. Null when it is not marked so any more. */
fun Store.makeDueAgain(bill: BillDue): DueAgain? = database.runInTransaction<DueAgain?> {
    val row = dao.settledItem(bill.plannedId, bill.due)?.takeIf { it.paidAmount != null } ?: return@runInTransaction null
    dao.deleteSkip(bill.plannedId, bill.due)
    DueAgain(row)
}

/** Moves the payday the schedule puts on [scheduled]. A null [to] puts it back on its usual date. */
fun Store.changePayday(scheduled: LocalDate, to: LocalDate?) {
    database.runInTransaction {
        val old = dao.payday(scheduled.toEpochDay()) ?: PaydayRow(scheduled.toEpochDay())
        val next = old.copy(changedTo = to?.toEpochDay())
        if (next.changedTo == null && next.transactionId == null) {
            dao.deletePayday(next.scheduled)
        } else {
            dao.save(next)
        }
    }
}

/** A date the owner expects irregular pay on. */
fun Store.addPayDate(date: LocalDate) = changePayDates { it + date }

/** Takes a date of irregular pay away. One whose money was confirmed stays. */
fun Store.removePayDate(date: LocalDate) {
    database.runInTransaction {
        require(dao.payday(date.toEpochDay())?.transactionId == null) { "That payday is already confirmed" }
        changePayDates { it - date }
        dao.deletePayday(date.toEpochDay())
    }
}

/**
 * Records pay: saves the income, links it to the payday on [scheduled] if it is one, and splits it. The amounts in
 * [goals], by goal id, and in [bills] go to the account each is kept in or paid from, with a transfer for every account
 * but the one the pay went into, and are set aside there. [unused] is what was left before it, for Savings. All of it
 * or nothing. A goal with zero is passed over this one time. A transfer in [notYet] is left out, and what it was for
 * goes on waiting. Removing the entry takes all of it back. Returns null, saving nothing, if that payday was already
 * confirmed.
 */
fun Store.confirmPayday(
    scheduled: LocalDate?,
    date: LocalDate,
    event: Event,
    note: String,
    today: LocalDate = LocalDate.now(),
    goals: Map<Long, Long> = emptyMap(),
    bills: Map<BillDue, Long> = emptyMap(),
    unused: Long = 0,
    notYet: Set<Route> = emptySet(),
): Change? = together {
    require(event is Event.Income) { "A payday is confirmed with money received" }
    val amounts = goals.values + bills.values
    require(amounts.all { it >= 0 }) { "An amount cannot be below zero." }
    val aside = amounts.sum()
    require(aside <= event.amount) { "What you set aside is ${formatPesos(aside - event.amount)} more than the pay." }
    val old = scheduled?.let { dao.payday(it.toEpochDay()) }
    val confirmedBy = old?.transactionId
    if (confirmedBy != null && dao.transaction(confirmedBy) != null) return@together null
    // Worked out before the pay is in, as what is unused was there already.
    val before = readBook()
    val parts = before.payParts(event.to.id, event.amount, goals, bills, unused).made(notYet)
    val pay = add(date, event, note, today)
    if (scheduled != null) {
        dao.save((old ?: PaydayRow(scheduled.toEpochDay())).copy(transactionId = pay.id))
    }
    parts.forEach { part ->
        val entry = if (part.moves) {
            add(date, before.transferOf(part), before.noteOf(part), today, paidWith = pay.id).id
        } else {
            pay.id
        }
        part.goals.keys.forEach { goal ->
            paydaysCome(goal, today).forEach { dao.save(GoalPaydayRow(goal, it, transactionId = entry)) }
        }
        part.goalMoves(date.toEpochDay(), entry).forEach { saveGoalMove(it) }
        part.bills.forEach { (bill, amount) -> saveBillMoney(bill, part.route.toId, amount, date, entry) }
    }
    Change(pay.id)
}

/** Changes when pay is expected, from [today] on. Irregular pay keeps the dates it already has. */
fun Store.changeSchedule(schedule: PaySchedule, today: LocalDate = LocalDate.now()) {
    database.runInTransaction {
        val settings = row()
        val old = PayScheduleText.read(settings.paySchedule)
        val same = schedule == old || schedule is PaySchedule.Irregular && old is PaySchedule.Irregular
        if (same) return@runInTransaction
        dao.save(
            settings.copy(paySchedule = PayScheduleText.write(schedule), scheduleSince = today.toEpochDay()),
        )
    }
}

// Skipped, or paid by an entry that is still there.
internal fun Store.isSettled(plannedId: Long, due: LocalDate): Boolean {
    val row = dao.settledItem(plannedId, due.toEpochDay()) ?: return false
    val paidBy = row.transactionId ?: return true
    return dao.transaction(paidBy) != null
}

// The same rules the engine has for the event that paying it will record.
private fun Store.requireUsable(item: PlannedRow) {
    demand(item.name.isNotEmpty(), Spot.NAME) { "Give it a name." }
    require(item.repeats in REPEAT_CODES) { "Choose how often it repeats." }
    require(item.payments == null || item.payments in 1..MOST_PAYMENTS) { "Type how many payments there are." }
    if (item.installment) requireInstallment(item)
    val event = item.event(savedAccounts())
    // With nothing owed there would be nothing to take off safe to spend.
    if (event is Event.Repay) {
        require(load().balance(event.lender) < 0) { "Nothing is owed to them. Record the loan first." }
    }
}

// The entry has to be the kind of payment that was planned, or something else would mark the bill paid.
private fun Store.requirePays(item: PlannedRow, event: Event) {
    if (item.lenderId != null) {
        require(event is Event.Repay && event.lender.id == item.lenderId) {
            "This one is a repayment to that person"
        }
    } else if (item.cardId != null) {
        require(event is Event.CardPayment && event.card.id == item.cardId) {
            "This one is a payment to its card"
        }
    } else {
        require(event is Event.Expense || event is Event.CardPurchase) { "A bill is paid as an expense" }
    }
}

private fun Store.changePayDates(change: (Set<LocalDate>) -> Set<LocalDate>) {
    database.runInTransaction {
        val settings = row()
        val schedule = PayScheduleText.read(settings.paySchedule)
        require(schedule is PaySchedule.Irregular) { "Only irregular pay has dates of its own" }
        val next = PaySchedule.Irregular(change(schedule.dates))
        dao.save(settings.copy(paySchedule = PayScheduleText.write(next)))
    }
}

// One with a card is an entry of its own, whose shares the engine works out.
private fun Store.requireInstallment(item: PlannedRow) {
    require(item.cardId == null && item.lenderId == null && item.payments != null) { "That is not an installment." }
    require(item.paidBefore in 0..MOST_PAYMENTS) { "Type how many are paid already." }
    moneyAccount(item.accountId)
}
