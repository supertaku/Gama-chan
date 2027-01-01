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
import com.supertaku.gamachan.ui.PurseLook
import com.supertaku.gamachan.ui.SideAction
import com.supertaku.gamachan.ui.StartedWith
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.WideCard
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.purseLook
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import java.time.LocalDate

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
    /** Shows everything recorded with it, in Transactions. */
    val onAll: () -> Unit,
    val onUndo: () -> Unit,
    val onDismiss: (Int) -> Unit,
    val onClose: () -> Unit,
)

/** One account: what is in it now and what was recorded with it today. The rest of its history is in Transactions. */
@Composable
fun AccountPage(account: AccountRow, book: Book, snack: Snack?, actions: AccountActions, modifier: Modifier = Modifier) {
    val today = currentDay()
    val resources = LocalResources.current
    val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
    val looks = remember(book) { book.looks() }
    val entries = remember(book, account, today) { book.entriesOf(account, today) }
    // It is in no list of Transactions, so it is here for as long as the day it was typed in.
    val start = remember(book, account, today) { book.startOf(account.id)?.takeIf { it.transaction.date == today } }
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
                item(key = "today") {
                    FloatingCard(Modifier.rise(1)) {
                        CardHeading(stringResource(R.string.today))
                        if (entries.isEmpty() && start == null) {
                            Text(stringResource(R.string.account_today_empty), Modifier.testTag("account_empty"), color = softer())
                        }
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
                        if (start != null) StartedWith(start) { actions.onOpen(start) }
                        TextButton(actions.onAll, Modifier.heightIn(min = 48.dp).testTag("account_all")) {
                            Text(stringResource(R.string.account_all))
                        }
                    }
                }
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
        Shown(account.name, stringResource(note), formatPesos(balance), purseLook(account), room)
        return
    }
    val sum = remember(book, account, today) { book.cardSum(account, today) }
    val next = account.dueDay?.let { nextDueDate(it, today) }
    val later = remember(book, account, today) { if (sum.due == 0L) book.nextCardBill(account, today)?.date else null }
    Shown(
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
        modifier = room,
        under = if (sum.due in 1 until sum.owed) stringResource(R.string.sum_due, formatPesos(sum.due)) else null,
    )
}

/** The card of its bank where there is a picture of it, and a purse where there is none. */
@Composable
private fun Shown(name: String, note: String, balance: String, look: PurseLook, modifier: Modifier, under: String? = null) {
    if (look.art != null) {
        WideCard(name, note, balance, look, modifier, under)
    } else {
        Purse(name, note, balance, look, onClick = null, modifier, under)
    }
}
