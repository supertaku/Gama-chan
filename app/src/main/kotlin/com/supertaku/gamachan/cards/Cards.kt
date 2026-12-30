package com.supertaku.gamachan.cards

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.SharesLeft
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.engine.cardDue
import com.supertaku.gamachan.engine.nextDueDate
import com.supertaku.gamachan.engine.sharesLeft
import com.supertaku.gamachan.engine.sharesOf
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

// The cards with a due day and no payment of the owner's own still open, each with that day.
private fun Book.cardsByThemselves(today: LocalDate): List<Pair<AccountRow, Int>> {
    val byHand = openDues(today.plusDays(FAR_DAYS)).mapNotNull { it.item.cardId }.toSet()
    return accounts
        .filter { it.kind == AccountKind.CREDIT_CARD && it.id !in byHand }
        .mapNotNull { card -> card.dueDay?.let { card to it } }
}

private fun Book.bill(card: AccountRow, today: LocalDate, date: LocalDate): CardBill? {
    val account = Account(card.id, card.kind)
    val now = ledger.cardDue(account, card.dueDay, today, date)
    // A purchase made after a date that has passed was not due on it.
    val amount = if (date < today) minOf(now, ledger.cardDue(account, card.dueDay, date, date)) else now
    return if (amount > 0) CardBill(card.id, card.name, amount, date) else null
}
