package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.engine.Event
import java.time.LocalDate

// Plain rules for what was planned and has happened. Nothing here saves anything.

/** Something planned that an entry has settled. */
sealed interface Settled {
    val entry: Entry

    /** The day it was due or expected. */
    val date: LocalDate
    val amount: Long

    data class Bill(override val entry: Entry, override val date: LocalDate, val item: PlannedRow) : Settled {
        val name: String get() = item.name
        override val amount: Long get() = entry.paid()
    }

    data class Pay(override val entry: Entry, override val date: LocalDate, val scheduled: LocalDate) : Settled {
        override val amount: Long get() = (entry.transaction.event as? Event.Income)?.amount ?: 0L
    }
}

/** Every bill that was paid and every payday that arrived, by the id of its entry. */
fun Book.settled(): Map<Long, Settled> {
    val byId = entries.associateBy { it.transaction.id }
    val items = plans.planned.associateBy { it.id }
    val paydays = paydays()
    val bills = plans.settled.mapNotNull { row ->
        val entry = byId[row.transactionId] ?: return@mapNotNull null
        val item = items[row.plannedId] ?: return@mapNotNull null
        Settled.Bill(entry, LocalDate.ofEpochDay(row.due), item)
    }
    val pays = plans.paydays.mapNotNull { row ->
        val entry = byId[row.transactionId] ?: return@mapNotNull null
        val scheduled = LocalDate.ofEpochDay(row.scheduled)
        Settled.Pay(entry, paydays.dateOf(scheduled), scheduled)
    }
    return (bills + pays).associateBy { it.entry.transaction.id }
}

/** What a payment came to, whatever kind it was. */
internal fun Entry.paid(): Long = when (val event = transaction.event) {
    is Event.Expense -> event.amount
    is Event.CardPurchase -> event.amount
    is Event.CardPayment -> event.amount
    is Event.Repay -> event.principal + event.interest
    else -> 0L
}
