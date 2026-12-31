package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.plan.on
import com.supertaku.gamachan.plan.setAsideFor
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate

// What the store saves: money set aside for a bill that is not paid yet.

/**
 * Sets money in an account aside for one due date of a bill, without paying it. With [from] the money first has to
 * get there: the transfer is saved in the same step, and goes with it.
 */
fun Store.setAsideForBill(
    bill: BillDue,
    accountId: Long,
    amount: Long,
    from: Long? = null,
    today: LocalDate = LocalDate.now(),
): Undoable = database.runInTransaction<Undoable> {
    if (from == null || from == accountId) {
        return@runInTransaction BillMoneyChange(saveBillMoney(bill, accountId, amount, today, null))
    }
    demand(amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
    val name = requireNotNull(dao.plannedItem(bill.plannedId)) { "That bill is not saved" }.name
    val transfer = add(today, Event.Transfer(moneyAccount(from), moneyAccount(accountId), amount), "For $name", today)
    saveBillMoney(bill, accountId, amount, today, transfer.id)
    Change(transfer.id)
}

/** What the bill of this due date says, in place of the estimate. It pays nothing. */
fun Store.setBillAmount(bill: BillDue, amount: Long): BillAmountChange = database.runInTransaction<BillAmountChange> {
    val item = requireNotNull(dao.plannedItem(bill.plannedId)) { "That bill is not saved" }
    require(item.estimated) { "This bill is the same amount each time. Change the bill itself." }
    require(!isSettled(bill.plannedId, LocalDate.ofEpochDay(bill.due))) { "That one is already paid." }
    demand(amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
    dao.update(item.copy(actualDue = bill.due, actualAmount = amount))
    BillAmountChange(item.id, item.actualDue, item.actualAmount)
}

/** Frees all that is set aside for this due date. It moves no money. */
fun Store.freeBillMoney(bill: BillDue): BillMoneyTaken = database.runInTransaction<BillMoneyTaken> {
    val rows = readBook().setAsideFor(bill)
    rows.forEach { dao.deleteBillMoney(it.id) }
    BillMoneyTaken(rows)
}

internal fun Store.saveBillMoney(
    bill: BillDue,
    accountId: Long,
    amount: Long,
    date: LocalDate,
    transactionId: Long?,
): Long {
    val item = requireNotNull(dao.plannedItem(bill.plannedId)) { "That bill is not saved" }.on(bill.due)
    require(item.cardId == null && item.lenderId == null) { "Money can only be set aside for a bill." }
    require(!isSettled(bill.plannedId, LocalDate.ofEpochDay(bill.due))) { "That one is already paid." }
    demand(amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
    val missing = item.amount - readBook().setAsideFor(bill).sumOf { it.amount }
    demand(amount <= missing, Spot.AMOUNT) {
        if (missing > 0) "Only ${formatPesos(missing)} is still needed for ${item.name}." else "All of ${item.name} is set aside."
    }
    val account: Account = moneyAccount(accountId)
    return dao.insert(
        BillMoneyRow(
            plannedId = bill.plannedId,
            due = bill.due,
            accountId = account.id,
            amount = amount,
            date = date.toEpochDay(),
            transactionId = transactionId,
        ),
    )
}

// Saved with an entry, after that entry was changed: it stays where the money went.
internal fun followed(money: BillMoneyRow, transaction: Transaction): BillMoneyRow {
    val date = transaction.date.toEpochDay()
    return when (val event = transaction.event) {
        is Event.Income -> money.copy(date = date, accountId = event.to.id, amount = minOf(money.amount, event.amount))
        is Event.Transfer -> money.copy(date = date, accountId = event.to.id, amount = minOf(money.amount, event.amount))
        else -> throw IllegalArgumentException("This moved money for a bill, so it has to stay the same kind of entry.")
    }
}
