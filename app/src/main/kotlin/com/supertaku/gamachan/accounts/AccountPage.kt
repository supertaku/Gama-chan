package com.supertaku.gamachan.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.Snack
import com.supertaku.gamachan.SnackFor
import com.supertaku.gamachan.cards.allInstallments
import com.supertaku.gamachan.cards.cardSum
import com.supertaku.gamachan.cards.nextCardBill
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.nextDueDate
import com.supertaku.gamachan.history.EntryRow
import com.supertaku.gamachan.history.Way
import com.supertaku.gamachan.history.accountNames
import com.supertaku.gamachan.history.describe
import com.supertaku.gamachan.history.signedPesos
import com.supertaku.gamachan.loans.InstallmentRow
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.PageBar
import com.supertaku.gamachan.ui.Purse
import com.supertaku.gamachan.ui.SideAction
import com.supertaku.gamachan.ui.StartedWith
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.fullMonth
import com.supertaku.gamachan.ui.headingDay
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.purseLook
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** What can be done from the page of an account. */
class AccountActions(
    /** Moves money from or to it, or for a card, pays it. */
    val onMove: () -> Unit,
    val onFix: () -> Unit,
    val onEdit: () -> Unit,
    val onReopen: () -> Unit,
    /** Adds a fee or interest to a card. */
    val onCharge: () -> Unit,
    /** Opens the sheet of the installment recorded by this entry. */
    val onInstallment: (Long) -> Unit,
    val onOpen: (Entry) -> Unit,
    val onUndo: () -> Unit,
    val onDismiss: (Int) -> Unit,
    val onClose: () -> Unit,
)

/** One account: what is in it, what came in and went out this month, and everything recorded with it. */
@Composable
fun AccountPage(account: AccountRow, book: Book, snack: Snack?, actions: AccountActions, modifier: Modifier = Modifier) {
    val today = LocalDate.now()
    val resources = LocalResources.current
    val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
    val looks = remember(book) { book.looks() }
    val days = remember(book, account) { book.entriesOf(account).groupBy { it.transaction.date } }
    val start = remember(book, account) { book.startOf(account.id) }
    val card = account.kind.isCard
    val installments = remember(book, account, today) {
        if (card) book.allInstallments(today).filter { it.card.id == account.id } else emptyList()
    }

    BackHandler(onBack = actions.onClose)
    Box(modifier) {
        Scaffold(topBar = { PageBar(account.name, actions.onClose) }) { inner ->
            LazyColumn(
                Modifier.fillMaxSize().testTag("screen_AccountPage"),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    top = inner.calculateTopPadding() + 8.dp,
                    end = 20.dp,
                    // Room for "Saved" over the last row.
                    bottom = inner.calculateBottomPadding() + 88.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "purse") {
                    Column(Modifier.rise(0), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        AccountPurse(account, book, today)
                        if (account.hidden) {
                            WideButton(
                                stringResource(R.string.account_reopen),
                                actions.onReopen,
                                Modifier.testTag("reopen_account"),
                            )
                        } else {
                            Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) {
                                SideAction(
                                    if (card) LiveIcons.Pay else LiveIcons.Transfer,
                                    stringResource(if (card) R.string.pay else R.string.type_transfer),
                                    "account_move",
                                    actions.onMove,
                                )
                                SideAction(LiveIcons.Balance, stringResource(R.string.fix_balance), "account_fix", actions.onFix)
                                SideAction(LiveIcons.Edit, stringResource(R.string.edit), "account_edit", actions.onEdit)
                            }
                        }
                    }
                }
                item(key = "month") { MonthCard(account, book, today, Modifier.rise(1)) }
                if (card) {
                    item(key = "installments") {
                        FloatingCard(Modifier.rise(2)) {
                            CardHeading(stringResource(R.string.installments_header))
                            if (installments.isEmpty()) {
                                Text(stringResource(R.string.installments_none), color = softer())
                            }
                            installments.forEach { row ->
                                InstallmentRow(row, book, today, named = false) { actions.onInstallment(row.entry.transaction.id) }
                            }
                            if (!account.hidden) {
                                TextButton(actions.onCharge, Modifier.heightIn(min = 48.dp).testTag("add_charge")) {
                                    Text(stringResource(R.string.add_charge))
                                }
                            }
                        }
                    }
                }
                if (days.isEmpty()) {
                    item(key = "none") {
                        FloatingCard(Modifier.rise(2)) {
                            Text(
                                stringResource(R.string.account_empty),
                                Modifier.padding(bottom = 8.dp).testTag("account_empty"),
                                color = softer(),
                            )
                        }
                    }
                }
                days.entries.forEachIndexed { index, (date, entries) ->
                    item(key = "day_${date.toEpochDay()}") {
                        FloatingCard(Modifier.rise(index + 2)) {
                            CardHeading(headingDay(resources, date, today))
                            entries.forEach { entry ->
                                key(entry.transaction.id) {
                                    val words = describe(resources, entry, names, today)
                                    // Here a transfer is money that came in or went out.
                                    val change = if (card) 0L else entry.changeIn(account)
                                    val own = when {
                                        change == 0L -> words
                                        change > 0 -> words.copy(amount = signedPesos(change), way = Way.IN)
                                        else -> words.copy(amount = signedPesos(change), way = Way.OUT)
                                    }
                                    EntryRow(entry, own, looks) { actions.onOpen(entry) }
                                }
                            }
                        }
                    }
                }
                if (start != null) item(key = "start") { StartedWith(start) { actions.onOpen(start) } }
            }
        }
        if (snack != null) {
            SnackFor(
                snack,
                actions.onUndo,
                actions.onDismiss,
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun AccountPurse(account: AccountRow, book: Book, today: LocalDate) {
    val balance = book.balance(account)
    val room = Modifier.fillMaxWidth().heightIn(min = 156.dp).testTag("account_purse")
    if (!account.kind.isCard) {
        val note = when {
            account.hidden -> R.string.account_closed
            account.forSpending -> R.string.for_spending
            else -> R.string.savings
        }
        Purse(account.name, stringResource(note), formatPesos(balance), purseLook(account), onClick = null, room)
        return
    }
    val sum = remember(book, account, today) { book.cardSum(account, today) }
    val next = account.dueDay?.let { nextDueDate(it, today) }
    val later = remember(book, account, today) { if (sum.due == 0L) book.nextCardBill(account, today)?.date else null }
    Purse(
        name = account.name,
        note = when {
            account.hidden -> stringResource(R.string.account_closed)
            later != null -> stringResource(R.string.card_next_bill, shortDay(later, today))
            next != null -> stringResource(R.string.card_due, shortDay(next, today))
            else -> stringResource(KINDS.getValue(account.kind))
        },
        balance = if (balance > 0) {
            stringResource(R.string.card_paid_ahead, formatPesos(balance))
        } else {
            stringResource(R.string.sum_owed, formatPesos(sum.owed))
        },
        look = purseLook(account),
        onClick = null,
        modifier = room,
        under = if (sum.due in 1 until sum.owed) stringResource(R.string.sum_due, formatPesos(sum.due)) else null,
    )
}

@Composable
private fun MonthCard(account: AccountRow, book: Book, today: LocalDate, modifier: Modifier) {
    val month = remember(book, account, today) { book.inAndOut(account, today) }
    val card = account.kind.isCard
    FloatingCard(modifier) {
        CardHeading(fullMonth(YearMonth.from(today)))
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), Arrangement.spacedBy(16.dp)) {
            // A card holds a debt, not money, so nothing on it has a plus or a minus.
            Figure(
                stringResource(if (card) R.string.card_paid else R.string.came_in),
                if (card || month.cameIn == 0L) formatPesos(month.cameIn) else signedPesos(month.cameIn),
                "came_in",
                Modifier.weight(1f),
            )
            Figure(
                stringResource(if (card) R.string.card_added else R.string.went_out),
                if (card || month.wentOut == 0L) formatPesos(month.wentOut) else signedPesos(-month.wentOut),
                "went_out",
                Modifier.weight(1f),
            )
        }
        // Without it, the two would not explain the balance.
        if (month.corrected != 0L) {
            Figure(
                stringResource(
                    when {
                        !card -> R.string.corrected
                        month.corrected < 0 -> R.string.card_corrected_more
                        else -> R.string.card_corrected_less
                    },
                ),
                if (card) formatPesos(abs(month.corrected)) else signedPesos(month.corrected),
                "corrected",
                Modifier.fillMaxWidth().padding(bottom = 8.dp),
            )
        }
    }
}

@Composable
private fun Figure(name: String, amount: String, tag: String, modifier: Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}.testTag(tag)) {
        Text(name, style = MaterialTheme.typography.bodySmall, color = softer())
        Text(
            amount,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Start,
        )
    }
}
