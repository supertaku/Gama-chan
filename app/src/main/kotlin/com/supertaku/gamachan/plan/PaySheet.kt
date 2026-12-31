package com.supertaku.gamachan.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.savingsGoal
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.BigAmount
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.PaydayPurse
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.TapText
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.goalLook
import java.time.LocalDate
import kotlinx.coroutines.delay

/** The amount is let alone this long before the purse fills, so that it does not on every figure typed. */
private const val TYPED_MILLIS = 700L

/** Pay arriving: how much, into which account, and what of it is set aside for bills and goals. One Save does all of it. */
@Composable
fun PaySheet(
    form: Form.Sweldo,
    book: Book,
    message: String?,
    onChange: (Form.Sweldo) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    val scheduled = LocalDate.ofEpochDay(form.scheduled)
    val date = remember(book, scheduled) { book.paydays().dateOf(scheduled) }
    val shares = remember(book, today) { book.goalShares(today, scheduled) }
    val bills = remember(book, today) { book.billShares(date, today) }
    val pay = parseCentavos(draft.amount)?.takeIf { it > 0 }
    val aside = (form.goals.values + form.bills.values).map(::parseCentavos).let { all -> if (null in all) null else all.sumOf { it ?: 0L } }
    // With pay kept in an account for savings, safe to spend only grows by what is moved on.
    val saving = book.accounts.find { it.id == draft.accountId }?.takeIf { !it.forSpending }
    val spending = remember(book, draft.accountId) { book.spendingAfter(draft.accountId) }
    val moved = if (spending.isEmpty()) 0L else parseCentavos(form.move.amount)
    val gone = if (aside == null || moved == null) null else aside + moved
    val over = pay != null && gone != null && gone > pay
    val savings = remember(book) { book.savingsGoal() }
    val unused = parseCentavos(form.unused)
    val there = remember(book, today) { book.unusedBefore(scheduled, today) }
    val tooMuch = unused != null && unused > there
    val after = remember(book, draft, form.goals, form.bills, form.move, form.unused, form.notYet, today) {
        if (pay == null || gone == null || over || unused == null || tooMuch) {
            null
        } else {
            book.safeAfterPay(draft, scheduled, form.goals.centavos(), today, form.move, form.bills.centavos(), unused, form.notYet)
        }
    }

    val moves = remember(book, draft.accountId, pay, form.goals, form.bills, form.unused) {
        val into = draft.accountId
        if (into == null || pay == null || aside == null || aside > pay || unused == null || tooMuch) {
            emptyList()
        } else {
            book.payParts(into, pay, form.goals.centavos(), form.bills.centavos(), unused).filter { it.moves }
        }
    }

    Sheet(
        title = stringResource(R.string.pay_arrived_title),
        tag = "screen_Sweldo",
        message = message ?: when {
            gone == null || unused == null -> stringResource(R.string.goal_amounts_bad)
            tooMuch -> stringResource(R.string.unused_over, formatPesos(there))
            over -> stringResource(R.string.goal_amounts_over, formatTypedPesos(checkNotNull(gone) - checkNotNull(pay)))
            else -> null
        },
        action = stringResource(R.string.save),
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start || form.goals != form.startGoals || form.bills != form.startBills ||
            form.move.amount.isNotBlank() || form.unused != form.startUnused || form.notYet.isNotEmpty(),
        canSave = pay != null && gone != null && !over && unused != null && !tooMuch && draft.accountId != null,
    ) {
        SheetHead(
            stringResource(R.string.pay_arrived_title),
            stringResource(R.string.pay_expected, shortDay(date, today)),
        ) { DateTile(date, today, Gold, OnGold) }
        BigAmount(draft.amount, { onChange(form.copy(draft = draft.copy(amount = it))) }, "amount", focus = form.start.amount.isBlank())
        // Settled with the payday, so it is asked here only before that, or for pay typed with another account.
        val settled = book.payAccount()
        WhereAndWhen(draft, book, asksAccount = settled == null || form.start.accountId != settled) { onChange(form.copy(draft = it)) }
        if (settled == null) Text(stringResource(R.string.pay_account_asked), style = MaterialTheme.typography.bodySmall, color = softer())
        if (saving != null) {
            val usual = remember(book, saving) { book.usualSpending(saving.id) }
            MoveOn(saving, spending, form.move.toId ?: usual?.id, form.move) { onChange(form.copy(move = it)) }
        }
        if (savings != null && there > 0) {
            UnusedAmount(savings, form.unused, "unused") { onChange(form.copy(unused = it)) }
        }
        BillAmounts(bills, form.bills, book, draft.accountId, today) { onChange(form.copy(bills = it)) }
        KeptAmounts(remember(book, today) { book.keptShares(date, today) }, today)
        GoalAmounts(shares, form.goals, book, draft.accountId) { onChange(form.copy(goals = it)) }
        Transfers(moves, form.notYet, book) { onChange(form.copy(notYet = it)) }
        SafeAfter(after, book)
    }
}

/** Why safe to spend stays as it is with pay in [saving], and how much of the pay to move on for spending. */
@Composable
private fun MoveOn(
    saving: AccountRow,
    choices: List<AccountRow>,
    selected: Long?,
    move: SpendingMove,
    onChange: (SpendingMove) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val to = choices.find { it.id == selected }
        if (to != null) {
            Text(stringResource(R.string.pay_move_title), style = MaterialTheme.typography.titleSmall)
            AmountRow(
                tile = { BankTile(to) },
                value = move.amount,
                spoken = stringResource(R.string.pay_move_to, to.name),
                tag = "pay_move",
                onChange = { onChange(move.copy(amount = it)) },
            ) {
                if (choices.size > 1) {
                    TapText(to.name, { open = !open }, Modifier.testTag("pay_move_account"))
                } else {
                    Text(to.name, fontWeight = FontWeight.SemiBold)
                }
            }
            if (open) {
                AccountChoice(R.string.field_to, choices, selected, "pay_move_to") {
                    open = false
                    onChange(move.copy(toId = it))
                }
            }
        }
        Text(
            stringResource(if (to == null) R.string.pay_saved_only else R.string.pay_move_note, saving.name),
            Modifier.testTag("pay_move_note"),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
        )
    }
}

/** A tile, what it is, and an amount to type for it. */
@Composable
private fun AmountRow(
    tile: @Composable () -> Unit,
    value: String,
    spoken: String,
    tag: String,
    onChange: (String) -> Unit,
    name: @Composable () -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        tile()
        Column(Modifier.weight(1f)) { name() }
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.take(14)) },
            prefix = { Text(stringResource(R.string.peso_prefix)) },
            placeholder = { Text("0") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            modifier = Modifier.width(136.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.25f)).testTag(tag).semantics { contentDescription = spoken },
        )
    }
}

/** What is left of the last pay, and goes to Savings unless it is typed over. */
@Composable
internal fun UnusedAmount(savings: GoalState, typed: String, tag: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.unused_title), style = MaterialTheme.typography.titleSmall)
        val name = stringResource(R.string.unused_to, savings.goal.name)
        AmountRow(
            tile = { CategoryTile(goalLook(savings.goal.name)) },
            value = typed,
            spoken = name,
            tag = tag,
            onChange = onChange,
        ) {
            Text(name, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.unused_note), style = MaterialTheme.typography.bodySmall, color = softer())
        }
    }
}

/** An amount for each bill that has to be paid from this pay, to be typed over. They are only set aside, not paid. */
@Composable
private fun BillAmounts(
    shares: List<BillShare>,
    typed: Map<BillDue, String>,
    book: Book,
    payInto: Long?,
    today: LocalDate,
    onChange: (Map<BillDue, String>) -> Unit,
) {
    if (shares.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.bill_amounts_title), style = MaterialTheme.typography.titleSmall)
        shares.forEach { share ->
            val item = share.due.item
            AmountRow(
                tile = { CategoryTile(CategoryLook.BILLS) },
                value = typed[share.due.bill].orEmpty(),
                spoken = stringResource(R.string.goal_amount_for, item.name),
                tag = "bill_share_${item.id}_${share.due.date.toEpochDay()}",
                onChange = { onChange(typed + (share.due.bill to it)) },
            ) {
                Text(item.name, fontWeight = FontWeight.SemiBold)
                val place = payInto?.let { book.nameOf(book.placeOf(share.due.bill, it)) }
                Text(withPlace(dueWords(share.due.date, today), place), style = MaterialTheme.typography.bodySmall, color = softer())
            }
        }
        Text(stringResource(R.string.bill_amounts_note), style = MaterialTheme.typography.bodySmall, color = softer())
    }
}

/** What the cards need from this pay. There is nothing to type, as it is never safe to spend. */
@Composable
private fun KeptAmounts(dues: List<Due>, today: LocalDate) {
    if (dues.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.kept_title), style = MaterialTheme.typography.titleSmall)
        dues.forEach { due ->
            Row(
                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.testTag("kept_${due.item.id}_${due.date.toEpochDay()}"),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryTile(CategoryLook.BILLS)
                Column(Modifier.weight(1f)) {
                    Text(due.item.name, fontWeight = FontWeight.SemiBold)
                    Text(dueWords(due.date, today), style = MaterialTheme.typography.bodySmall, color = softer())
                }
                Text(formatPesos(due.item.amount), fontWeight = FontWeight.SemiBold)
            }
        }
        Text(stringResource(R.string.kept_note), style = MaterialTheme.typography.bodySmall, color = softer())
    }
}

/** An amount for each goal, to be typed over. None, or zero, passes the goal over this one time. */
@Composable
internal fun GoalAmounts(
    shares: List<GoalShare>,
    typed: Map<Long, String>,
    book: Book,
    payInto: Long?,
    tag: String = "",
    onChange: (Map<Long, String>) -> Unit,
) {
    if (shares.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.goal_amounts_title), style = MaterialTheme.typography.titleSmall)
        shares.forEach { share ->
            val goal = share.goal.goal
            val spoken = stringResource(R.string.goal_amount_for, goal.name)
            AmountRow(
                tile = { CategoryTile(goalLook(goal.name)) },
                value = typed[goal.id].orEmpty(),
                spoken = spoken,
                tag = "${tag}goal_share_${goal.id}",
                onChange = { onChange(typed + (goal.id to it)) },
            ) {
                Text(goal.name, fontWeight = FontWeight.SemiBold)
                val toGo = share.goal.toGo
                val stands = if (toGo == null) {
                    stringResource(R.string.goals_set_aside, formatPesos(share.goal.saved))
                } else {
                    stringResource(R.string.amount_to_go, formatPesos(toGo))
                }
                Text(
                    withPlace(stands, payInto?.let { book.nameOf(book.placeOf(share.goal, it)) }),
                    style = MaterialTheme.typography.bodySmall,
                    color = softer(),
                )
            }
        }
        Text(stringResource(R.string.goal_amounts_note), style = MaterialTheme.typography.bodySmall, color = softer())
    }
}

private fun Book.nameOf(accountId: Long): String? = accounts.find { it.id == accountId }?.name

/** "Due Jan 7 · GCash", or without the account while it is not known where the pay goes. */
@Composable
private fun withPlace(note: String, place: String?): String =
    if (place == null) note else stringResource(R.string.share_due, note, place)

/** What has to be moved to other accounts for all of this. The owner does that in their own apps, and says so here. */
@Composable
private fun Transfers(parts: List<PayPart>, notYet: Set<Route>, book: Book, onChange: (Set<Route>) -> Unit) {
    if (parts.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.moves_title), style = MaterialTheme.typography.titleSmall)
        parts.forEach { part ->
            val (from, to) = part.route
            SwitchRow(
                title = stringResource(R.string.moves_row, book.nameOf(from).orEmpty(), book.nameOf(to).orEmpty()),
                note = stringResource(R.string.moves_for, formatPesos(part.amount), listed(book.namesOf(part))),
                checked = part.route !in notYet,
                onChange = { made -> onChange(if (made) notYet - part.route else notYet + part.route) },
                modifier = Modifier.testTag("move_${from}_$to"),
            )
        }
        Text(stringResource(R.string.moves_note), style = MaterialTheme.typography.bodySmall, color = softer())
    }
}

/** What is safe to spend with all of this saved: the purse fills with it once the keyboard is out of the way. */
@Composable
private fun SafeAfter(after: SafeToSpend?, book: Book) {
    when (after) {
        null, SafeToSpend.NoPayday -> Unit
        is SafeToSpend.Short -> Text(
            noneAfter(book.toReady(after)),
            Modifier.fillMaxWidth().testTag("safe_after"),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.error,
        )
        is SafeToSpend.Enough -> {
            val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            var settled by rememberSaveable { mutableStateOf(false) }
            LaunchedEffect(after.amount, typing) {
                if (!typing && !settled) {
                    delay(TYPED_MILLIS)
                    settled = true
                }
            }
            if (settled) {
                PaydayPurse(after.amount, { stringResource(R.string.safe_after, formatPesos(it)) })
            } else {
                Text(
                    stringResource(R.string.safe_after, formatPesos(after.amount)),
                    Modifier.fillMaxWidth().testTag("safe_after"),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }
}
