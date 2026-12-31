package com.supertaku.gamachan.entry

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.shortDay

// An expense typed in after its account was counted would be taken off twice: once by the correction that
// count made, and again by the entry itself.

/**
 * The correction that may have counted this already: the first on the account it comes out of, from its date
 * on. Null for anything but a new expense or card charge with an amount.
 */
fun Book.correctionAfter(draft: EntryDraft): Entry? {
    if (draft.id != null || draft.type != EntryType.EXPENSE && draft.type != EntryType.CHARGE) return null
    if ((parseCentavos(draft.amount) ?: 0L) <= 0L) return null
    return entries
        .filter {
            val event = it.transaction.event
            event is Event.BalanceCorrection && event.account.id == draft.accountId &&
                it.transaction.date.toEpochDay() >= draft.date
        }
        .minWithOrNull(compareBy<Entry> { it.transaction.date.toEpochDay() }.thenBy { it.transaction.id })
}

/**
 * The id of the correction the owner agreed to lower and by how much. Null when nothing was agreed, or when
 * what was typed since means another correction, or none, is offered: it is never done unseen.
 */
fun EntryDraft.countedAlready(book: Book): Pair<Long, Long>? {
    val offered = book.correctionAfter(this)?.transaction?.id ?: return null
    if (offered != lowerCorrectionId) return null
    return offered to (parseCentavos(amount) ?: return null)
}

/** The switch that takes a new expense out of the correction that may have counted it. Off until turned on. */
@Composable
fun CorrectionOffer(draft: EntryDraft, book: Book, onChange: (EntryDraft) -> Unit, tag: String = "lower_correction") {
    val correction = book.correctionAfter(draft) ?: return
    val event = correction.transaction.event as Event.BalanceCorrection
    val day = shortDay(correction.transaction.date, currentDay())
    val after = event.change + (parseCentavos(draft.amount) ?: return)

    @Composable
    fun difference(change: Long): String = when {
        change < 0 -> stringResource(R.string.correction_missing, formatPesos(-change))
        change > 0 -> stringResource(R.string.correction_extra, formatPesos(change))
        else -> stringResource(R.string.correction_none)
    }

    val on = draft.lowerCorrectionId == correction.transaction.id
    SwitchRow(
        title = stringResource(R.string.correction_offer, day),
        note = if (on) {
            stringResource(R.string.correction_lowered, difference(event.change), difference(after))
        } else {
            stringResource(R.string.correction_offer_note)
        },
        checked = on,
        onChange = { yes -> onChange(draft.copy(lowerCorrectionId = if (yes) correction.transaction.id else null)) },
        modifier = Modifier.testTag(tag),
    )
}
