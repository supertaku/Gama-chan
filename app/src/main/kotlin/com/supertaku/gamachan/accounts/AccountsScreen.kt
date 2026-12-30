package com.supertaku.gamachan.accounts

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.formatPesos

private val GROUPS = listOf(
    AccountKind.CASH to R.string.group_cash,
    AccountKind.BANK to R.string.group_bank,
    AccountKind.EWALLET to R.string.group_ewallet,
    AccountKind.CREDIT_CARD to R.string.group_cards,
)

/** What is in an account. A card shows what is owed, never how much credit is left. */
fun balanceText(resources: Resources, kind: AccountKind, balance: Long): String = when {
    kind != AccountKind.CREDIT_CARD -> formatPesos(balance)
    balance > 0 -> resources.getString(R.string.card_paid_ahead, formatPesos(balance))
    else -> resources.getString(R.string.card_owed, formatPesos(-balance))
}

@Composable
fun AccountsScreen(book: Book, onOpen: (AccountRow) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("screen_Accounts")
            // The extra space at the bottom keeps the last row clear of the add button.
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Heading(R.string.tab_accounts)

        Text(stringResource(R.string.net_worth), style = MaterialTheme.typography.titleSmall)
        Text(
            formatPesos(book.ledger.netWorth()),
            style = MaterialTheme.typography.displaySmall,
            modifier = Modifier.testTag("net_worth"),
        )
        Text(
            stringResource(R.string.net_worth_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        GROUPS.forEach { (kind, title) ->
            val accounts = book.accounts.filter { it.kind == kind }
            if (accounts.isNotEmpty()) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                )
                accounts.forEach { AccountCard(it, book.balance(it)) { onOpen(it) } }
            }
        }

        OutlinedButton(onAdd, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("new_account")) {
            Text(stringResource(R.string.add_account_button))
        }
    }
}

@Composable
private fun Heading(@StringRes text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun AccountCard(account: AccountRow, balance: Long, onClick: () -> Unit) {
    val line = when {
        account.kind.isMoney ->
            stringResource(if (account.forSpending) R.string.for_spending else R.string.for_spending_off)
        account.dueDay != null -> stringResource(R.string.due_day_line, account.dueDay)
        else -> null
    }

    Card(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("account_row_${account.id}")) {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(account.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Text(
                    balanceText(LocalResources.current, account.kind, balance),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.End,
                )
            }
            if (line != null) {
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
