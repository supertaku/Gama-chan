package com.supertaku.gamachan.cards

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.SharesLeft
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.engine.cardDue
import com.supertaku.gamachan.engine.nextDueDate
import com.supertaku.gamachan.engine.nextShare
import com.supertaku.gamachan.engine.sharesLeft
import com.supertaku.gamachan.engine.sharesOf
import com.supertaku.gamachan.engine.sharesToCome
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.openDues
import java.time.LocalDate

// Plain rules for cards: nothing here saves anything, and nothing here knows about screens.

/** How many months ahead to look for a card's next payment with something in it. */
private const val MONTHS_AHEAD = 12

/** What a card has to pay by its next due date, and all it owes. */
data class CardSum(val due: Long, val owed: Long)

/** A card with no due day counts as due on the 1st, as it does in safe to spend. */
fun Book.cardSum(card: AccountRow, today: LocalDate): CardSum {
    val date = nextDueDate(card.dueDay ?: 1, today)
    val due = ledger.cardDue(Account(card.id, card.kind), card.dueDay, today, date)
    return CardSum(due, maxOf(0L, -balance(card)))
}

/** An installment on a card: what a month comes to, and what is not yet due. */
data class CardInstallment(val entry: Entry, val share: Long, val left: SharesLeft)

/** The installments of a card with shares still to come, oldest first. */
fun Book.installments(card: AccountRow, today: LocalDate): List<CardInstallment> = entries.mapNotNull { entry ->
    val event = entry.transaction.event as? Event.Installment ?: return@mapNotNull null
    if (event.card.id != card.id) return@mapNotNull null
    val left = event.sharesLeft(entry.transaction.date, card.dueDay, today)
    CardInstallment(entry, sharesOf(event.total, event.months).each, left).takeIf { left.months > 0 }
}

/** An installment wherever it is, with how far along it is. */
data class InstallmentState(
    val entry: Entry,
    /** The card or pay later account it is on. */
    val card: AccountRow,
    /** What one month comes to. */
    val share: Long,
    /** How many of its [count] payments have been due, or were paid before that. */
    val paid: Int,
    val count: Int,
    val left: SharesLeft,
    /** The day of the next payment. */
    val next: LocalDate,
)

/** Every installment with payments still to come, the one due next first. One paid ahead of its day is no longer to come. */
fun Book.allInstallments(today: LocalDate): List<InstallmentState> = accounts.filter { it.kind.isCard }
    .flatMap { card ->
        installments(card, today).mapNotNull { running ->
            val recorded = running.entry.transaction
            val event = recorded.event as Event.Installment
            val owed = Account(card.id, card.kind)
            val ahead = event.sharesToCome(recorded.date, card.dueDay, today)
                .dropWhile { (date, _) -> ledger.cardDue(owed, card.dueDay, today, date) == 0L }
            val next = ahead.firstOrNull()?.first ?: return@mapNotNull null
            val before = (event as? Event.RunningInstallment)?.monthsPaid ?: 0
            InstallmentState(
                entry = running.entry,
                card = card,
                share = running.share,
                paid = before + event.months - ahead.size,
                count = before + event.months,
                left = SharesLeft(ahead.size, ahead.sumOf { it.second }),
                // One recorded late may have had its day already. It is then in the next bill.
                next = if (next < today) nextDueDate(card.dueDay ?: 1, today) else next,
            )
        }
    }
    .sortedWith(compareBy<InstallmentState> { it.next.toEpochDay() }.thenBy { it.entry.transaction.id })

/** One part of a card's bill: an installment, or with no [entry] all else that is on it. */
data class BillPart(val entry: Entry?, val amount: Long)

/**
 * What the bill of [amount] due on [date] is made of. Empty when it cannot be said, as when a part of it is paid.
 */
fun Book.billParts(card: AccountRow, amount: Long, date: LocalDate, today: LocalDate): List<BillPart> {
    val shares = installments(card, today).mapNotNull { running ->
        val recorded = running.entry.transaction
        (recorded.event as Event.Installment).nextShare(recorded.date, card.dueDay, today)
            ?.takeIf { (day, _) -> day <= date }
            ?.let { (_, share) -> BillPart(running.entry, share) }
    }
    val rest = amount - shares.sumOf { it.amount }
    return when {
        rest < 0 -> emptyList()
        rest == 0L -> shares
        else -> shares + BillPart(null, rest)
    }
}

/** The opening balance of the card with this id, if it has one with something owed. */
fun Ledger.openingOf(cardId: Long): Transaction? = transactions.find {
    val event = it.event
    event is Event.OpeningBalance && event.account.id == cardId && event.amount > 0
}

/** A card's payment on [date], shown without the owner adding it. */
data class CardBill(val cardId: Long, val name: String, val amount: Long, val date: LocalDate)

/**
 * The next payment of each card that has something due by then. It is gone when nothing is, and when the
 * owner has a payment of their own planned for the card.
 */
fun Book.cardBills(today: LocalDate): List<CardBill> = cardsByThemselves(today).mapNotNull { (card, day) ->
    bill(card, today, nextDueDate(day, today))
}

/**
 * The payments of each card up to [last], for the calendar. The first has all that is due by then, and each after it
 * only what is new, such as the next month of an installment.
 */
fun Book.cardBillsUntil(today: LocalDate, last: LocalDate): List<CardBill> =
    cardsByThemselves(today).flatMap { (card, day) ->
        var before = 0L
        generateSequence(nextDueDate(day, today)) { nextDueDate(day, it.plusDays(1)) }
            .takeWhile { it <= last }
            .toList()
            .mapNotNull { date ->
                val all = bill(card, today, date)?.amount ?: 0L
                val new = all - before
                before = maxOf(before, all)
                if (new > 0) CardBill(card.id, card.name, new, date) else null
            }
    }

/**
 * The card payments to remind of: one that was due yesterday and is not paid, and the next one with
 * something in it, which keeps the alarm going while the app stays closed.
 */
fun Book.cardReminders(today: LocalDate): List<CardBill> = cardsByThemselves(today).flatMap { (card, day) ->
    generateSequence(nextDueDate(day, today.minusDays(1))) { nextDueDate(day, it.plusDays(1)) }
        .take(MONTHS_AHEAD)
        .mapNotNull { bill(card, today, it) }
        .take(2)
        .toList()
}

/** The first payment of a card with something in it, even when its next due date has nothing. */
fun Book.nextCardBill(card: AccountRow, today: LocalDate): CardBill? = card.dueDay?.let { day ->
    generateSequence(nextDueDate(day, today)) { nextDueDate(day, it.plusDays(1)) }
        .take(MONTHS_AHEAD)
        .firstNotNullOfOrNull { bill(card, today, it) }
}

// The cards with a due day and no payment of the owner's own still open, each with that day.
private fun Book.cardsByThemselves(today: LocalDate): List<Pair<AccountRow, Int>> {
    val byHand = openDues(today.plusDays(FAR_DAYS)).mapNotNull { it.item.cardId }.toSet()
    return accounts
        .filter { it.kind.isCard && it.id !in byHand }
        .mapNotNull { card -> card.dueDay?.let { card to it } }
}

private fun Book.bill(card: AccountRow, today: LocalDate, date: LocalDate): CardBill? {
    val account = Account(card.id, card.kind)
    val now = ledger.cardDue(account, card.dueDay, today, date)
    // A purchase made after a date that has passed was not due on it.
    val amount = if (date < today) minOf(now, ledger.cardDue(account, card.dueDay, date, date)) else now
    return if (amount > 0) CardBill(card.id, card.name, amount, date) else null
}
