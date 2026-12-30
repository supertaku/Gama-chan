package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event

/** How often a planned item can repeat, as stored. Do not change one without a migration. */
val REPEAT_CODES = listOf("once", "weekly", "monthly", "yearly")

/**
 * What paying this once would record. [accounts] are the saved ones by id. Throws
 * [IllegalArgumentException] with a message if its accounts do not fit.
 */
fun PlannedRow.event(accounts: Map<Long, Account>): Event {
    fun find(id: Long?, missing: String): Account = requireNotNull(accounts[id]) { missing }

    val from = find(accountId, "Choose an account.")
    if (lenderId != null) {
        val extra = interest ?: 0
        return Event.Repay(from, find(lenderId, "Choose who you owe."), amount - extra, extra)
    }
    if (cardId != null) return Event.CardPayment(from, find(cardId, "Choose the card."), amount)
    val category = find(categoryId, "Choose a category.")
    return if (from.kind == AccountKind.CREDIT_CARD) {
        Event.CardPurchase(from, category, amount)
    } else {
        Event.Expense(from, category, amount)
    }
}
