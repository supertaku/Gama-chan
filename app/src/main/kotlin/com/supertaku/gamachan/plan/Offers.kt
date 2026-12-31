package com.supertaku.gamachan.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.log.itemWords
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.plainAmount
import com.supertaku.gamachan.ui.shortDay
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
        .map { Offer(Confirms.Bill(it.item.id, it.key.toEpochDay()), it.item.name, it.date) }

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

/** A saved entry that no one was asked about yet, as [draft], and that may have paid a bill or been a payday. */
data class Unasked(val entry: Entry, val draft: EntryDraft)

/** The first of the entries with these [ids] that a bill or payday fits and that is not tied to one already. */
fun Book.unasked(ids: Set<Long>, today: LocalDate): Unasked? {
    if (ids.isEmpty()) return null
    val tied = plans.settled.mapNotNull { it.transactionId } + plans.paydays.mapNotNull { it.transactionId }
    return entries.asSequence()
        .filter { it.transaction.id in ids && it.transaction.id !in tied }
        .mapNotNull { entry -> entry.toDraft()?.let { Unasked(entry, it) } }
        .firstOrNull { offers(it.draft, today).isNotEmpty() }
}

/** Whether [draft] can still be confirming [confirms], after something in it was changed. */
fun Book.fits(draft: EntryDraft, confirms: Confirms, today: LocalDate): Boolean =
    offers(draft, today).any { it.confirms == confirms }

/**
 * [picked] in place of [before]. A planned repayment brings the interest it was planned with, unless some was
 * typed already. Picking something else takes it away again.
 */
fun EntryDraft.confirming(before: Confirms?, picked: Confirms?, book: Book): EntryDraft {
    fun planned(target: Confirms?): String = (target as? Confirms.Bill)
        ?.let { bill -> book.plans.planned.find { it.id == bill.plannedId }?.interest }
        ?.let(::plainAmount).orEmpty()

    val typed = if (interest == planned(before)) "" else interest
    return copy(interest = typed.ifBlank { planned(picked) })
}

/** The bills and paydays an entry may be confirming. None is picked until the owner picks it. */
@Composable
fun BillOffers(
    draft: EntryDraft,
    confirms: Confirms?,
    book: Book,
    tag: String,
    titled: Boolean = true,
    onPick: (Confirms?) -> Unit,
) {
    val today = currentDay()
    val offers = book.offers(draft, today)
    if (offers.isEmpty()) return
    if (titled) FieldLabel(stringResource(R.string.offer_title))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        offers.forEachIndexed { index, offer ->
            val selected = offer.confirms == confirms
            val day = shortDay(offer.date, today)
            val label = when (offer.confirms) {
                is Confirms.Pay -> stringResource(R.string.offer_payday, day)
                is Confirms.Bill -> stringResource(R.string.offer_bill, offer.name, day)
            }
            PillChip(
                label,
                selected = selected,
                // A second tap takes it off again.
                onClick = { onPick(offer.confirms.takeUnless { selected }) },
                modifier = Modifier.testTag("$tag$index"),
            )
        }
    }
}

// Only for a salary. The payday nearest the date of the entry, late or just ahead.
private fun Book.paydayOffers(draft: EntryDraft, date: LocalDate, today: LocalDate): List<Offer> {
    val salary = accounts.find { it.kind == AccountKind.INCOME && it.isStarter("Salary") }
    val since = settings.paydaysSince ?: return emptyList()
    if (salary == null || draft.categoryId != salary.id) return emptyList()
    val paydays = paydays()
    return paydays.between(date.minusDays(31), date.plusDays(7))
        .filter { it.date > since && !isReceived(paydays, it.scheduled, today) }
        .sortedBy { abs(ChronoUnit.DAYS.between(date, it.date)) }
        .take(2)
        .map { Offer(Confirms.Pay(it.scheduled.toEpochDay()), "", it.date) }
}
