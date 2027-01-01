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
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.cardSum
import com.supertaku.gamachan.cards.nextCardBill
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.nextDueDate
import com.supertaku.gamachan.loans.loans
import com.supertaku.gamachan.settings.Preferences
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CountingAmount
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LocalEntrance
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.PersonTile
import com.supertaku.gamachan.ui.Purse
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.oneLine
import com.supertaku.gamachan.ui.purseLook
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.SettleEasing
import java.time.LocalDate

/** What is in an account. A card shows what is owed, never how much credit is left. */
fun balanceText(resources: Resources, kind: AccountKind, balance: Long): String = when {
    !kind.isCard -> formatPesos(balance)
    balance > 0 -> resources.getString(R.string.card_paid_ahead, formatPesos(balance))
    else -> resources.getString(R.string.card_owed, formatPesos(-balance))
}

/** What is owned and owed, then every account as a purse, each card with what is due, and people with loans. */
@Composable
fun AccountsScreen(
    book: Book,
    preferences: Preferences,
    onOpen: (AccountRow) -> Unit,
    onAdd: () -> Unit,
    onCount: () -> Unit,
    /** Opens the loans in Plan. */
    onPeople: () -> Unit,
    /** Left free before the first row and after the last, for the phone's bar and the tabs. */
    top: Dp,
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    val today = currentDay()
    val purses = book.accounts.filter { it.kind.isMoney && !it.hidden }.sortedBy { it.id }
    val cards = book.accounts.filter { it.kind.isCard && !it.hidden }
    val closed = book.accounts.filter { (it.kind.isMoney || it.kind.isCard) && it.hidden }
    val loans = remember(book, today) { book.loans(today) }

    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("screen_Accounts")
            .padding(start = 20.dp, top = top + 12.dp, end = 20.dp, bottom = bottom),
    ) {
        val stacked = preferences.stackedCards && purses.size > 1
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(
                stringResource(R.string.tab_accounts),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            // With one account both look the same.
            if (purses.size > 1) LayoutSwitch(stacked) { preferences.stackedCards = it }
        }
        // What others owe the owner is left out until it is asked for, and again the next time the app is opened.
        val lent = remember(book) { book.lent() }
        var withLent by rememberSaveable { mutableStateOf(false) }
        val leftOut = if (withLent) 0L else lent
        Column(Modifier.padding(top = if (lent > 0) 2.dp else 14.dp, bottom = 22.dp).rise(0)) {
            FlowRow(itemVerticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    stringResource(R.string.net_worth),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (lent > 0) Lent(withLent) { withLent = it }
            }
            CountingAmount(
                book.ledger.netWorth() - leftOut,
                MaterialTheme.typography.displaySmall,
                Modifier.oneLine(MaterialTheme.typography.displaySmall.fontSize, 1.1f).testTag("net_worth"),
            )
            OwnedAndOwed(book.ledger.owned() - leftOut, book.ledger.owed())
        }
        // Two in a row, or one when the letters are large.
        val columns = if (largeLetters()) 1 else 2
        val frontFirst = frontFirst(purses, preferences.cardOrder)
        ChangingLayout(stacked, frontFirst.map { it.id }) { asStack, moves ->
            if (asStack) {
                CardStack(
                    frontFirst,
                    book,
                    onOrder = { preferences.cardOrder = it },
                    onOpen = onOpen,
                    modifier = Modifier.rise(1),
                    moves = moves,
                )
            } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                purses.chunked(columns).forEachIndexed { line, pair ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEachIndexed { index, account ->
                            Purse(
                                name = account.name,
                                note = stringResource(if (account.forSpending) R.string.for_spending else R.string.savings),
                                balance = formatPesos(book.balance(account)),
                                look = purseLook(account),
                                onClick = { onOpen(account) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .then(moves(account.id))
                                    .rise(line * columns + index)
                                    .rubberBand()
                                    .testTag("account_row_${account.id}"),
                            )
                        }
                        repeat(columns - pair.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            }
        Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            if (cards.isNotEmpty()) {
                FloatingCard(Modifier.rise(1)) {
                    CardHeading(
                        if (cards.any { it.kind == AccountKind.PAY_LATER }) {
                            stringResource(R.string.cards_and_pay_later)
                        } else {
                            pluralStringResource(R.plurals.credit_cards, cards.size)
                        },
                    )
                    cards.forEach { card ->
                        CardLine(card, book, today) { onOpen(card) }
                    }
                }
            }
            val people = (loans.iOwe + loans.owedToMe).filter { it.left > 0 }
            if (people.isNotEmpty()) {
                FloatingCard(Modifier.rise(2)) {
                    CardHeading(stringResource(R.string.people))
                    people.forEach { row ->
                        val mine = row.person.kind == AccountKind.I_OWE
                        ItemRow(
                            name = row.person.name,
                            note = stringResource(if (mine) R.string.loans_i_owe else R.string.owes_me),
                            amount = formatPesos(row.left),
                            onClick = onPeople,
                            modifier = Modifier.testTag("person_row_${row.person.id}"),
                        ) { PersonTile(row.person) }
                    }
                }
            }
            WideButton(stringResource(R.string.add_account_button), onAdd, Modifier.rise(3).testTag("new_account"))
            if (purses.isNotEmpty() || cards.isNotEmpty()) {
                WideButton(stringResource(R.string.fix_balances), onCount, Modifier.rise(3).testTag("count_cash"))
            }
            if (closed.isNotEmpty()) {
                FloatingCard(Modifier.rise(4)) {
                    CardHeading(stringResource(R.string.closed_accounts))
                    closed.forEach { account ->
                        ItemRow(
                            name = account.name,
                            note = "",
                            amount = "",
                            onClick = { onOpen(account) },
                            modifier = Modifier.testTag("closed_${account.id}"),
                        ) { BankTile(account) }
                    }
                }
            }
            Text(
                stringResource(R.string.net_worth_note),
                Modifier.rise(4).fillMaxWidth(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** All that others owe the owner. */
internal fun Book.lent(): Long =
    accounts.filter { it.kind == AccountKind.OWES_ME }.sumOf { balance(it).coerceAtLeast(0) }

/** "+ I lent", crossed out while it is not in the total. A tap adds it, and another takes it out. */
@Composable
private fun Lent(counted: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val sounds = LocalSounds.current
    val said = stringResource(if (counted) R.string.lent_counted else R.string.lent_left_out)
    Text(
        stringResource(R.string.lent_plus),
        Modifier
            .clip(RoundedCornerShape(24.dp))
            .toggleable(counted, role = Role.Switch) {
                sounds.play(Sound.CHOOSE)
                onChange(it)
            }
            .heightIn(min = 48.dp)
            .wrapContentHeight()
            .padding(horizontal = 8.dp)
            .semantics { stateDescription = said }
            .testTag("net_worth_lent"),
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.SemiBold,
        color = if (counted) colors.primary else colors.onSurfaceVariant,
        textDecoration = if (counted) null else TextDecoration.LineThrough,
    )
}

/** A card with the day it is due and what is due then, and all that is owed when that is more. */
@Composable
private fun CardLine(card: AccountRow, book: Book, today: LocalDate, onClick: () -> Unit) {
    val sum = remember(book, card, today) { book.cardSum(card, today) }
    val balance = book.balance(card)
    val next = card.dueDay?.let { nextDueDate(it, today) }
    // With nothing to pay by then, the first bill that has something says more.
    val later = remember(book, card, today) { if (sum.due == 0L) book.nextCardBill(card, today)?.date else null }
    val amount = when {
        balance > 0 -> stringResource(R.string.card_paid_ahead, formatPesos(balance))
        sum.due > 0 -> stringResource(R.string.sum_due, formatPesos(sum.due))
        else -> stringResource(R.string.sum_owed, formatPesos(sum.owed))
    }
    val notes = listOfNotNull(
        if (later != null) {
            stringResource(R.string.card_next_bill, shortDay(later, today))
        } else {
            next?.let { stringResource(R.string.card_due, shortDay(it, today)) }
        },
        if (sum.due in 1 until sum.owed) stringResource(R.string.sum_owed, formatPesos(sum.owed)) else null,
    )
    ItemRow(
        name = card.name,
        note = notes.joinToString(", "),
        amount = amount,
        onClick = onClick,
        modifier = Modifier.testTag("account_row_${card.id}"),
        sound = Sound.ACCOUNT,
    ) { BankTile(card) }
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

    Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
            BarName(stringResource(R.string.owned, formatPesos(owned)), "owned")
            BarName(stringResource(R.string.card_owed, formatPesos(owed)), "owed")
        }
    }
}

@Composable
private fun BarName(text: String, tag: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag(tag),
    )
}
