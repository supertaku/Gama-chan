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
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.mascot.PaydayMascot
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.BigAmount
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.PaydayPurse
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.goalLook
import java.time.LocalDate
import kotlinx.coroutines.delay

/** The amount is let alone this long before the purse fills, so that it does not on every figure typed. */
private const val TYPED_MILLIS = 700L

/** Pay arriving: how much, into which account, and what of it goes to each goal. One Save does all of it. */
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
    val today = LocalDate.now()
    val scheduled = LocalDate.ofEpochDay(form.scheduled)
    val date = remember(book, scheduled) { book.paydays().dateOf(scheduled) }
    val shares = remember(book, today) { book.goalShares(today) }
    val pay = parseCentavos(draft.amount)?.takeIf { it > 0 }
    val aside = form.goals.values.map(::parseCentavos).let { all -> if (null in all) null else all.sumOf { it ?: 0L } }
    val over = pay != null && aside != null && aside > pay
    val after = remember(book, draft, form.goals, today) {
        if (pay == null || aside == null || over) null else book.safeAfterPay(draft, scheduled, form.goals.centavos(), today)
    }

    Sheet(
        title = stringResource(R.string.pay_arrived_title),
        tag = "screen_Sweldo",
        message = message ?: when {
            aside == null -> stringResource(R.string.goal_amounts_bad)
            over -> stringResource(R.string.goal_amounts_over, formatTypedPesos(checkNotNull(aside) - checkNotNull(pay)))
            else -> null
        },
        action = stringResource(R.string.save),
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start || form.goals != form.startGoals,
        canSave = pay != null && aside != null && !over && draft.accountId != null,
    ) {
        PaydayMascot(book)
        SheetHead(
            stringResource(R.string.pay_arrived_title),
            stringResource(R.string.pay_expected, shortDay(date, today)),
        ) { DateTile(date, today, Gold, OnGold) }
        BigAmount(draft.amount, { onChange(form.copy(draft = draft.copy(amount = it))) }, "amount", focus = true)
        WhereAndWhen(draft, book) { onChange(form.copy(draft = it)) }
        GoalAmounts(shares, form.goals) { onChange(form.copy(goals = it)) }
        SafeAfter(after)
    }
}

/** An amount for each goal, to be typed over. None, or zero, passes the goal over this one time. */
@Composable
internal fun GoalAmounts(shares: List<GoalShare>, typed: Map<Long, String>, tag: String = "", onChange: (Map<Long, String>) -> Unit) {
    if (shares.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.goal_amounts_title), style = MaterialTheme.typography.titleSmall)
        shares.forEach { share ->
            val goal = share.goal.goal
            val spoken = stringResource(R.string.goal_amount_for, goal.name)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CategoryTile(goalLook(goal.name))
                Column(Modifier.weight(1f)) {
                    Text(goal.name, fontWeight = FontWeight.SemiBold)
                    val toGo = share.goal.toGo
                    Text(
                        if (toGo == null) {
                            stringResource(R.string.goals_set_aside, formatPesos(share.goal.saved))
                        } else {
                            stringResource(R.string.amount_to_go, formatPesos(toGo))
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = softer(),
                    )
                }
                OutlinedTextField(
                    value = typed[goal.id].orEmpty(),
                    onValueChange = { onChange(typed + (goal.id to it.take(14))) },
                    prefix = { Text(stringResource(R.string.peso_prefix)) },
                    placeholder = { Text("0") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier
                        .width(136.dp)
                        .testTag("${tag}goal_share_${goal.id}")
                        .semantics { contentDescription = spoken },
                )
            }
        }
        Text(stringResource(R.string.goal_amounts_note), style = MaterialTheme.typography.bodySmall, color = softer())
    }
}

/** What is safe to spend with all of this saved: the purse fills with it once the keyboard is out of the way. */
@Composable
private fun SafeAfter(after: SafeToSpend?) {
    when (after) {
        null, SafeToSpend.NoPayday -> Unit
        is SafeToSpend.Short -> Text(
            stringResource(R.string.short_after, formatPesos(after.amount)),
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
