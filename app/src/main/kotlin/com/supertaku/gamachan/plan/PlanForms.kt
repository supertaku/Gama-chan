package com.supertaku.gamachan.plan

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.DeleteButton
import com.supertaku.gamachan.loans.knownPeople
import com.supertaku.gamachan.loans.left
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.FilledTonalButton
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate

private const val DAY_MILLIS = 86_400_000L

/**
 * A bill, a planned repayment or an installment without a card, new or being changed. Which of them it is was said by
 * where it was opened from, so the form does not ask.
 */
@Composable
fun PlannedScreen(
    form: Form.Planned,
    book: Book,
    message: String?,
    onChange: (Form.Planned) -> Unit,
    onSave: () -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
    /** For a new installment: it is paid another way. */
    onWay: (PayWay) -> Unit = {},
) {
    val draft = form.draft
    val accounts = book.accounts
    val today = currentDay()
    val resources = LocalResources.current
    fun change(next: PlannedDraft) = onChange(form.copy(draft = next))

    val new = draft.id == 0L
    FormScreen(
        title = stringResource(
            when {
                draft.installment -> if (new) R.string.installment_new else R.string.installment_edit
                draft.repayment && new -> R.string.planned_repayment_new
                draft.repayment -> R.string.planned_repayment_edit
                new -> R.string.planned_new
                else -> R.string.planned_edit
            },
        ),
        tag = "screen_Planned",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
    ) {
        if (draft.installment) {
            if (new && form.way != null) InstallmentWay(form.way, onWay)
            DirectInstallmentFields(draft, book, form.way.takeIf { new }, ::change)
            if (!new) DeleteButton(R.string.delete_installment_title, R.string.delete_planned_text) { onDelete(draft.id) }
            return@FormScreen
        }
        val cards = draft.cardChoices(accounts)
        if (draft.repayment) {
            // Only someone already owed: with no loan there is nothing to take off safe to spend.
            val owed = book.knownPeople().filter { it.kind == AccountKind.I_OWE && book.left(it) > 0 }
            if (owed.isEmpty()) {
                Text(stringResource(R.string.planned_no_lender), Modifier.testTag("no_lender"))
            } else {
                Choice(
                    label = stringResource(R.string.planned_lender),
                    options = owed,
                    selected = owed.find { it.id == draft.lenderId },
                    name = { it.name },
                    tag = { "lender_${it.id}" },
                    spot = Spot.PERSON,
                    onPick = { change(draft.copy(lenderId = it.id)) },
                )
            }
        }
        OutlinedTextField(
            value = draft.name,
            onValueChange = { change(draft.copy(name = it.take(60))) },
            label = {
                Text(stringResource(if (draft.repayment) R.string.planned_repayment_name else R.string.planned_name))
            },
            placeholder = if (draft.repayment) {
                null
            } else {
                { Text(stringResource(R.string.planned_name_hint)) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            isError = troubled(Spot.NAME),
            modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("planned_name"),
        )
        MoneyField(draft.amount, if (draft.estimated) R.string.amount_about else R.string.field_amount, "planned_amount") {
            change(draft.copy(amount = it))
        }
        if (draft.kind == PlannedKind.BILL) {
            SwitchRow(
                title = stringResource(R.string.bill_varies),
                note = stringResource(R.string.bill_varies_note),
                checked = draft.estimated,
                onChange = { change(draft.copy(estimated = it)) },
                modifier = Modifier.testTag("planned_estimated"),
            )
        }
        if (draft.repayment) {
            MoneyField(draft.interest, R.string.planned_interest, "planned_interest", Spot.INTEREST) {
                change(draft.copy(interest = it))
            }
        }
        if (draft.card) {
            Choice(
                label = stringResource(R.string.planned_card_field),
                options = cards,
                selected = cards.find { it.id == draft.cardId },
                name = { it.name },
                tag = { "card_${it.id}" },
                spot = Spot.CARD,
                onPick = { change(draft.copy(cardId = it.id)) },
            )
        }
        val from = draft.accountChoices(accounts)
        Choice(
            label = stringResource(if (draft.card) R.string.field_from else R.string.field_paid_from),
            options = from,
            selected = from.find { it.id == draft.accountId },
            name = { it.name },
            tag = { "account_${it.id}" },
            spot = Spot.ACCOUNT,
            onPick = { change(draft.copy(accountId = it.id)) },
        )
        if (from.isEmpty()) Text(stringResource(R.string.no_accounts))
        if (!draft.card && !draft.repayment) {
            val categories = draft.categoryChoices(accounts)
            CategoryChoice(stringResource(R.string.field_category), categories, draft.categoryId) {
                change(draft.copy(categoryId = it))
            }
        }
        DateButton(
            label = when {
                draft.repeat == Repeat.PAYDAY -> R.string.planned_from
                draft.id == 0L -> R.string.planned_due
                else -> R.string.planned_next_due
            },
            date = LocalDate.ofEpochDay(draft.due),
            first = today.minusYears(1),
            last = today.plusYears(2),
            onPick = { change(draft.copy(due = it.toEpochDay())) },
        )
        Choice(
            label = stringResource(R.string.repeat_label),
            // Every week is only there for one saved with it before.
            options = Repeat.entries.filter { it != Repeat.WEEKLY || form.start.repeat == it },
            selected = draft.repeat,
            name = { resources.getString(it.label) },
            tag = { "repeat_${it.name}" },
            onPick = { change(draft.copy(repeat = it)) },
        )
        if (draft.id == 0L && draft.kind == PlannedKind.BILL && draft.repeat != Repeat.ONCE) {
            val dates = remember(book, draft.due, draft.repeat) { book.closestDates(draft) }
            if (dates.size == 2) {
                SwitchRow(
                    title = stringResource(R.string.bill_already_for, shortDay(dates[0], today)),
                    note = stringResource(R.string.bill_already_note, shortDay(dates[1], today)),
                    checked = draft.paidAlready,
                    onChange = { change(draft.copy(paidAlready = it)) },
                    modifier = Modifier.testTag("planned_already"),
                )
            }
        }
        if (draft.repeat != Repeat.ONCE) {
            SwitchRow(
                title = stringResource(R.string.payments_limited),
                note = stringResource(R.string.payments_limited_note),
                checked = draft.limited,
                onChange = { change(draft.copy(limited = it)) },
                modifier = Modifier.testTag("planned_limited"),
            )
            if (draft.limited) {
                OutlinedTextField(
                    value = draft.payments,
                    onValueChange = { typed -> change(draft.copy(payments = typed.filter { it.isDigit() }.take(3))) },
                    label = { Text(stringResource(R.string.field_payments)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    isError = troubled(Spot.PAYMENTS),
                    modifier = Modifier.spot(Spot.PAYMENTS).fillMaxWidth().testTag("planned_payments"),
                )
            }
        }
        if (draft.id != 0L) {
            val title = if (draft.repayment) R.string.delete_repayment_title else R.string.delete_planned_title
            DeleteButton(title, R.string.delete_planned_text) { onDelete(draft.id) }
        }
    }
}

/** A date for irregular pay, or one payday moved. */
@Composable
fun PayDateScreen(
    form: Form.PayDate,
    book: Book,
    message: String?,
    onChange: (Form.PayDate) -> Unit,
    onSave: () -> Unit,
    onUsualDate: () -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    val paydays = book.paydays()
    val scheduled = draft.scheduled?.let(LocalDate::ofEpochDay)

    FormScreen(
        title = stringResource(if (scheduled == null) R.string.pay_date_new else R.string.pay_date_edit),
        tag = "screen_PayDate",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
    ) {
        if (scheduled != null) {
            val choices = paydays.between(today.minusDays(31), today.plusDays(120))
                .filter { !book.isReceived(paydays, it.scheduled, today) }
            Choice(
                label = stringResource(R.string.pay_date_which),
                options = choices,
                selected = choices.find { it.scheduled == scheduled },
                name = { shortDay(it.date, today) },
                tag = { "payday_${it.scheduled.toEpochDay()}" },
                onPick = {
                    onChange(
                        form.copy(draft = PayDateDraft(it.scheduled.toEpochDay(), it.date.toEpochDay())),
                    )
                },
            )
        }
        DateButton(
            label = if (scheduled == null) R.string.pay_date_date else R.string.pay_date_new_date,
            date = LocalDate.ofEpochDay(draft.date),
            first = today.minusDays(60),
            last = today.plusYears(1),
            onPick = { onChange(form.copy(draft = draft.copy(date = it.toEpochDay()))) },
        )
        if (scheduled != null && scheduled in paydays.edits) {
            TextButton(onUsualDate, Modifier.heightIn(min = 48.dp).testTag("usual_date")) {
                Text(stringResource(R.string.pay_date_reset))
            }
        }
        if (scheduled != null && book.settings.paySchedule is PaySchedule.Irregular) {
            TextButton(onRemove, Modifier.heightIn(min = 48.dp).testTag("remove_date"), sound = Sound.DELETE) {
                Text(stringResource(R.string.pay_date_remove), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
internal fun MoneyField(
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
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        isError = troubled(spot),
        modifier = Modifier.spot(spot).fillMaxWidth().testTag(tag),
    )
}

/** Unlike an entry's date, these may be ahead of today. With no [date], one is still to be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(
    @StringRes label: Int,
    date: LocalDate?,
    first: LocalDate,
    last: LocalDate,
    tag: String = "date",
    onPick: (LocalDate) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(label))
        FilledTonalButton({ picking = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) {
            Text(
                if (date == null) {
                    stringResource(R.string.pick_date)
                } else {
                    formatDay(LocalResources.current, date, currentDay())
                },
            )
        }
    }

    if (picking) {
        // The picker counts in UTC, so days are turned into milliseconds without any time zone.
        val from = first.toEpochDay() * DAY_MILLIS
        val to = last.toEpochDay() * DAY_MILLIS
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date?.let { it.toEpochDay() * DAY_MILLIS },
            // The year shown first has to be inside the range.
            yearRange = minOf(first.year, date?.year ?: first.year)..maxOf(last.year, date?.year ?: last.year),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in from..to
                override fun isSelectableYear(year: Int) = year in first.year..last.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { onPick(LocalDate.ofEpochDay(it / DAY_MILLIS)) }
                        picking = false
                    },
                    modifier = Modifier.testTag("date_ok"),
                ) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton({ picking = false }, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            DatePicker(state)
        }
    }
}
