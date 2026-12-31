package com.supertaku.gamachan.plan

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Door
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate

/**
 * How a new installment is paid. On a [credit][onCredit] card or pay later it is owed until the bill of that account.
 * With a debit card or in person each payment is made from the owner's own money, so it is kept apart as a bill is.
 */
enum class PayWay(@StringRes val label: Int, val onCredit: Boolean) {
    CREDIT_CARD(R.string.way_credit_card, onCredit = true),
    DEBIT_CARD(R.string.way_debit_card, onCredit = false),
    PAY_LATER(R.string.way_pay_later, onCredit = true),
    IN_PERSON(R.string.way_in_person, onCredit = false),
    ;

    /** Whether an installment paid this way can be on, or paid from, an account of this [kind]. No card is cash. */
    fun fits(kind: AccountKind): Boolean = when (this) {
        CREDIT_CARD -> kind == AccountKind.CREDIT_CARD
        PAY_LATER -> kind == AccountKind.PAY_LATER
        DEBIT_CARD -> kind.isMoney && kind != AccountKind.CASH
        IN_PERSON -> kind.isMoney
    }
}

/** The way a new installment starts with: what the owner has an account for, a card first. */
fun Book.usualWay(): PayWay = listOf(PayWay.CREDIT_CARD, PayWay.PAY_LATER, PayWay.DEBIT_CARD)
    .firstOrNull { way -> accounts.any { !it.hidden && way.fits(it.kind) } } ?: PayWay.IN_PERSON

/**
 * The form for a new installment paid this [way], with what was typed on the form [before] it. An account that does
 * not fit any more is let go of, and when only one does it is filled in.
 */
fun Book.installmentForm(way: PayWay, today: LocalDate, before: Form? = null): Form {
    val fitting = accounts.filter { way.fits(it.kind) && !it.hidden }.map { it.id }
    fun account(picked: Long?) = picked?.takeIf { it in fitting } ?: fitting.singleOrNull()
    if (way.onCredit) {
        val blank = Form.Entry(EntryDraft(date = today.toEpochDay(), installment = true), door = Door.INSTALLMENT, way = way)
        val draft = when (before) {
            is Form.Entry -> before.draft
            is Form.Planned -> blank.draft.like(before.draft)
            else -> blank.draft
        }
        // What was bought before the app was used was on the card or pay later of before too.
        return blank.copy(draft = draft.copy(accountId = account(draft.accountId), lowerOpening = false))
    }
    val blank = Form.Planned(newInstallment(today), way = way)
    val draft = when (before) {
        is Form.Planned -> before.draft
        is Form.Entry -> blank.draft.like(before.draft)
        else -> blank.draft
    }
    return blank.copy(draft = draft.copy(accountId = account(draft.accountId)))
}

@Composable
internal fun InstallmentWay(way: PayWay, onPick: (PayWay) -> Unit) {
    Choice(
        label = stringResource(R.string.installment_way),
        options = PayWay.entries,
        selected = way,
        name = { stringResource(it.label) },
        tag = { "way_${it.name}" },
        onPick = { if (it != way) onPick(it) },
    )
}

/** Something paid off bit by bit from the owner's own money. Each payment is then kept apart as a bill is. */
@Composable
internal fun DirectInstallmentFields(
    draft: PlannedDraft,
    book: Book,
    /** How a new one is paid, or null for a saved one, which can be paid from any account. */
    way: PayWay?,
    onChange: (PlannedDraft) -> Unit,
) {
    val accounts = book.accounts
    val today = currentDay()
    OutlinedTextField(
        value = draft.name,
        onValueChange = { onChange(draft.copy(name = it.take(60))) },
        label = { Text(stringResource(R.string.field_what)) },
        placeholder = { Text(stringResource(R.string.field_what_hint)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        isError = troubled(Spot.NAME),
        modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("planned_name"),
    )
    MoneyField(draft.amount, R.string.installment_each_payment, "planned_amount") { onChange(draft.copy(amount = it)) }
    CountField(draft.payments, R.string.installment_all_payments, "planned_payments", Spot.PAYMENTS) {
        onChange(draft.copy(payments = it))
    }
    CountField(draft.paid, R.string.field_paid_already, "planned_paid", Spot.PAID) { onChange(draft.copy(paid = it)) }
    LeftToPay(draft)
    DateButton(
        label = R.string.installment_next,
        date = LocalDate.ofEpochDay(draft.due),
        first = today.minusYears(1),
        last = today.plusYears(2),
        onPick = { onChange(draft.copy(due = it.toEpochDay())) },
    )
    Choice(
        label = stringResource(R.string.repeat_label),
        options = listOf(Repeat.MONTHLY, Repeat.PAYDAY),
        selected = draft.repeat,
        name = { stringResource(it.label) },
        tag = { "repeat_${it.name}" },
        onPick = { onChange(draft.copy(repeat = it)) },
    )
    AccountChoice(
        label = R.string.field_paid_from,
        options = draft.accountChoices(accounts).filter { way == null || way.fits(it.kind) },
        selected = draft.accountId,
        tag = "account",
        onPick = { onChange(draft.copy(accountId = it)) },
    )
    CategoryChoice(stringResource(R.string.field_category), draft.categoryChoices(accounts), draft.categoryId) {
        onChange(draft.copy(categoryId = it))
    }
}

@Composable
private fun CountField(value: String, label: Int, tag: String, spot: Spot, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { typed -> onChange(typed.filter(Char::isDigit).take(3)) },
        label = { Text(stringResource(label)) },
        placeholder = { Text("0") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        isError = troubled(spot),
        modifier = Modifier.spot(spot).fillMaxWidth().testTag(tag),
    )
}

/** What all the payments still to make come to, said as it is typed. */
@Composable
private fun LeftToPay(draft: PlannedDraft) {
    val each = parseCentavos(draft.amount)?.takeIf { it > 0 } ?: return
    val left = (draft.payments.toIntOrNull() ?: return) - (draft.paid.toIntOrNull() ?: 0)
    if (left <= 0) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            stringResource(R.string.total_left, formatTypedPesos(each * left)),
            Modifier.testTag("total"),
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            stringResource(R.string.installment_direct_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
