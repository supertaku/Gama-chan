package com.supertaku.gamachan.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.CorrectionOffer
import com.supertaku.gamachan.entry.EntryFields
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.accountLabel
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.offers
import com.supertaku.gamachan.receipt.PhotoNotes
import com.supertaku.gamachan.receipt.pickDate
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.plainAmount
import com.supertaku.gamachan.ui.shortDay
import java.time.LocalDate

/** What was typed, one card to an entry. Nothing is saved until Save, which saves them all or none. */
@Composable
fun ConfirmScreen(
    form: Form.Confirm,
    book: Book,
    message: String?,
    onChange: (Form.Confirm) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val resources = LocalResources.current
    val cards = form.cards
    val missing = cards.map { it.missing(book.accounts) }
    val needed = missing.flatten().distinct().sorted().joinToString {
        resources.getString(
            when (it) {
                Missing.DIRECTION -> R.string.needed_direction
                Missing.AMOUNT -> R.string.needed_amount
                Missing.PERSON -> R.string.needed_person
                Missing.ACCOUNT -> R.string.needed_account
                Missing.DESTINATION -> R.string.needed_destination
                Missing.CATEGORY -> R.string.needed_category
                Missing.DATE -> R.string.needed_date
            },
        )
    }

    fun replace(index: Int, card: LogCard) {
        // A bill or payday picked for this entry is dropped once the entry no longer fits it.
        val fits = card.confirms == null ||
            book.offers(card.draft, LocalDate.now()).any { it.confirms == card.confirms }
        val next = if (fits) card else card.copy(confirms = null)
        onChange(form.copy(cards = cards.mapIndexed { i, old -> if (i == index) next else old }))
    }

    FormScreen(
        title = pluralStringResource(R.plurals.confirm_title, cards.size, cards.size),
        tag = "screen_Confirm",
        message = message ?: needed.ifEmpty { null }?.let { stringResource(R.string.still_needed, it) },
        onClose = onClose,
        onSave = onSave,
        // A usual entry was not typed, so closing it untouched loses nothing.
        unsaved = cards != form.start,
        canSave = needed.isEmpty(),
        carded = false,
    ) {
        cards.forEachIndexed { index, card ->
            key(index) {
                FloatingCard(Modifier.testTag("card_$index"), spacing = 10.dp) {
                    val open = form.open == index
                    PhotoNotes(card, book.accounts, onDate = { replace(index, card.pickDate(it)) })
                    if (open) {
                        OpenCard(card, book, onChange = { replace(index, it) })
                    } else {
                        Summary(card, book.accounts, "card_${index}_")
                    }
                    Offers(card, book, index, onPick = { replace(index, card.confirming(it, book)) })
                    // An open card has it among its fields.
                    if (!open) {
                        CorrectionOffer(
                            card.draft,
                            book,
                            onChange = { replace(index, card.copy(draft = it)) },
                            tag = "lower_correction_$index",
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            { onChange(form.copy(open = if (open) null else index)) },
                            Modifier.heightIn(min = 48.dp).testTag(if (open) "done_$index" else "change_$index"),
                        ) { Text(stringResource(if (open) R.string.done else R.string.change)) }
                        if (cards.size > 1) {
                            TextButton(
                                {
                                    onChange(
                                        form.copy(cards = cards.filterIndexed { i, _ -> i != index }, open = null),
                                    )
                                },
                                Modifier.heightIn(min = 48.dp).testTag("remove_$index"),
                            ) { Text(stringResource(R.string.remove)) }
                        }
                    }
                }
            }
        }
    }
}

// A planned repayment brings the interest it was planned with, unless some was typed already. Picking
// something else takes it away again.
private fun LogCard.confirming(picked: Confirms?, book: Book): LogCard {
    fun planned(target: Confirms?): String = (target as? Confirms.Bill)
        ?.let { bill -> book.plans.planned.find { it.id == bill.plannedId }?.interest }
        ?.let(::plainAmount).orEmpty()

    val typed = if (draft.interest == planned(confirms)) "" else draft.interest
    return copy(confirms = picked, draft = draft.copy(interest = typed.ifBlank { planned(picked) }))
}

/** The bills and paydays this entry may be confirming. None is picked until the owner picks it. */
@Composable
private fun Offers(card: LogCard, book: Book, cardIndex: Int, onPick: (Confirms?) -> Unit) {
    val today = LocalDate.now()
    val offers = book.offers(card.draft, today)
    if (offers.isEmpty()) return
    FieldLabel(stringResource(R.string.offer_title))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        offers.forEachIndexed { index, offer ->
            val selected = offer.confirms == card.confirms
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
                modifier = Modifier.testTag("offer_${cardIndex}_$index"),
            )
        }
    }
}

/** Every field of the full form, to change this entry where it is. */
@Composable
private fun OpenCard(card: LogCard, book: Book, onChange: (LogCard) -> Unit) {
    if (card.amounts.isNotEmpty()) {
        FieldLabel(stringResource(R.string.amount_which))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            card.amounts.forEachIndexed { index, choice ->
                PillChip(
                    choice.amount,
                    selected = choice.amount == card.draft.amount,
                    onClick = { onChange(card.pick(choice)) },
                    modifier = Modifier.testTag("pick_$index"),
                )
            }
        }
    }
    val hint = stringResource(R.string.suggested_hint)
    EntryFields(
        draft = card.draft,
        book = book,
        onChange = { onChange(card.changed(it, book.accounts, book.entries)) },
        accountHint = hint.takeIf { card.accountSuggested },
        categoryHint = hint.takeIf { card.categorySuggested },
        toHint = hint.takeIf { card.toSuggested },
    )
}

/** The entry at a glance. What is missing is in the error colour. */
@Composable
private fun Summary(card: LogCard, accounts: List<AccountRow>, tag: String) {
    val draft = card.draft
    fun name(id: Long?) = accounts.find { it.id == id }?.name

    val paysCard = draft.type == EntryType.TRANSFER &&
        accounts.find { it.id == draft.toId }?.kind == AccountKind.CREDIT_CARD
    // A loan with nothing chosen says so where the type goes.
    val type = stringResource(if (paysCard) R.string.kind_card_payment else draft.type.label)
    Line(
        R.string.field_type,
        type.takeIf { draft.type != EntryType.LOAN },
        "${tag}type",
        suggested = card.typeSuggested,
    )

    val cents = parseCentavos(draft.amount)
    val amount = when {
        draft.amount.isBlank() && card.amounts.isNotEmpty() -> null
        cents == null || draft.amount.isBlank() -> draft.amount.ifBlank { null }
        else -> formatTypedPesos(cents)
    }
    val whichAmount = if (card.amounts.isEmpty()) R.string.amount_type else R.string.amount_which
    Column {
        FieldLabel(stringResource(R.string.field_amount))
        Text(
            amount ?: stringResource(whichAmount),
            style = with(MaterialTheme.typography) { if (amount == null) headlineSmall else displaySmall },
            color = if (amount == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.testTag("${tag}amount"),
        )
    }
    if (draft.type.isLoan) {
        val who = draft.personName(accounts)
        val new = draft.type.addsPerson && who.isNotEmpty() &&
            accounts.none { it.kind.isLoan && it.name.trim().equals(who, ignoreCase = true) }
        Line(
            R.string.field_who,
            who.ifEmpty { null },
            "${tag}person",
            note = stringResource(R.string.person_new).takeIf { new },
        )
    }
    if (draft.type.hasAccount) {
        Line(accountLabel(draft.type), name(draft.accountId), "${tag}account", suggested = card.accountSuggested)
    }
    if (draft.type == EntryType.REPAY && draft.interest.isNotBlank()) {
        val interest = parseCentavos(draft.interest)?.let(::formatTypedPesos) ?: draft.interest
        Line(R.string.field_interest, interest, "${tag}interest")
    }
    if (draft.type == EntryType.TRANSFER) {
        Line(R.string.field_to, name(draft.toId), "${tag}to", suggested = card.toSuggested)
    }
    if (draft.takesFee(accounts) && draft.fee.isNotBlank()) {
        Line(R.string.fee, parseCentavos(draft.fee)?.let(::formatTypedPesos) ?: draft.fee, "${tag}fee")
    }
    if (draft.categoryChoices(accounts).isNotEmpty()) {
        Line(R.string.field_category, name(draft.categoryId), "${tag}category", suggested = card.categorySuggested)
    }
    // While a photo's date could be either of two, neither is shown as the answer.
    val day = date(draft).takeUnless { card.photo?.dateOpen == true }
    Line(R.string.field_date, day, "${tag}date")
    Line(R.string.note, draft.note.ifBlank { stringResource(R.string.note_none) }, "${tag}note")
}

@Composable
private fun date(draft: EntryDraft): String =
    formatDay(LocalResources.current, LocalDate.ofEpochDay(draft.date), LocalDate.now())

@Composable
private fun Line(label: Int, value: String?, tag: String, suggested: Boolean = false, note: String? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(0.35f),
        )
        Column(Modifier.weight(0.65f)) {
            Text(
                value ?: stringResource(R.string.choose),
                style = MaterialTheme.typography.bodyLarge,
                color = if (value == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.testTag(tag),
            )
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            if (suggested && value != null) {
                Text(
                    stringResource(R.string.suggested),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("${tag}_suggested"),
                )
            }
        }
    }
}
