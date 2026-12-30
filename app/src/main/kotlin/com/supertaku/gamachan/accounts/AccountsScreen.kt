package com.supertaku.gamachan.accounts

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.CardSum
import com.supertaku.gamachan.cards.cardSum
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.CountingAmount
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.Purse
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.theme.purseColor
import java.time.LocalDate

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
fun AccountsScreen(
    book: Book,
    onOpen: (AccountRow) -> Unit,
    onAdd: () -> Unit,
    /** Left free after the last row, for the bars that float over it. */
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    val groups = GROUPS.map { (kind, title) -> title to book.accounts.filter { it.kind == kind } }
        .filter { (_, accounts) -> accounts.isNotEmpty() }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("screen_Accounts")
            .padding(start = 20.dp, top = 16.dp, end = 20.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.tab_accounts),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Column(Modifier.rise(0)) {
            FieldLabel(stringResource(R.string.net_worth))
            CountingAmount(
                book.ledger.netWorth(),
                MaterialTheme.typography.displaySmall,
                Modifier.testTag("net_worth"),
            )
            Text(
                stringResource(R.string.net_worth_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        groups.forEachIndexed { index, (title, accounts) ->
            Column(Modifier.rise(index + 1), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                // Two in a row, or one when it is alone or the letters are large.
                accounts.chunked(if (largeLetters()) 1 else 2).forEach { pair ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { account ->
                            val sum = if (account.kind == AccountKind.CREDIT_CARD) {
                                book.cardSum(account, LocalDate.now())
                            } else {
                                null
                            }
                            AccountPurse(account, book.balance(account), sum, Modifier.weight(1f).fillMaxHeight()) {
                                onOpen(account)
                            }
                        }
                    }
                }
            }
        }
        FilledTonalButton(
            onAdd,
            Modifier.rise(groups.size + 1).fillMaxWidth().heightIn(min = 54.dp).testTag("new_account"),
        ) {
            Text(stringResource(R.string.add_account_button))
        }
    }
}

@Composable
private fun AccountPurse(
    account: AccountRow,
    balance: Long,
    /** Null unless it is a card. */
    sum: CardSum?,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val note = when {
        account.kind.isMoney ->
            stringResource(if (account.forSpending) R.string.for_spending else R.string.for_spending_off)
        account.dueDay != null -> stringResource(R.string.due_day_line, account.dueDay)
        else -> null
    }
    val all = balanceText(LocalResources.current, account.kind, balance)
    // The amount due comes first. All that is owed is said too when it is more than that.
    val due = sum?.takeIf { it.owed > 0 && it.due != it.owed }?.due
    Purse(
        name = account.name,
        note = note,
        balance = due?.let { stringResource(R.string.card_due, formatPesos(it)) } ?: all,
        under = all.takeIf { due != null },
        color = purseColor(account.id),
        onClick = onClick,
        modifier = modifier.testTag("account_row_${account.id}"),
    )
}
