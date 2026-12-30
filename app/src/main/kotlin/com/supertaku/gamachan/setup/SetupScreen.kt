package com.supertaku.gamachan.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.engine.AccountKind
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val ACCOUNT_TYPES = listOf(
    AccountKind.CASH to R.string.type_cash,
    AccountKind.BANK to R.string.type_bank,
    AccountKind.EWALLET to R.string.type_ewallet,
    AccountKind.CREDIT_CARD to R.string.type_credit_card,
)

/** First run: account balances and payday, and nothing else. */
@Composable
fun SetupScreen(draft: SetupDraft, onChange: (SetupDraft) -> Unit, onFinish: () -> Unit) {
    var triedToFinish by rememberSaveable { mutableStateOf(false) }
    val problem = if (triedToFinish) draft.problem() else null

    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                ) {
                    if (problem != null) {
                        Text(stringResource(problem), color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = {
                            triedToFinish = true
                            if (draft.problem() == null) onFinish()
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("finish"),
                    ) {
                        Text(stringResource(R.string.setup_finish))
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .testTag("screen_Setup")
                .padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Heading(R.string.setup_title)
            Text(stringResource(R.string.setup_intro))

            draft.accounts.forEach { account ->
                key(account.key) {
                    AccountFields(
                        account = account,
                        onChange = { onChange(draft.change(it)) },
                        onRemove = { onChange(draft.remove(account)) }.takeIf { draft.accounts.size > 1 },
                    )
                    HorizontalDivider()
                }
            }
            TextButton(onClick = { onChange(draft.addAccount()) }, modifier = Modifier.testTag("add_account")) {
                Text(stringResource(R.string.setup_add_account))
            }

            PayFields(draft, onChange)
        }
    }
}

@Composable
private fun Heading(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() },
    )
}

/** [onRemove] is null when this is the only account. */
@Composable
private fun AccountFields(account: AccountDraft, onChange: (AccountDraft) -> Unit, onRemove: (() -> Unit)?) {
    val isCard = account.kind == AccountKind.CREDIT_CARD

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = account.name,
            onValueChange = { onChange(account.copy(name = it.take(40))) },
            label = { Text(stringResource(R.string.account_name)) },
            placeholder = { Text(stringResource(R.string.account_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().testTag("name_${account.key}"),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ACCOUNT_TYPES.forEach { (kind, label) ->
                FilterChip(
                    selected = account.kind == kind,
                    onClick = { onChange(account.copy(kind = kind)) },
                    label = { Text(stringResource(label)) },
                    modifier = Modifier.testTag("type_${kind.name}_${account.key}"),
                )
            }
        }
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
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(
                        value = account.forSpending,
                        role = Role.Switch,
                        onValueChange = { onChange(account.copy(forSpending = it)) },
                    )
                    .testTag("spending_${account.key}"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.for_spending))
                    Text(
                        stringResource(R.string.for_spending_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = account.forSpending, onCheckedChange = null)
            }
        }
        if (onRemove != null) {
            TextButton(onClick = onRemove, modifier = Modifier.testTag("remove_${account.key}")) {
                Text(stringResource(R.string.account_remove))
            }
        }
    }
}

@Composable
private fun PayFields(draft: SetupDraft, onChange: (SetupDraft) -> Unit) {
    Heading(R.string.pay_title)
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
                        onClick = { onChange(draft.copy(pay = choice)) },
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
        PayChoice.TWICE_A_MONTH -> {}
        PayChoice.MONTHLY -> OutlinedTextField(
            value = draft.monthDay,
            onValueChange = { typed -> onChange(draft.copy(monthDay = typed.filter(Char::isDigit).take(2))) },
            label = { Text(stringResource(R.string.pay_month_day)) },
            supportingText = { Text(stringResource(R.string.pay_month_day_note)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            modifier = Modifier.fillMaxWidth().testTag("month_day"),
        )
        PayChoice.WEEKLY -> FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DayOfWeek.entries.forEach { day ->
                FilterChip(
                    selected = draft.weekday == day,
                    onClick = { onChange(draft.copy(weekday = day)) },
                    label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)) },
                    modifier = Modifier.testTag("weekday_${day.name}"),
                )
            }
        }
        PayChoice.IRREGULAR -> Text(stringResource(R.string.pay_irregular_note))
    }
}
