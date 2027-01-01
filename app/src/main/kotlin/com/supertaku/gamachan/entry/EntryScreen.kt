package com.supertaku.gamachan.entry

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Door
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.BudgetChoice
import com.supertaku.gamachan.cards.openingOf
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.OwnName
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.SystemAccounts
import com.supertaku.gamachan.goals.goalsIn
import com.supertaku.gamachan.history.ownName
import com.supertaku.gamachan.plan.BillOffers
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.PayWay
import com.supertaku.gamachan.plan.confirming
import com.supertaku.gamachan.plan.fits
import com.supertaku.gamachan.receipt.PhotoNote
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.FilledTonalButton
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate

private const val DAY_MILLIS = 86_400_000L

/** An entry by hand: any new one, a new loan, a new installment, or a saved one being changed. */
@Composable
fun EntryScreen(
    form: Form.Entry,
    book: Book,
    message: String?,
    onChange: (Form.Entry) -> Unit,
    onSave: () -> Unit,
    onDelete: (Long) -> Unit,
    /** Someone there is a loan with was picked. */
    onPerson: (AccountRow) -> Unit,
    onClose: () -> Unit,
    /** For a new installment: it is paid another way. */
    onWay: (PayWay) -> Unit = {},
    /** For a new installment: the account of this kind that it is on is not there yet. */
    onAddAccount: (AccountKind) -> Unit = {},
) {
    val draft = form.draft
    val id = draft.id
    val today = currentDay()
    val installment = draft.type == EntryType.RUNNING || draft.installment && draft.onCard(book.accounts)
    // Loan is only a way to someone's own sheet, or to the form for a new one.
    val picking = id == null && form.door == Door.ENTRY && draft.type == EntryType.LOAN

    fun change(next: EntryDraft) {
        // A bill picked for this entry is dropped once the entry no longer fits it.
        val fits = form.confirms?.takeIf { book.fits(next, it, today) }
        onChange(form.copy(draft = next, confirms = fits))
    }

    FormScreen(
        title = stringResource(
            when {
                id != null -> R.string.entry_edit
                form.door == Door.LOAN -> R.string.loan_new
                form.door == Door.INSTALLMENT -> R.string.installment_new
                form.door == Door.TRANSFER -> R.string.type_transfer
                draft.type == EntryType.CHARGE -> draft.type.label
                else -> R.string.entry_new
            },
        ),
        tag = "screen_Entry",
        message = message,
        onClose = onClose,
        onSave = onSave.takeUnless { picking },
        // Looking at another type is not typing anything.
        unsaved = draft != form.start && (id != null || draft != form.start.withType(draft.type, book.accounts)),
    ) {
        if (form.photoFailed) PhotoNote(stringResource(R.string.receipt_unreadable), "photo_failed")
        when {
            form.door == Door.LOAN -> LoanForm(draft, book, ::change)
            // A saved one is changed in the form it was made in.
            form.door == Door.INSTALLMENT || id != null && installment -> InstallmentForm(
                draft,
                book,
                ::change,
                form.way.takeIf { id == null },
                onWay,
                onAddAccount,
            )
            picking -> {
                TypeRow(draft, book.accounts, ::change)
                LoanPeople(book, onPerson) {
                    val loan = EntryDraft(date = today.toEpochDay(), type = EntryType.LOAN, amount = draft.amount)
                    onChange(Form.Entry(loan, door = Door.LOAN))
                }
            }
            else -> {
                // Opened from the page of an account, it is a transfer out of that one and nothing else.
                val transfer = form.door == Door.TRANSFER
                EntryFields(draft, book, ::change, fixedType = transfer, asksFrom = !transfer, asksAddTo = form.confirms !is Confirms.Pay)
                if (id == null) {
                    BillOffers(draft, form.confirms, book, "offer_") {
                        onChange(form.copy(draft = draft.confirming(form.confirms, it, book), confirms = it))
                    }
                }
            }
        }

        if (id != null) {
            if (installment) EndedFields(draft, ::change)
            // Deleting a running installment does not give back what it took off the opening balance.
            val text = if (draft.type == EntryType.RUNNING) R.string.delete_running_text else R.string.delete_text
            DeleteButton(text = text) { onDelete(id) }
        }
    }
}

/** Expense, income, transfer or loan. */
@Composable
private fun TypeRow(draft: EntryDraft, accounts: List<AccountRow>, onChange: (EntryDraft) -> Unit) {
    SectionSwitch(
        options = EntryType.ROW,
        selected = when {
            draft.type.isLoan -> EntryType.LOAN
            draft.type == EntryType.REFUND -> EntryType.INCOME
            else -> draft.type
        },
        name = { stringResource(it.label) },
        tag = { "type_${it.name}" },
        onPick = {
            // A second tap keeps what was said to have happened with a loan, and that income was a refund.
            val same = it == EntryType.LOAN && draft.type.isLoan || it == EntryType.INCOME && draft.type == EntryType.REFUND
            if (!same) onChange(draft.withType(it, accounts))
        },
        inset = true,
    )
}

/** Offered when the card has an opening balance that the new installment may already be part of. */
@Composable
internal fun LowerOpening(draft: EntryDraft, book: Book, onChange: (EntryDraft) -> Unit) {
    val card = draft.accountId ?: return
    val opening = book.ledger.openingOf(card)?.event as? Event.OpeningBalance ?: return
    SwitchRow(
        title = stringResource(R.string.lower_opening),
        note = stringResource(R.string.lower_opening_note, formatPesos(opening.amount)),
        checked = draft.lowerOpening,
        onChange = { onChange(draft.copy(lowerOpening = it)) },
        modifier = Modifier.testTag("lower_opening"),
    )
}

/**
 * The fields of one entry, used by the form and by a card on the confirm screen. A hint is shown under
 * the account, destination or category it is about. With [fixedType] the type cannot be changed, as when
 * paying a bill.
 */
@Composable
fun EntryFields(
    draft: EntryDraft,
    book: Book,
    onChange: (EntryDraft) -> Unit,
    accountHint: String? = null,
    categoryHint: String? = null,
    toHint: String? = null,
    fixedType: Boolean = false,
    /** It pays a bill, which counts in no budget. */
    paysBill: Boolean = false,
    /** False when it is settled which account it is about. */
    asksFrom: Boolean = true,
    /** False for pay, which is split over the goals in another way. */
    asksAddTo: Boolean = true,
    /** The account was not chosen: it is a guess. */
    accountOpen: Boolean = false,
) {
    val accounts = book.accounts
    val opening = draft.type == EntryType.OPENING
    // A loan from before moves no money now, so what was owed is all it says.
    val owedBefore = draft.type == EntryType.OWED_BY_ME || draft.type == EntryType.OWED_TO_ME
    val account = accounts.find { it.id == draft.accountId }
    if (opening) {
        Text(stringResource(R.string.kind_opening_balance))
        Text(stringResource(R.string.field_account, account?.name.orEmpty()))
    } else if (owedBefore || draft.type == EntryType.CHARGE || draft.type == EntryType.GIVE_UP) {
        // A new one has it as the title already.
        if (draft.id != null) Text(stringResource(draft.type.label), style = MaterialTheme.typography.titleMedium)
    } else if (!fixedType) {
        TypeRow(draft, accounts, onChange)
        if (draft.type.isLoan) LoanChoice(draft, accounts, onChange)
    }

    AmountField(
        value = draft.amount,
        label = when {
            draft.installment && draft.onCard(accounts) -> R.string.field_price
            owedBefore -> R.string.field_opening_owed
            !opening -> R.string.field_amount
            account?.kind?.isCard == true -> R.string.field_opening_owed
            else -> R.string.field_opening_money
        },
        tag = "amount",
        onChange = { onChange(draft.copy(amount = it)) },
    )
    if (!fixedType && (draft.type == EntryType.INCOME || draft.type == EntryType.REFUND)) {
        SwitchRow(
            title = stringResource(R.string.refund_switch),
            note = null,
            checked = draft.type == EntryType.REFUND,
            onChange = { onChange(draft.withType(if (it) EntryType.REFUND else EntryType.INCOME, accounts)) },
            modifier = Modifier.testTag("refund"),
        )
    }

    if (draft.type.isLoan) PersonField(draft, book, onChange, fixed = fixedType)

    if (!opening && draft.type.hasAccount) {
        if (asksFrom) {
            AccountChoice(
                label = accountLabel(draft.type),
                options = draft.accountOptions(accounts),
                selected = draft.accountId,
                tag = "account",
                onPick = { onChange(draft.withAccount(it, accounts)) },
            )
        }
        if (accountHint != null) Hint(accountHint, "account_hint")
        ShortageNote(book, draft)
    }
    if (draft.type == EntryType.TRANSFER) {
        AccountChoice(
            label = R.string.field_to,
            options = draft.toChoices(accounts),
            selected = draft.toId,
            tag = "to",
            spot = Spot.TO,
            onPick = { onChange(draft.copy(toId = it)) },
        )
        if (toHint != null) Hint(toHint, "to_hint")
        if (draft.takesFee(accounts)) {
            AmountField(draft.fee, R.string.field_fee, "fee", Spot.FEE) { onChange(draft.copy(fee = it)) }
            if (draft.id == null) GoalOfTransfer(draft, book, onChange)
        }
    }
    if (draft.onCard(accounts)) PaymentsFields(draft, accounts, onChange)
    if (draft.type == EntryType.REPAY) {
        AmountField(draft.interest, R.string.field_interest, "interest", Spot.INTEREST) { onChange(draft.copy(interest = it)) }
    }
    if (draft.type == EntryType.CHARGE) ChargeChoice(draft, book, onChange)
    val categories = draft.categoryChoices(accounts)
    if (categories.isNotEmpty()) {
        CategoryChoice(stringResource(R.string.field_category), categories, draft.categoryId) {
            onChange(draft.withCategory(it))
        }
        if (categoryHint != null) Hint(categoryHint, "category_hint")
        val spends = draft.type == EntryType.EXPENSE || draft.type == EntryType.REFUND
        if (draft.categoryId == null && spends && !paysBill) Hint(stringResource(R.string.category_none), "category_none")
        if (!paysBill) BudgetChoice(draft, book) { onChange(draft.copy(budgetId = it)) }
        if (asksAddTo) AddToChoice(draft, book, accountOpen = accountOpen, onChange = onChange)
    }

    DateField(LocalDate.ofEpochDay(draft.date)) { onChange(draft.copy(date = it.toEpochDay())) }
    CorrectionOffer(draft, book, onChange)
    if (!opening) NoteField(draft, onChange)
}

@Composable
internal fun NoteField(
    draft: EntryDraft,
    onChange: (EntryDraft) -> Unit,
    @StringRes label: Int = R.string.field_note,
    @StringRes hint: Int = R.string.field_note_hint,
) {
    OutlinedTextField(
        value = draft.note,
        onValueChange = { onChange(draft.copy(note = it.take(100))) },
        label = { Text(stringResource(label)) },
        placeholder = { Text(stringResource(hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().testTag("note"),
    )
}

/**
 * Offered when money is set aside where a new transfer comes from. Unless it is said to be that money, the
 * goal keeps its hold on the account the money left.
 */
@Composable
private fun GoalOfTransfer(draft: EntryDraft, book: Book, onChange: (EntryDraft) -> Unit) {
    val goals = book.goalsIn(draft.accountId)
    if (goals.isEmpty()) return
    val none = stringResource(R.string.transfer_no_goal)
    val picked = goals.find { it.goal.id == draft.goalId }
    Choice(
        label = stringResource(R.string.transfer_goal),
        options = listOf(null) + goals,
        selected = picked,
        name = { it?.goal?.name ?: none },
        tag = { "goal_${it?.goal?.id ?: "none"}" },
        onPick = { onChange(draft.copy(goalId = it?.goal?.id)) },
    )
    if (picked != null) {
        SwitchRow(
            title = stringResource(R.string.transfer_keep, picked.goal.name),
            note = stringResource(if (draft.keepsGoal) R.string.transfer_keep_on else R.string.transfer_keep_off, picked.goal.name),
            checked = draft.keepsGoal,
            onChange = { onChange(draft.copy(keepsGoal = it)) },
            modifier = Modifier.testTag("keeps_goal"),
        )
    }
}

/** What the account of this type of entry is called. */
@StringRes
fun accountLabel(type: EntryType): Int = when (type) {
    EntryType.EXPENSE, EntryType.REPAY -> R.string.field_paid_from
    EntryType.INCOME, EntryType.BORROW, EntryType.COLLECT -> R.string.field_goes_into
    EntryType.REFUND -> R.string.field_goes_back
    EntryType.CHARGE, EntryType.RUNNING, EntryType.CARD_FOR -> R.string.planned_card_field
    // The last ones have no account to show.
    EntryType.TRANSFER, EntryType.OPENING, EntryType.LEND, EntryType.LOAN, EntryType.GIVE_UP,
    EntryType.OWED_BY_ME, EntryType.OWED_TO_ME,
    -> R.string.field_from
}

/** Interest or a fee, which are the app's own categories. A saved entry may have another, kept as a choice. */
@Composable
private fun ChargeChoice(draft: EntryDraft, book: Book, onChange: (EntryDraft) -> Unit) {
    val own = listOf(SystemAccounts.INTEREST.id, SystemAccounts.FEES.id)
    val interest = ownName(book, OwnName.INTEREST)
    val fees = ownName(book, OwnName.FEES)
    Choice(
        label = stringResource(R.string.field_charge),
        options = (own + listOfNotNull(draft.categoryId)).distinct(),
        selected = draft.categoryId,
        name = { id ->
            when (id) {
                SystemAccounts.INTEREST.id -> interest
                SystemAccounts.FEES.id -> fees
                else -> book.accounts.find { it.id == id }?.name.orEmpty()
            }
        },
        tag = { "charge_$it" },
        spot = Spot.CATEGORY,
        onPick = { onChange(draft.copy(categoryId = it)) },
    )
}

@Composable
private fun Hint(text: String, tag: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
internal fun AmountField(
    value: String,
    @StringRes label: Int,
    tag: String,
    spot: Spot = Spot.AMOUNT,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(20)) },
        label = { Text(stringResource(label)) },
        prefix = { Text(stringResource(R.string.peso_prefix)) },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        isError = troubled(spot),
        modifier = Modifier.spot(spot).fillMaxWidth().testTag(tag),
    )
}

/** No account is picked for the owner: the last one used is never filled in quietly. */
@Composable
internal fun AccountChoice(
    @StringRes label: Int,
    options: List<AccountRow>,
    selected: Long?,
    tag: String,
    @StringRes none: Int = R.string.no_accounts,
    name: @Composable (AccountRow) -> String = { it.name },
    spot: Spot = Spot.ACCOUNT,
    onPick: (Long) -> Unit,
) {
    Choice(
        label = stringResource(label),
        options = options,
        selected = options.find { it.id == selected },
        name = name,
        tag = { "${tag}_${it.id}" },
        spot = spot,
        onPick = { onPick(it.id) },
    )
    if (options.isEmpty()) Text(stringResource(none))
}

@Composable
internal fun DateField(date: LocalDate, @StringRes label: Int = R.string.field_date, onPick: (LocalDate) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val today = currentDay()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(label))
        FilledTonalButton({ picking = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("date")) {
            Text(formatDay(LocalResources.current, date, today))
        }
    }

    if (picking) EntryDatePicker(initial = date, first = null, onPick = onPick, onClose = { picking = false })
}

/** A day up to today, and from [first] on if one is given. With no [initial] day, one must be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EntryDatePicker(initial: LocalDate?, first: LocalDate?, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val today = currentDay()
    // The picker counts in UTC, so days are turned into milliseconds without any time zone.
    val from = first?.let { it.toEpochDay() * DAY_MILLIS } ?: Long.MIN_VALUE
    val last = today.toEpochDay() * DAY_MILLIS
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial?.let { it.toEpochDay() * DAY_MILLIS },
        yearRange = 2000..maxOf(today.year, initial?.year ?: today.year),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in from..last
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / DAY_MILLIS)) }
                    onClose()
                },
                modifier = Modifier.testTag("date_ok"),
                enabled = state.selectedDateMillis != null,
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClose, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
        },
    ) {
        DatePicker(state)
    }
}

/** Deleting asks first, with [title] and [text]. */
@Composable
fun DeleteButton(
    @StringRes title: Int = R.string.delete_title,
    @StringRes text: Int = R.string.delete_text,
    onDelete: () -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }

    TextButton({ asking = true }, Modifier.heightIn(min = 48.dp).testTag("delete")) {
        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
    }
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(title)) },
            text = { Text(stringResource(text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        asking = false
                        onDelete()
                    },
                    modifier = Modifier.testTag("confirm_delete"),
                    sound = Sound.DELETE,
                ) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton({ asking = false }, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
