package com.supertaku.gamachan.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.plan.InstallmentWay
import com.supertaku.gamachan.plan.PayWay
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.monthName
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate
import java.time.YearMonth

/** The numbers of payments offered. Another one is typed. */
private val COUNTS = listOf(3, 6, 12)
private const val AT_ONCE = 1
private const val OTHER = 0

/**
 * How many payments something bought on a card is paid in, and with more than one what each comes to. On a
 * credit card one is picked until the owner says otherwise. On pay later nothing is.
 */
@Composable
fun PaymentsFields(draft: EntryDraft, accounts: List<AccountRow>, onChange: (EntryDraft) -> Unit) {
    PaymentCount(draft, onChange, atOnce = true, missing = draft.paymentsMissing(accounts))
    if (draft.installment) {
        MonthlyField(draft, onChange)
        FirstPayment(draft, onChange)
        PaymentSums(draft)
    }
}

/**
 * An installment by itself, new or being changed. A new one was bought now, or was already running before the
 * app was used.
 */
@Composable
internal fun InstallmentForm(
    draft: EntryDraft,
    book: Book,
    onChange: (EntryDraft) -> Unit,
    /** How a new one is paid, or null for a saved one. */
    way: PayWay?,
    /** It is paid another way. */
    onWay: (PayWay) -> Unit,
    /** Adds an account of this kind and comes back with it picked. */
    onAddAccount: (AccountKind) -> Unit,
) {
    val accounts = book.accounts
    val running = draft.type == EntryType.RUNNING
    // An account added from here may be of the other kind.
    val shown = way?.let {
        val kind = accounts.find { account -> account.id == draft.accountId }?.kind
        PayWay.entries.find { one -> one.onCredit && kind != null && one.fits(kind) } ?: it
    }
    if (shown != null) InstallmentWay(shown, onWay)
    NoteField(draft, onChange, R.string.field_what, R.string.field_what_hint)
    val cards = accounts.filter { it.kind.isCard && (!it.hidden || it.id == draft.accountId) }
        .filter { shown == null || shown.fits(it.kind) }
        .sortedBy { it.kind }
    val later = shown == PayWay.PAY_LATER
    AccountChoice(
        label = R.string.field_bought_with,
        options = cards,
        selected = draft.accountId,
        tag = "account",
        none = if (later) R.string.no_pay_later else R.string.no_cards,
        onPick = { onChange(draft.withAccount(it, accounts)) },
    )
    if (shown != null) {
        TextButton(
            { onAddAccount(if (later) AccountKind.PAY_LATER else AccountKind.CREDIT_CARD) },
            Modifier.heightIn(min = 48.dp).testTag("add_card"),
        ) {
            Text(stringResource(if (later) R.string.installment_add_pay_later else R.string.installment_add_card))
        }
    }
    if (draft.id == null) {
        SwitchRow(
            title = stringResource(R.string.before_app),
            note = stringResource(R.string.before_app_installment),
            checked = running,
            onChange = { on ->
                val type = if (on) EntryType.RUNNING else EntryType.EXPENSE
                // It is recorded on the day it is added: what was bought before is not new.
                val today = LocalDate.now().toEpochDay()
                onChange(draft.copy(type = type, date = if (on) today else draft.date, firstMonth = null, amount = ""))
            },
            modifier = Modifier.testTag("before_app"),
        )
    }
    MonthlyField(draft, onChange, required = true)
    PaymentCount(draft, onChange, atOnce = false, missing = false)
    if (running) {
        OutlinedTextField(
            value = draft.paid,
            onValueChange = { typed -> onChange(draft.copy(paid = typed.filter(Char::isDigit).take(3))) },
            label = { Text(stringResource(R.string.field_paid_already)) },
            placeholder = { Text("0") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            isError = troubled(Spot.PAID),
            modifier = Modifier.spot(Spot.PAID).fillMaxWidth().testTag("paid"),
        )
    }
    FirstPayment(draft, onChange)
    // The price itself is not kept, only what is paid, so there is none to show for a saved one.
    if (draft.id == null && !running) {
        AmountField(draft.amount, R.string.field_price_optional, "amount") { onChange(draft.copy(amount = it)) }
    }
    PaymentSums(draft)
    CategoryChoice(stringResource(R.string.field_category), draft.categoryChoices(accounts), draft.categoryId) {
        onChange(draft.withCategory(it))
    }
    if (!running) {
        DateField(LocalDate.ofEpochDay(draft.date), R.string.field_bought_on) {
            onChange(draft.copy(date = it.toEpochDay()))
        }
    }
    if (running && draft.id == null) LowerOpening(draft, book, onChange)
}

@Composable
private fun PaymentCount(draft: EntryDraft, onChange: (EntryDraft) -> Unit, atOnce: Boolean, missing: Boolean) {
    val count = draft.months.toIntOrNull()
    // Kept apart from the number, or the box would go away while "36" is being typed.
    var other by rememberSaveable { mutableStateOf(draft.installment && count != null && count !in COUNTS) }
    val more = draft.installment || draft.type == EntryType.RUNNING
    val another = stringResource(R.string.payments_other)
    Choice(
        label = stringResource(R.string.payments_label),
        options = (if (atOnce) listOf(AT_ONCE) else emptyList()) + COUNTS + OTHER,
        selected = when {
            more && other -> OTHER
            more -> count
            missing -> null
            else -> AT_ONCE
        },
        name = { if (it == OTHER) another else it.toString() },
        tag = { "payments_$it" },
        spot = Spot.PAYMENTS,
        onPick = {
            other = it == OTHER
            onChange(
                draft.copy(
                    installment = it != AT_ONCE,
                    months = if (it == OTHER) "" else it.toString(),
                    monthly = if (it == AT_ONCE) "" else draft.monthly,
                ),
            )
        },
    )
    if (more && other) {
        OutlinedTextField(
            value = draft.months,
            onValueChange = { typed -> onChange(draft.copy(months = typed.filter(Char::isDigit).take(3))) },
            label = { Text(stringResource(R.string.field_payments)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            isError = troubled(Spot.PAYMENTS),
            modifier = Modifier.spot(Spot.PAYMENTS).fillMaxWidth().testTag("months"),
        )
    }
}

@Composable
private fun MonthlyField(draft: EntryDraft, onChange: (EntryDraft) -> Unit, required: Boolean = false) {
    val label = if (required) R.string.field_monthly else R.string.field_monthly_optional
    AmountField(draft.monthly, label, "monthly", Spot.MONTHLY) { onChange(draft.copy(monthly = it)) }
}

@Composable
private fun FirstPayment(draft: EntryDraft, onChange: (EntryDraft) -> Unit) {
    val running = draft.type == EntryType.RUNNING
    // A running one may be behind, so the months just past are offered too.
    val base = YearMonth.from(LocalDate.ofEpochDay(draft.date))
    val picked = draft.firstPayment()
    val near = ((if (running) -2L else 0L)..3L).map { base.plusMonths(it) }
    Choice(
        label = stringResource(if (running) R.string.field_next_payment else R.string.field_first_payment),
        options = (near + listOfNotNull(picked)).distinct().sorted(),
        selected = picked,
        name = { monthName(it) },
        tag = { "month_$it" },
        spot = Spot.FIRST_PAYMENT,
        onPick = { onChange(draft.copy(firstMonth = it.toString())) },
    )
}

/** What a month comes to, and all of it with the fees in it. */
@Composable
private fun PaymentSums(draft: EntryDraft) {
    val shares = draft.shares() ?: return
    val total = draft.total() ?: return
    val price = parseCentavos(draft.amount)?.takeIf { it > 0 && draft.id == null }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            if (shares.each == shares.last) {
                stringResource(R.string.share_month, formatTypedPesos(shares.each))
            } else {
                stringResource(R.string.share_last, formatTypedPesos(shares.each), formatTypedPesos(shares.last))
            },
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("share"),
        )
        Text(
            when {
                draft.type == EntryType.RUNNING -> stringResource(R.string.total_left, formatTypedPesos(total))
                price == null -> stringResource(R.string.total_all, formatTypedPesos(total))
                total > price ->
                    stringResource(R.string.total_fees, formatTypedPesos(total), formatTypedPesos(total - price))
                total == price -> stringResource(R.string.total_no_fees, formatTypedPesos(total))
                else -> stringResource(R.string.total_less, formatTypedPesos(total))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("total"),
        )
    }
}

/** Marking an installment as cancelled or paid off, on a day the owner picks. */
@Composable
fun EndedFields(draft: EntryDraft, onChange: (EntryDraft) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    val ended = draft.endedOn

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (ended == null) {
            TextButton({ picking = true }, Modifier.heightIn(min = 48.dp).testTag("ended_mark")) {
                Text(stringResource(R.string.ended_mark))
            }
            Text(
                stringResource(R.string.ended_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                stringResource(R.string.ended_line, shortDay(LocalDate.ofEpochDay(ended), currentDay())),
                modifier = Modifier.testTag("ended_line"),
            )
            val clear = { onChange(draft.copy(endedOn = null)) }
            TextButton(clear, Modifier.heightIn(min = 48.dp).testTag("ended_clear")) {
                Text(stringResource(R.string.ended_clear))
            }
        }
    }

    if (picking) {
        // No day is picked to begin with: it is never guessed.
        EntryDatePicker(
            initial = null,
            first = LocalDate.ofEpochDay(draft.date),
            onPick = { onChange(draft.copy(endedOn = it.toEpochDay())) },
            onClose = { picking = false },
        )
    }
}
