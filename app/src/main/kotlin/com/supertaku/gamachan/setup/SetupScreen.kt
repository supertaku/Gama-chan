package com.supertaku.gamachan.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.plan.MoneyField
import com.supertaku.gamachan.settings.ordinal
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ForSpendingSwitch
import com.supertaku.gamachan.ui.PillChip
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.softer
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

internal val ACCOUNT_TYPES = listOf(
    AccountKind.CASH to R.string.type_cash,
    AccountKind.BANK to R.string.type_bank,
    AccountKind.EWALLET to R.string.type_ewallet,
    AccountKind.CREDIT_CARD to R.string.type_credit_card,
    AccountKind.PAY_LATER to R.string.type_pay_later,
)

/** What a salary can go into. */
private val MONEY_TYPES = ACCOUNT_TYPES.filter { (kind, _) -> kind.isMoney }

/** Payday, the account it goes into and the usual pay of the first run, typed in before anything is saved. */
@Composable
internal fun FirstPay(draft: SetupDraft, onChange: (SetupDraft) -> Unit, onNext: () -> Unit) {
    var tried by rememberSaveable { mutableStateOf(false) }
    val problem = if (tried) draft.payProblem() else null
    Column(Modifier.fillMaxSize()) {
        StepPage(Modifier.weight(1f).testTag("screen_FirstPay")) {
            PayFields(draft, onChange)
            FloatingCard(padding = PaddingValues(20.dp), spacing = 14.dp) {
                val account = draft.accounts.first()
                AccountName(account, R.string.pay_goes_into, R.string.pay_goes_into_hint, "pay_into") { onChange(draft.change(it)) }
                AccountTypes(account, MONEY_TYPES, "pay_type_") { onChange(draft.change(it)) }
                MoneyField(draft.usualPay, R.string.usual_pay, "usual_pay", Spot.USUAL_PAY) { onChange(draft.copy(usualPay = it)) }
                Text(stringResource(R.string.usual_pay_note), style = MaterialTheme.typography.bodySmall, color = softer())
            }
        }
        Foot {
            if (problem != null) Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
            Actions(
                R.string.start_next,
                "pay_next",
                {
                    tried = true
                    if (draft.payProblem() == null) onNext()
                },
            )
        }
    }
}

/** The accounts of the first run, as many as there are, typed in before anything is saved. */
@Composable
internal fun FirstAccounts(draft: SetupDraft, onChange: (SetupDraft) -> Unit, onSave: () -> Unit) {
    var tried by rememberSaveable { mutableStateOf(false) }
    val problem = if (tried) draft.problem() else null
    Column(Modifier.fillMaxSize()) {
        StepPage(Modifier.weight(1f).testTag("screen_Setup")) {
            draft.accounts.forEach { account ->
                key(account.key) {
                    AccountFields(
                        account = account,
                        forPay = account == draft.accounts.first(),
                        onChange = { onChange(draft.change(it)) },
                        onRemove = { onChange(draft.remove(account)) },
                    )
                }
            }
            WideButton(
                stringResource(R.string.setup_add_account),
                { onChange(draft.addAccount()) },
                Modifier.testTag("add_account"),
            )
        }
        Foot {
            if (problem != null) {
                Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
            }
            Actions(
                R.string.save,
                "finish",
                {
                    tried = true
                    if (draft.problem() == null) onSave()
                },
                sound = null,
            )
        }
    }
}

@Composable
private fun AccountName(
    account: AccountDraft,
    @StringRes label: Int,
    @StringRes hint: Int,
    tag: String,
    onChange: (AccountDraft) -> Unit,
) = OutlinedTextField(
    value = account.name,
    onValueChange = { onChange(account.copy(name = it.take(40))) },
    label = { Text(stringResource(label)) },
    placeholder = { Text(stringResource(hint)) },
    singleLine = true,
    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
    modifier = Modifier.fillMaxWidth().testTag(tag),
)

@Composable
private fun AccountTypes(account: AccountDraft, types: List<Pair<AccountKind, Int>>, tag: String, onChange: (AccountDraft) -> Unit) =
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        types.forEach { (kind, label) ->
            PillChip(
                stringResource(label),
                selected = account.kind == kind,
                onClick = { onChange(account.copy(kind = kind)) },
                modifier = Modifier.testTag(tag + kind.name),
            )
        }
    }

/** The one [forPay] was named with the payday. It holds money and stays, as the salary needs it. */
@Composable
private fun AccountFields(account: AccountDraft, forPay: Boolean, onChange: (AccountDraft) -> Unit, onRemove: () -> Unit) {
    val isCard = account.kind.isCard

    FloatingCard(padding = PaddingValues(20.dp), spacing = 14.dp) {
        AccountName(account, R.string.account_name, R.string.account_name_hint, "name_${account.key}", onChange)
        if (forPay) Text(stringResource(R.string.pay_goes_here), style = MaterialTheme.typography.bodySmall, color = softer())
        AccountTypes(account, if (forPay) MONEY_TYPES else ACCOUNT_TYPES, "type_${account.key}_", onChange)
        OutlinedTextField(
            value = account.balance,
            onValueChange = { onChange(account.copy(balance = it.take(20))) },
            label = { Text(stringResource(if (isCard) R.string.amount_owed else R.string.amount_balance)) },
            prefix = { Text(stringResource(R.string.peso_prefix)) },
            placeholder = { Text("0") },
            supportingText = if (isCard) {
                { Text(stringResource(R.string.card_note)) }
            } else {
                null
            },
            isError = parseCentavos(account.balance) == null,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("balance_${account.key}"),
        )
        if (!isCard) {
            ForSpendingSwitch(
                checked = account.forSpending,
                onChange = { onChange(account.copy(forSpending = it)) },
                modifier = Modifier.testTag("spending_${account.key}"),
            )
        }
        if (!forPay) {
            TextButton(onClick = onRemove, modifier = Modifier.testTag("remove_${account.key}")) {
                Text(stringResource(R.string.account_remove))
            }
        }
    }
}

/** When pay is expected. Also a setting later on. */
@Composable
internal fun PayFields(draft: SetupDraft, onChange: (SetupDraft) -> Unit) {
    FloatingCard(padding = PaddingValues(20.dp), spacing = 10.dp) {
        CardHeading(stringResource(R.string.pay_title))
        Text(stringResource(R.string.pay_weekend_note))

        Column {
            PayChoice.entries.forEach { choice ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(
                            selected = draft.pay == choice,
                            role = Role.RadioButton,
                            onClick = heard(Sound.CHOOSE) { onChange(draft.copy(pay = choice)) },
                        )
                        .testTag("pay_${choice.name}"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = draft.pay == choice, onClick = null)
                    Text(stringResource(choice.label))
                }
            }
        }

        when (draft.pay) {
            PayChoice.MONTHLY -> MonthDays(draft.monthDays) { onChange(draft.copy(monthDays = it)) }
            PayChoice.WEEKLY -> FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DayOfWeek.entries.forEach { day ->
                    PillChip(
                        day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                        selected = draft.weekday == day,
                        onClick = { onChange(draft.copy(weekday = day)) },
                        modifier = Modifier.testTag("weekday_${day.name}"),
                    )
                }
            }
            PayChoice.IRREGULAR -> Text(stringResource(R.string.pay_irregular_note))
        }
    }
}

/** The days of a month to tap, a week to a line. Its last working day has the room that is left, as 31. */
@Composable
private fun MonthDays(picked: Set<Int>, onChange: (Set<Int>) -> Unit) {
    fun tap(day: Int) = onChange(if (day in picked) picked - day else picked + day)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        (1 until LAST_DAY).chunked(DAYS_IN_LINE).forEach { line ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                line.forEach { day ->
                    DayToTap(day.toString(), ordinal(day), day in picked, { tap(day) }, Modifier.weight(1f).testTag("pay_day_$day"))
                }
                val room = DAYS_IN_LINE - line.size
                if (room > 0) {
                    val last = stringResource(R.string.pay_last_day)
                    DayToTap(
                        last,
                        last,
                        LAST_DAY in picked,
                        { tap(LAST_DAY) },
                        Modifier.weight(room.toFloat()).testTag("pay_day_$LAST_DAY"),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayToTap(text: String, spoken: String, on: Boolean, onTap: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(12.dp)
    val tap = heard(Sound.CHOOSE, onTap)
    Box(
        modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .background(if (on) colors.primaryContainer else colors.background)
            .then(if (on) Modifier.border(2.dp, colors.primary, shape) else Modifier)
            .toggleable(value = on, role = Role.Checkbox) { tap() }
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            Modifier.padding(horizontal = 4.dp).clearAndSetSemantics {},
            color = if (on) colors.onPrimaryContainer else colors.onSurface,
            style = MaterialTheme.typography.titleSmall,
            textAlign = TextAlign.Center,
        )
    }
}

/** Stands for the last day of any month. */
private const val LAST_DAY = 31
private const val DAYS_IN_LINE = 7
