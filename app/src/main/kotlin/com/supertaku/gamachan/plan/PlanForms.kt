package com.supertaku.gamachan.plan

import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.material3.TextButton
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
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.DeleteButton
import com.supertaku.gamachan.entry.EntryFields
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.loans.knownPeople
import com.supertaku.gamachan.loans.left
import com.supertaku.gamachan.mascot.PaydayMascot
import com.supertaku.gamachan.ui.CategoryChoice
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.shortDay
import java.time.LocalDate

private const val DAY_MILLIS = 86_400_000L

/** Paying one date of a planned item: the entry it will make, to check before saving. */
@Composable
fun PayBillScreen(
    form: Form.Bill,
    book: Book,
    message: String?,
    onChange: (Form.Bill) -> Unit,
    onSave: () -> Unit,
    onEdit: () -> Unit,
    onSkip: () -> Unit,
    onClose: () -> Unit,
) {
    val item = book.plans.planned.find { it.id == form.plannedId }
    val name = item?.name.orEmpty()
    var skipping by rememberSaveable { mutableStateOf(false) }

    FormScreen(
        title = stringResource(R.string.bill_paid_title),
        tag = "screen_Bill",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = form.draft != form.start,
    ) {
        Text(
            stringResource(R.string.bill_due, name, shortDay(LocalDate.ofEpochDay(form.due), LocalDate.now())),
            style = MaterialTheme.typography.titleMedium,
        )
        EntryFields(form.draft, book, onChange = { onChange(form.copy(draft = it)) }, fixedType = true)
        TextButton(onEdit, Modifier.heightIn(min = 48.dp).testTag("change_bill")) {
            Text(stringResource(if (item?.lenderId != null) R.string.change_repayment else R.string.change_bill))
        }
        TextButton({ skipping = true }, Modifier.heightIn(min = 48.dp).testTag("skip_bill")) {
            Text(stringResource(R.string.skip_bill))
        }
    }

    if (skipping) {
        AlertDialog(
            onDismissRequest = { skipping = false },
            title = { Text(stringResource(R.string.skip_title)) },
            text = { Text(stringResource(R.string.skip_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        skipping = false
                        onSkip()
                    },
                    modifier = Modifier.testTag("confirm_skip"),
                ) { Text(stringResource(R.string.skip)) }
            },
            dismissButton = {
                TextButton({ skipping = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** A payday's money arriving: the income it will record. The owner types the amount. */
@Composable
fun PayArrivedScreen(
    form: Form.Sweldo,
    book: Book,
    message: String?,
    onChange: (Form.Sweldo) -> Unit,
    onSave: () -> Unit,
    onMove: (LocalDate, LocalDate) -> Unit,
    onClose: () -> Unit,
) {
    val scheduled = LocalDate.ofEpochDay(form.scheduled)
    val date = book.paydays().dateOf(scheduled)

    FormScreen(
        title = stringResource(R.string.pay_arrived_title),
        tag = "screen_Sweldo",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = form.draft != form.start,
    ) {
        Text(
            stringResource(R.string.pay_expected, shortDay(date, LocalDate.now())),
            style = MaterialTheme.typography.titleMedium,
        )
        EntryFields(form.draft, book, onChange = { onChange(form.copy(draft = it)) }, fixedType = true)
        TextButton({ onMove(scheduled, date) }, Modifier.heightIn(min = 48.dp).testTag("change_date")) {
            Text(stringResource(R.string.change_date))
        }
    }
}

/** A planned item, new or being changed. */
@Composable
fun PlannedScreen(
    form: Form.Planned,
    book: Book,
    message: String?,
    onChange: (Form.Planned) -> Unit,
    onSave: () -> Unit,
    onDelete: (Long) -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val accounts = book.accounts
    val today = LocalDate.now()
    val resources = LocalResources.current
    fun change(next: PlannedDraft) = onChange(form.copy(draft = next))

    val new = draft.id == 0L
    FormScreen(
        title = stringResource(
            when {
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
        val cards = draft.cardChoices(accounts)
        Choice(
            label = null,
            options = PlannedKind.entries.filter { it != PlannedKind.CARD || cards.isNotEmpty() || draft.card },
            selected = draft.kind,
            name = {
                resources.getString(
                    when (it) {
                        PlannedKind.BILL -> R.string.planned_bill
                        PlannedKind.CARD -> R.string.planned_card
                        PlannedKind.REPAYMENT -> R.string.planned_repayment
                    },
                )
            },
            tag = { "planned_is_${it.name.lowercase()}" },
            onPick = { change(draft.asKind(it, accounts)) },
        )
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
            modifier = Modifier.fillMaxWidth().testTag("planned_name"),
        )
        MoneyField(draft.amount, R.string.field_amount, "planned_amount") { change(draft.copy(amount = it)) }
        if (draft.repayment) {
            MoneyField(draft.interest, R.string.planned_interest, "planned_interest") {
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
            label = if (draft.id == 0L) R.string.planned_due else R.string.planned_next_due,
            date = LocalDate.ofEpochDay(draft.due),
            first = today.minusYears(1),
            last = today.plusYears(2),
            onPick = { change(draft.copy(due = it.toEpochDay())) },
        )
        Choice(
            label = stringResource(R.string.repeat_label),
            options = Repeat.entries,
            selected = draft.repeat,
            name = { resources.getString(it.label) },
            tag = { "repeat_${it.name}" },
            onPick = { change(draft.copy(repeat = it)) },
        )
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
    val today = LocalDate.now()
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
            TextButton(onRemove, Modifier.heightIn(min = 48.dp).testTag("remove_date")) {
                Text(stringResource(R.string.pay_date_remove), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Sweldo Day: what the pay is meant for. It is a note of the plan and moves no money. */
@Composable
fun SplitScreen(
    form: Form.Split,
    /** Null while the database is being read. The goals are offered once it is there. */
    book: Book?,
    message: String?,
    onChange: (Form.Split) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val left = draft.spending()
    fun change(next: SplitDraft) = onChange(form.copy(draft = next))

    FormScreen(
        title = stringResource(R.string.split_title),
        tag = "screen_Split",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
        canSave = left != null && left >= 0,
    ) {
        if (book != null) PaydayMascot(book)
        Text(
            stringResource(R.string.split_pay, formatTypedPesos(draft.pay)),
            style = MaterialTheme.typography.titleMedium,
        )
        if (draft.plannedBills > 0 || draft.plannedFamily > 0) {
            Text(
                stringResource(
                    R.string.split_planned,
                    formatPesos(draft.plannedBills),
                    formatPesos(draft.plannedFamily),
                ),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        MoneyField(draft.bills, R.string.split_bills, "split_bills") { change(draft.copy(bills = it)) }
        MoneyField(draft.family, R.string.split_family, "split_family") { change(draft.copy(family = it)) }
        MoneyField(draft.savings, R.string.split_savings, "split_savings") { change(draft.copy(savings = it)) }
        val goals = book?.goals().orEmpty().filter { it.open }
        if (goals.isNotEmpty()) {
            val none = stringResource(R.string.split_no_goal)
            Choice(
                label = stringResource(R.string.split_goal),
                options = listOf(null) + goals.map { it.goal },
                selected = goals.find { it.goal.id == draft.goalId }?.goal,
                name = { it?.name ?: none },
                tag = { "split_goal_${it?.id ?: "none"}" },
                onPick = { change(draft.copy(goalId = it?.id)) },
            )
            if (draft.goalId != null) {
                Text(
                    stringResource(R.string.split_goal_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(
            when {
                left == null -> stringResource(R.string.split_bad)
                left < 0 -> stringResource(R.string.split_over, formatTypedPesos(-left))
                else -> stringResource(R.string.split_left, formatTypedPesos(left))
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (left == null || left < 0) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            modifier = Modifier.testTag("split_left"),
        )
        Text(
            stringResource(R.string.split_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun MoneyField(value: String, @StringRes label: Int, tag: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.take(20)) },
        label = { Text(stringResource(label)) },
        prefix = { Text(stringResource(R.string.peso_prefix)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
        modifier = Modifier.fillMaxWidth().testTag(tag),
    )
}

/** Unlike an entry's date, these may be ahead of today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DateButton(
    @StringRes label: Int,
    date: LocalDate,
    first: LocalDate,
    last: LocalDate,
    onPick: (LocalDate) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(label))
        FilledTonalButton({ picking = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("date")) {
            Text(formatDay(LocalResources.current, date, LocalDate.now()))
        }
    }

    if (picking) {
        // The picker counts in UTC, so days are turned into milliseconds without any time zone.
        val from = first.toEpochDay() * DAY_MILLIS
        val to = last.toEpochDay() * DAY_MILLIS
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.toEpochDay() * DAY_MILLIS,
            // The year shown first has to be inside the range.
            yearRange = minOf(first.year, date.year)..maxOf(last.year, date.year),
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
                TextButton({ picking = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            DatePicker(state)
        }
    }
}
