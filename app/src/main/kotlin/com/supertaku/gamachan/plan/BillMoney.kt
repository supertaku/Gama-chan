package com.supertaku.gamachan.plan

import com.supertaku.gamachan.cards.cardBillsUntil
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.BillMoneyRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.demandNotNull
import com.supertaku.gamachan.data.setAsideForBill
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.SetAside
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

// Plain rules for the money set aside for bills that are not paid yet. Nothing here saves anything.

/**
 * Whether a payment can be made ready: a bill, an installment or a loan payment made straight from the owner's money.
 * What a card pays is part of the card's own bill.
 */
fun Book.takesMoney(item: PlannedRow): Boolean =
    item.cardId == null && accounts.find { it.id == item.accountId }?.kind?.isMoney == true

/** The date of a bill as it is saved with the money set aside for it. */
val Due.bill: BillDue get() = BillDue(item.id, key.toEpochDay())

/**
 * What is set aside for each due date still to pay. Money of a date that was paid or skipped is spoken for no more.
 * When the dates of a bill were changed, money of one that is gone goes to the earliest that is left.
 */
fun Book.billMoney(): Map<BillDue, List<BillMoneyRow>> {
    if (plans.billMoney.isEmpty()) return emptyMap()
    val made = entries.map { it.transaction.id }.toSet()
    val dealtWith = plans.settled
        .filter { it.transactionId == null || it.transactionId in made }
        .map { BillDue(it.plannedId, it.due) }
        .toSet()
    val rows = plans.billMoney.filter { BillDue(it.plannedId, it.due) !in dealtWith }
    if (rows.isEmpty()) return emptyMap()
    val last = LocalDate.ofEpochDay(rows.maxOf { it.due }).plusDays(FAR_DAYS)
    val open = openDues(last).groupBy({ it.item.id }, { it.bill })
    return rows.mapNotNull { row ->
        val dates = open[row.plannedId] ?: return@mapNotNull null
        val own = BillDue(row.plannedId, row.due)
        (own.takeIf { it in dates } ?: dates.first()) to row
    }.groupBy({ it.first }, { it.second })
}

/** The same for one due date, each time money was set aside for it. */
fun Book.setAsideFor(bill: BillDue): List<BillMoneyRow> = billMoney()[bill].orEmpty()

/** What is set aside for one payment, and where. */
data class Aside(
    /** By account id, in the order it was first set aside there. */
    val places: Map<Long, Long> = emptyMap(),
    /** What the payment comes to. */
    val needed: Long,
) {
    val amount: Long get() = places.values.sum()
    val missing: Long get() = maxOf(0L, needed - amount)
    val full: Boolean get() = amount > 0 && missing == 0L
}

fun List<BillMoneyRow>.aside(needed: Long): Aside =
    Aside(groupBy { it.accountId }.mapValues { (_, rows) -> rows.sumOf { it.amount } }, needed)

/** For the engine: the money of a payment by the account it is in. */
internal fun List<BillMoneyRow>.toSetAside(accounts: Map<Long, Account>): List<SetAside> =
    mapNotNull { row -> accounts[row.accountId]?.let { SetAside(it, row.amount) } }

/** A bill offered with pay, and what is still missing for it. */
data class BillShare(val due: Due, val missing: Long)

/**
 * The bills to set money aside for when the pay of [payday] comes in: those due after it that have to be paid before
 * the next one, and any that is still open before it. One with all of its money there is left out.
 */
fun Book.billShares(payday: LocalDate, today: LocalDate): List<BillShare> {
    val money = billMoney()
    return openDues(lastBeforeNextPay(payday, today))
        .filter { takesMoney(it.item) }
        .map { BillShare(it, money[it.bill].orEmpty().aside(it.item.amount).missing) }
        .filter { it.missing > 0 }
}

/**
 * What else the pay of [payday] has to cover, and safe to spend leaves out by itself: what is due on the cards, with
 * their installments.
 */
fun Book.keptShares(payday: LocalDate, today: LocalDate): List<Due> {
    val last = lastBeforeNextPay(payday, today)
    return (openDues(last).filter { !takesMoney(it.item) } + cardBillsUntil(today, last).map { it.due() }).sortedBy { it.date }
}

private fun Book.lastBeforeNextPay(payday: LocalDate, today: LocalDate): LocalDate {
    val from = maxOf(payday, today)
    return paydays().between(from.plusDays(1), from.plusDays(FAR_DAYS)).firstOrNull()?.date?.minusDays(1) ?: from.plusDays(30)
}

/** Where the money of a payment is, such as "BDO" or "BDO and Cash". */
fun Book.placesOf(aside: Aside): String =
    listed(aside.places.keys.mapNotNull { id -> accounts.find { it.id == id }?.name })

/** "Laptop", "Laptop and Trip", "Laptop, Trip and Car". */
internal fun listed(names: List<String>): String =
    if (names.size < 2) names.joinToString() else names.dropLast(1).joinToString() + " and " + names.last()

/** A bill and how it stands. [next] is null once nothing of it is left to pay. */
data class BillState(val item: PlannedRow, val next: Due?, val aside: Aside)

/** Every bill, the one due next first. Loan repayments and installments are listed with the loans. */
fun Book.bills(today: LocalDate): List<BillState> {
    val dues = openDues(today.plusDays(FAR_DAYS)).groupBy { it.item.id }
    val money = billMoney()
    return plans.planned
        .filter { it.lenderId == null && !it.installment }
        .map { item ->
            val next = dues[item.id]?.first()
            val now = next?.item ?: item
            BillState(now, next, next?.let { money[it.bill] }.orEmpty().aside(now.amount))
        }
        .sortedWith(compareBy<BillState> { it.next?.date?.toEpochDay() ?: Long.MAX_VALUE }.thenBy { it.item.id })
}

/** Money being set aside for a bill, as typed. */
data class BillMoneyDraft(
    val bill: BillDue,
    val amount: String = "",
    /** Where it is kept until the bill is paid. */
    val accountId: Long? = null,
    /** Where it is moved from first, or null when it is there already. */
    val from: Long? = null,
) : Serializable {

    /** Throws [IllegalArgumentException] with a message to show, having saved nothing. */
    fun save(store: Store, today: LocalDate = LocalDate.now()): Undoable {
        val cents = demandNotNull(parseCentavos(amount), Spot.AMOUNT) { "Type the amount like 1,250.50." }
        val account = demandNotNull(accountId, Spot.ACCOUNT) { "Choose an account." }
        return store.setAsideForBill(bill, account, cents, from, today)
    }
}

/** The form to start from: all that is missing, where some of it is already or where the bill is paid from. */
fun Book.billMoneyDraft(due: Due): BillMoneyDraft {
    val aside = setAsideFor(due.bill).aside(due.item.amount)
    val account = aside.places.keys.lastOrNull() ?: accounts.find { it.id == due.item.accountId && !it.hidden }?.id
    return BillMoneyDraft(due.bill, plainAmount(aside.missing), account)
}

/** Why this money cannot be made ready, or null: the account it is in or comes from has to have it, not kept for more. */
internal fun Book.problemOf(draft: BillMoneyDraft): String? {
    val amount = parseCentavos(draft.amount)?.takeIf { it > 0 } ?: return null
    return notFree(draft.from ?: draft.accountId ?: return null, amount)
}

/** Safe to spend with this money set aside, or null while something is missing. */
fun Book.safeAfter(draft: BillMoneyDraft, today: LocalDate): SafeToSpend? {
    val amount = parseCentavos(draft.amount)?.takeIf { it > 0 } ?: return null
    fun money(id: Long?) = accounts.find { it.id == id && it.kind.isMoney }?.let { Account(it.id, it.kind) }
    val to = money(draft.accountId) ?: return null
    val move = money(draft.from)?.takeIf { it != to }?.let { Transaction(nextId, today, Event.Transfer(it, to, amount)) }
    val row = BillMoneyRow(
        plannedId = draft.bill.plannedId,
        due = draft.bill.due,
        accountId = to.id,
        amount = amount,
        date = today.toEpochDay(),
    )
    val after = trying(plans.copy(billMoney = plans.billMoney + row), listOfNotNull(move))
    return after.ledger.safeToSpend(after.budget(today), today)
}

/** What is still needed for what is due with [after] this short, or zero when only the cushion is touched. */
fun Book.toReady(after: SafeToSpend.Short): Long = maxOf(0L, after.amount - settings.cushion)
