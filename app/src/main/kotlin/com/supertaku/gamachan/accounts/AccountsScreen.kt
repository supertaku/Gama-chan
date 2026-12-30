package com.supertaku.gamachan.accounts

import android.content.res.Resources
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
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
import com.supertaku.gamachan.ui.LocalEntrance
import com.supertaku.gamachan.ui.Purse
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.SettleEasing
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
    onCount: () -> Unit,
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
            OwnedAndOwed(book.ledger.owned(), book.ledger.owed())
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
        if (book.accounts.any { it.kind == AccountKind.CASH }) {
            OutlinedButton(
                onCount,
                Modifier.rise(groups.size + 1).fillMaxWidth().heightIn(min = 54.dp).testTag("count_cash"),
            ) {
                Text(stringResource(R.string.count_cash))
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

private val OwnedColor = Color(0xFF2F8449)
private val OwedColor = Color(0xFFC4694F)

/** The two sides of net worth as one bar, with both amounts in words under it. Nothing until there is one. */
@Composable
private fun OwnedAndOwed(owned: Long, owed: Long) {
    if (owned <= 0 && owed <= 0) return
    val entering = LocalEntrance.current && LocalMotion.current
    val grown = remember { Animatable(if (entering) 0f else 1f) }
    LaunchedEffect(grown) {
        if (grown.value < 1f) grown.animateTo(1f, tween(900, delayMillis = 160, SettleEasing))
    }
    val share = (owned.toDouble() / (owned.toDouble() + owed)).toFloat()

    Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(
            Modifier.fillMaxWidth().height(12.dp).drawBehind {
                val corner = CornerRadius(6.dp.toPx())
                val gap = if (owned > 0 && owed > 0) 4.dp.toPx() else 0f
                val room = size.width - gap
                val split = room * share
                if (owned > 0) {
                    drawRoundRect(OwnedColor, size = Size(split * grown.value, size.height), cornerRadius = corner)
                }
                if (owed > 0) {
                    // From the right, so that the two meet.
                    val width = (room - split) * grown.value
                    drawRoundRect(OwedColor, Offset(size.width - width, 0f), Size(width, size.height), corner)
                }
            },
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BarName(OwnedColor, stringResource(R.string.owned, formatPesos(owned)), "owned")
            BarName(OwedColor, stringResource(R.string.card_owed, formatPesos(owed)), "owed")
        }
    }
}

@Composable
private fun BarName(color: Color, text: String, tag: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Spacer(Modifier.size(10.dp).drawBehind { drawRoundRect(color, cornerRadius = CornerRadius(3.dp.toPx())) })
        Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag(tag))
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
