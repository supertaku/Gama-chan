package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.log.itemWords
import java.io.Serializable
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** A planned payment or a payday that a typed entry may be confirming. */
sealed interface Confirms : Serializable {
    /** [due] is which of its dates, as days since 1970-01-01. */
    data class Bill(val plannedId: Long, val due: Long) : Confirms

    /** [scheduled] is the payday's own date, as days since 1970-01-01. */
    data class Pay(val scheduled: Long) : Confirms
}

/** [name] is the planned item's name, and empty for a payday. */
data class Offer(val confirms: Confirms, val name: String, val date: LocalDate)

/** How long before its due date a bill may be paid and still be offered. */
private const val EARLY_DAYS = 45L

/** Different words for the same bill, so that "kuryente" finds one called "Electricity". */
private val SAME = listOf(
    "kuryente electric electricity meralco",
    "tubig water maynilad",
    "internet wifi pldt converge",
    "upa rent",
    "load phone mobile",
    "padala allowance",
).map { it.split(' ').toSet() }

private fun wider(words: Set<String>): Set<String> = words + SAME.filter { group -> group.any { it in words } }.flatten()

/**
 * What [draft] could be confirming, the likeliest first. These are offers only: nothing is confirmed unless
 * the owner picks one.
 */
fun Book.offers(draft: EntryDraft, today: LocalDate): List<Offer> {
    val date = LocalDate.ofEpochDay(draft.date)

    // The earliest open date of each item that fits, at most three.
    fun bills(fits: (Due) -> Boolean) = openDues(date.plusDays(EARLY_DAYS))
        .filter(fits)
        .distinctBy { it.item.id }
        .take(3)
        .map { Offer(Confirms.Bill(it.item.id, it.date.toEpochDay()), it.item.name, it.date) }

    return when (draft.type) {
        EntryType.EXPENSE -> {
            val words = wider(itemWords(draft.note))
            bills { due ->
                due.item.cardId == null && due.item.lenderId == null &&
                    wider(itemWords(due.item.name)).any { it in words }
            }
        }
        EntryType.TRANSFER -> bills { due -> draft.toId != null && due.item.cardId == draft.toId }
        EntryType.INCOME -> paydayOffers(draft, date, today)
        EntryType.REPAY -> {
            val lender = draft.personRow(accounts)?.id
            bills { due -> lender != null && due.item.lenderId == lender }
        }
        EntryType.REFUND, EntryType.OPENING, EntryType.CHARGE, EntryType.RUNNING, EntryType.LOAN,
        EntryType.BORROW, EntryType.LEND, EntryType.COLLECT, EntryType.GIVE_UP, EntryType.CARD_FOR,
        EntryType.OWED_BY_ME, EntryType.OWED_TO_ME,
        -> emptyList()
    }
}

// Only for a salary. The payday nearest the date of the entry, late or just ahead.
private fun Book.paydayOffers(draft: EntryDraft, date: LocalDate, today: LocalDate): List<Offer> {
    val salary = accounts.find { it.kind == AccountKind.INCOME && it.name.equals("Salary", ignoreCase = true) }
    val since = settings.recordsSince ?: return emptyList()
    if (salary == null || draft.categoryId != salary.id) return emptyList()
    val paydays = paydays()
    return paydays.between(date.minusDays(31), date.plusDays(7))
        .filter { it.date > since && !isReceived(paydays, it.scheduled, today) }
        .sortedBy { abs(ChronoUnit.DAYS.between(date, it.date)) }
        .take(2)
        .map { Offer(Confirms.Pay(it.scheduled.toEpochDay()), "", it.date) }
}
