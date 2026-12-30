package com.supertaku.gamachan.receipt

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.log.AmountChoice
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.guessed
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

/** What a card filled in from a photo has to remember about it. Neither the photo nor its text is part of it. */
data class PhotoRead(
    /** The days the written date could be, as days since 1970-01-01, when it could be either of two. */
    val dates: List<Long> = emptyList(),
    val dateChosen: Boolean = false,
    /** No date was found, so the card says it took today. */
    val noDate: Boolean = false,
    /** In centavos, already counted in the amount. */
    val fee: Long = 0,
) : Serializable {
    /** The owner still has to say which day it was. */
    val dateOpen: Boolean get() = dates.size > 1 && !dateChosen
}

/** The card for one receipt. What the picture does not make plain is left for the owner. */
fun receiptCard(receipt: Receipt, accounts: List<AccountRow>, entries: List<Entry>, today: LocalDate): LogCard {
    val amounts = receipt.amounts.map(::plainAmount)
    val blank = EntryDraft(
        date = (receipt.dates.singleOrNull() ?: today).toEpochDay(),
        type = EntryType.EXPENSE,
        amount = amounts.singleOrNull().orEmpty(),
        note = receipt.store,
    )
    // A wallet's own screen says which account the money left.
    val wallet = receipt.wallet?.let { walletAccount(blank.accountChoices(accounts), it) }
    val card = LogCard(
        blank.copy(accountId = wallet?.id),
        accountSuggested = wallet != null,
        amounts = if (amounts.size > 1) amounts.map { AmountChoice(it, receipt.store) } else emptyList(),
        fullNote = receipt.store,
        photo = PhotoRead(
            dates = if (receipt.dates.size > 1) receipt.dates.map { it.toEpochDay() } else emptyList(),
            noDate = receipt.dates.isEmpty(),
            fee = if (amounts.size == 1) receipt.fee else 0,
        ),
    )
    // Category and account as the log bar suggests them.
    return card.guessed(accounts, entries)
}

// The one e-wallet with the wallet's name, or with none, the one bank account with it.
private fun walletAccount(choices: List<AccountRow>, wallet: String): AccountRow? {
    val named = choices.filter { it.name.contains(wallet, ignoreCase = true) }
    return named.filter { it.kind == AccountKind.EWALLET }
        .ifEmpty { named.filter { it.kind == AccountKind.BANK } }
        .singleOrNull()
}

/** The card once the owner says which of the two days it was. */
fun LogCard.pickDate(day: Long): LogCard = copy(draft = draft.copy(date = day), photo = photo?.copy(dateChosen = true))

/**
 * What a change to a card means for what was read from the photo. A date picked in the form answers which day
 * it was. A fee is inside the amount until the form has a box of its own for it, as a transfer between money
 * accounts does, and goes back into the amount when that box is gone.
 */
internal fun LogCard.afterChange(before: LogCard, accounts: List<AccountRow>): LogCard {
    val read = photo ?: return this
    val card = if (draft.date == before.draft.date) this else copy(photo = read.copy(dateChosen = true))

    val had = before.draft.takesFee(accounts)
    val has = card.draft.takesFee(accounts)
    if (read.fee <= 0 || had == has) return card
    val cents = parseCentavos(card.draft.amount) ?: return card
    val fee = plainAmount(read.fee)
    return when {
        // A fee the owner typed is left alone.
        has && card.draft.fee.isBlank() && cents > read.fee ->
            card.copy(draft = card.draft.copy(amount = plainAmount(cents - read.fee), fee = fee))
        had && before.draft.fee == fee ->
            card.copy(draft = card.draft.copy(amount = plainAmount(cents + read.fee), fee = ""))
        else -> card
    }
}
