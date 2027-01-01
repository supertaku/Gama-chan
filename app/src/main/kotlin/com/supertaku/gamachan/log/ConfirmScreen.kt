package com.supertaku.gamachan.log

import androidx.annotation.StringRes
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.BudgetChoice
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.entry.AddToChoice
import com.supertaku.gamachan.entry.CorrectionOffer
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryFields
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.PaymentsFields
import com.supertaku.gamachan.entry.ShortageNote
import com.supertaku.gamachan.entry.accountLabel
import com.supertaku.gamachan.goals.savingsGoal
import com.supertaku.gamachan.plan.BillOffers
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.GoalAmounts
import com.supertaku.gamachan.plan.UnusedAmount
import com.supertaku.gamachan.plan.confirming
import com.supertaku.gamachan.plan.fits
import com.supertaku.gamachan.plan.goalShares
import com.supertaku.gamachan.receipt.PhotoNotes
import com.supertaku.gamachan.receipt.pickDate
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.DropdownMenuItem
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TapText
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.capitalized
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.givesWay
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.oneLine
import com.supertaku.gamachan.ui.playedByPress
import com.supertaku.gamachan.ui.stitched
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
    /**
     * Set over a locked phone: every field is then for the app itself, which is given the cards. No bill, goal or
     * older entry is shown, and none is changed.
     */
    onFields: ((Form.Confirm) -> Unit)? = null,
) {
    val resources = LocalResources.current
    val quiet = onFields != null
    val cards = form.cards
    val missing = cards.map { it.missing(book.accounts, book.plans.budgets) }
    val needed = missing.flatten().distinct().sorted().joinToString {
        resources.getString(
            when (it) {
                Missing.DIRECTION -> R.string.needed_direction
                Missing.AMOUNT -> R.string.needed_amount
                Missing.PERSON -> R.string.needed_person
                Missing.ACCOUNT -> R.string.needed_account
                Missing.PAYMENTS -> R.string.needed_payments
                Missing.DESTINATION -> R.string.needed_destination
                Missing.BUDGET -> R.string.needed_budget
                Missing.DATE -> R.string.needed_date
            },
        )
    }

    fun replace(index: Int, card: LogCard) {
        // A bill or payday picked for this entry is dropped once the entry no longer fits it.
        val next = card.copy(confirms = card.confirms?.takeIf { book.fits(card.draft, it, LocalDate.now()) })
        val today = LocalDate.now()
        onChange(form.copy(cards = cards.mapIndexed { i, old -> if (i == index && !quiet) next.withGoals(book, today) else if (i == index) next else old }))
    }

    Sheet(
        title = pluralStringResource(R.plurals.confirm_title, cards.size, cards.size),
        tag = "screen_Confirm",
        message = message
            ?: needed.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.still_needed, it) },
        action = stringResource(R.string.save),
        onClose = onClose,
        onSave = onSave,
        // A usual entry was not typed, so closing it untouched loses nothing.
        unsaved = cards != form.start,
        canSave = needed.isEmpty(),
    ) {
        if (cards.size > 1) {
            Text(
                pluralStringResource(R.plurals.confirm_title, cards.size, cards.size),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
        }
        cards.forEachIndexed { index, card ->
            key(index) {
                if (index > 0) {
                    Spacer(Modifier.fillMaxWidth().height(2.dp).stitched(MaterialTheme.colorScheme.outlineVariant))
                }
                Column(Modifier.testTag("card_$index"), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    val open = form.open == index
                    val change = {
                        val next = form.copy(open = if (open) null else index)
                        if (onFields != null) onFields(next) else onChange(next)
                    }
                    if (open) {
                        PhotoNotes(card, book.accounts, onDate = { replace(index, card.pickDate(it)) })
                        OpenCard(card, book, onChange = { replace(index, it) })
                    } else {
                        Glance(card, book, index, quiet, onChange = { replace(index, it) }, onOpen = change)
                    }
                    if (!quiet) {
                        BillOffers(card.draft, card.confirms, book, "offer_${index}_") {
                            replace(index, card.copy(draft = card.draft.confirming(card.confirms, it, book), confirms = it))
                        }
                    }
                    val goals = card.goals
                    if (goals != null) {
                        val today = LocalDate.now()
                        val shares = remember(book, today) { book.goalShares(today) }
                        val savings = remember(book) { book.savingsGoal() }
                        val left = card.unused
                        if (savings != null && left != null) {
                            UnusedAmount(savings, left, "card_${index}_unused") { replace(index, card.copy(unused = it)) }
                        }
                        GoalAmounts(shares, goals, book, card.draft.accountId, "card_${index}_") { replace(index, card.copy(goals = it)) }
                    }
                    // An open card has it among its fields.
                    if (!open && !quiet) {
                        CorrectionOffer(
                            card.draft,
                            book,
                            onChange = { replace(index, card.copy(draft = it)) },
                            tag = "lower_correction_$index",
                        )
                    }
                    if (open || cards.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (open) {
                                TextButton(change, Modifier.heightIn(min = 48.dp).testTag("done_$index")) {
                                    Text(stringResource(R.string.done))
                                }
                            }
                            if (cards.size > 1) {
                                TextButton(
                                    {
                                        val rest = cards.filterIndexed { i, _ -> i != index }
                                        onChange(form.copy(cards = rest, open = null))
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
}

/** Every field of the full form, to change this entry where it is. */
@Composable
private fun OpenCard(card: LogCard, book: Book, onChange: (LogCard) -> Unit) {
    AmountPicks(card, onChange)
    val hint = stringResource(R.string.suggested_hint)
    EntryFields(
        draft = card.draft,
        book = book,
        onChange = { onChange(card.changed(it, book.accounts, book.entries)) },
        accountHint = hint.takeIf { card.accountSuggested },
        categoryHint = hint.takeIf { card.categorySuggested },
        toHint = hint.takeIf { card.toSuggested },
        paysBill = card.confirms is Confirms.Bill,
        asksAddTo = card.asksAddTo,
        accountOpen = card.accountSuggested,
    )
}

/** The numbers of a line that held several, to pick the amount from. */
@Composable
private fun AmountPicks(card: LogCard, onChange: (LogCard) -> Unit) {
    if (card.amounts.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
}

/**
 * The entry at a glance: what it is and how much, with the category and the account to tap. [onOpen] shows every
 * field. What is missing is in the error colour.
 */
@Composable
private fun Glance(
    card: LogCard,
    book: Book,
    index: Int,
    /** Says nothing of who is in the records. */
    quiet: Boolean,
    onChange: (LogCard) -> Unit,
    onOpen: () -> Unit,
) {
    val draft = card.draft
    val accounts = book.accounts
    val tag = "card_${index}_"
    val today = currentDay()
    fun name(id: Long?) = accounts.find { it.id == id }?.name
    fun pick(next: EntryDraft) = onChange(card.changed(next, accounts, book.entries))

    val paysCard = draft.type == EntryType.TRANSFER &&
        accounts.find { it.id == draft.toId }?.kind?.isCard == true
    // While a photo's date could be either of two, neither is shown as the answer.
    val dated = draft.date != today.toEpochDay() || card.photo != null
    val day = if (dated && card.photo?.dateOpen != true) {
        formatDay(LocalResources.current, LocalDate.ofEpochDay(draft.date), today)
    } else {
        null
    }
    val soft = MaterialTheme.colorScheme.onSurfaceVariant

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Happened(draft.type, paysCard, "${tag}type") { pick(draft.withType(it, accounts)) }
            }
            val touch = remember { MutableInteractionSource() }
            Box(Modifier.offset(x = 10.dp)) {
                IconButton(heard(Sound.FORM, onOpen), Modifier.size(48.dp).testTag("change_$index"), interactionSource = touch) {
                    LiveIcon(LiveIcons.Form, playedByPress(touch), soft, description = stringResource(R.string.change))
                }
            }
        }
        val cents = parseCentavos(draft.amount)
        val amount = when {
            draft.amount.isBlank() -> null
            cents == null -> draft.amount
            else -> formatTypedPesos(cents)
        }
        if (amount != null || card.amounts.isEmpty()) {
            Text(
                amount ?: stringResource(R.string.amount_type),
                style = with(MaterialTheme.typography) { if (amount == null) headlineSmall else displayMedium },
                color = if (amount == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .then(
                        if (amount == null) {
                            Modifier
                        } else {
                            Modifier.oneLine(MaterialTheme.typography.displayMedium.fontSize)
                        },
                    )
                    .testTag("${tag}amount"),
            )
        }
        val about = listOfNotNull(draft.note.capitalized().ifBlank { null }, day).joinToString(", ")
        if (about.isNotEmpty()) {
            Text(
                about,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
                color = soft,
                modifier = Modifier.testTag("${tag}title"),
            )
        }
    }
    AmountPicks(card, onChange)
    PhotoNotes(card, accounts, onDate = { onChange(card.pickDate(it)) })
    if (draft.type.isLoan) {
        val who = draft.personName(accounts)
        val new = draft.type.addsPerson && who.isNotEmpty() &&
            accounts.none { it.kind.isLoan && it.name.trim().equals(who, ignoreCase = true) }
        Line(
            R.string.field_who,
            who.ifEmpty { null },
            "${tag}person",
            note = stringResource(R.string.person_new).takeIf { new && !quiet },
        )
    }
    if (card.typeSuggested) Suggested("${tag}type_suggested")
    val categories = draft.categoryChoices(accounts)
    if (categories.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            CategoryChoice(stringResource(R.string.field_category), categories, draft.categoryId) {
                pick(draft.withCategory(it))
            }
            if (card.categorySuggested && draft.categoryId != null) Suggested("${tag}category_suggested")
            if (draft.categoryId == null && draft.type != EntryType.INCOME && card.confirms !is Confirms.Bill) {
                Text(
                    stringResource(R.string.category_none),
                    Modifier.testTag("${tag}category_none"),
                    style = MaterialTheme.typography.bodySmall,
                    color = soft,
                )
            }
        }
        if (card.confirms !is Confirms.Bill) BudgetChoice(draft, book, tag) { pick(draft.copy(budgetId = it)) }
        if (card.asksAddTo) AddToChoice(draft, book, tag, card.accountSuggested, quiet, ::pick)
    }
    if (draft.type.hasAccount) {
        AccountPills(accountLabel(draft.type), draft.accountOptions(accounts), draft.accountId, "${tag}account") {
            pick(draft.withAccount(it, accounts))
        }
        if (card.accountSuggested && draft.accountId != null) Suggested("${tag}account_suggested")
        ShortageNote(book, draft, "${tag}shortage", quiet, (card.confirms as? Confirms.Bill)?.let { BillDue(it.plannedId, it.due) })
    }
    if (draft.onCard(accounts)) PaymentsFields(draft, accounts, ::pick)
    if (draft.type == EntryType.REPAY && draft.interest.isNotBlank()) {
        val interest = parseCentavos(draft.interest)?.let(::formatTypedPesos) ?: draft.interest
        Line(R.string.field_interest, interest, "${tag}interest")
    }
    if (draft.type == EntryType.TRANSFER) {
        AccountPills(R.string.field_to, draft.toChoices(accounts), draft.toId, "${tag}to") { pick(draft.copy(toId = it)) }
        if (card.toSuggested && name(draft.toId) != null) Suggested("${tag}to_suggested")
    }
    if (draft.takesFee(accounts) && draft.fee.isNotBlank()) {
        Line(R.string.fee, parseCentavos(draft.fee)?.let(::formatTypedPesos) ?: draft.fee, "${tag}fee")
    }
}

/** What the entry says happened, in the owner's words. A tap offers the others. */
@Composable
private fun Happened(type: EntryType, paysCard: Boolean, tag: String, onPick: (EntryType) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    Box {
        TapText(
            stringResource(if (paysCard) R.string.said_card_payment else type.said),
            { choosing = true },
            Modifier.testTag(tag),
            style = MaterialTheme.typography.headlineSmall,
            color = if (type == EntryType.LOAN) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        )
        DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
            (if (type.isLoan) EntryType.LOANS else EntryType.PICKED).forEach { other ->
                DropdownMenuItem(
                    text = { Text(stringResource(other.said)) },
                    onClick = {
                        choosing = false
                        if (other != type) onPick(other)
                    },
                    modifier = Modifier.testTag("${tag}_${other.name}"),
                )
            }
        }
    }
}

/** "You spent" and the like, to stand over the amount. */
@get:StringRes
private val EntryType.said: Int
    get() = when (this) {
        EntryType.EXPENSE -> R.string.said_spent
        EntryType.INCOME -> R.string.said_received
        EntryType.REFUND -> R.string.said_got_back
        EntryType.TRANSFER -> R.string.said_moved
        EntryType.BORROW -> R.string.said_borrowed
        EntryType.REPAY -> R.string.said_repaid
        EntryType.LEND -> R.string.said_lent
        EntryType.COLLECT -> R.string.said_collected
        EntryType.CARD_FOR -> R.string.said_card_for
        EntryType.LOAN -> R.string.loan_what
        EntryType.OPENING, EntryType.CHARGE, EntryType.RUNNING, EntryType.GIVE_UP, EntryType.OWED_BY_ME,
        EntryType.OWED_TO_ME,
        -> label
    }

/** The accounts side by side, three to a row. */
@Composable
private fun AccountPills(
    @StringRes label: Int,
    options: List<AccountRow>,
    selected: Long?,
    tag: String,
    onPick: (Long) -> Unit,
) {
    val columns = if (largeLetters()) 1 else 3
    val card = MaterialTheme.colorScheme.surfaceContainer
    val page = MaterialTheme.colorScheme.background
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(label))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            options.chunked(columns).forEach { line ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    line.forEach { account ->
                        val on = account.id == selected
                        val touch = remember { MutableInteractionSource() }
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .givesWay(touch)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(if (on) Picked.copy(alpha = 0.2f).compositeOver(card) else page)
                                .then(if (on) Modifier.border(2.dp, Picked, CircleShape) else Modifier)
                                .selectable(on, touch, LocalIndication.current, role = Role.RadioButton, onClick = heard(Sound.CHOOSE) { onPick(account.id) })
                                .testTag("${tag}_${account.id}")
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                account.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    repeat(columns - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** The ring of the account picked. */
private val Picked = Color(0xFF2F8449)

/** Under something the owner did not type. */
@Composable
private fun Suggested(tag: String) {
    Text(
        stringResource(R.string.suggested_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun Line(label: Int, value: String?, tag: String, note: String? = null) {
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
        }
    }
}
