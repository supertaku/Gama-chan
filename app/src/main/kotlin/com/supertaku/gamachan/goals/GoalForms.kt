package com.supertaku.gamachan.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.GoalMoveRow
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.entry.AccountChoice
import com.supertaku.gamachan.entry.DeleteButton
import com.supertaku.gamachan.plan.DateButton
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.MoneyField
import com.supertaku.gamachan.plan.dueWords
import com.supertaku.gamachan.plan.noneAfter
import com.supertaku.gamachan.plan.notFree
import com.supertaku.gamachan.plan.safeAfter
import com.supertaku.gamachan.plan.toReady
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.BigAmount
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FieldLabel
import com.supertaku.gamachan.ui.FilledTonalButton
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.Movement
import com.supertaku.gamachan.ui.Sheet
import com.supertaku.gamachan.ui.SheetAmount
import com.supertaku.gamachan.ui.SheetHead
import com.supertaku.gamachan.ui.SheetList
import com.supertaku.gamachan.ui.SideAction
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TapText
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.plainAmount
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.theme.goalLook
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate
import kotlin.math.abs

/**
 * A goal, new or being changed, finished or removed. What it is for, how much is needed, and when it is wanted. With a
 * date the app works out what each payday has to give, and with an amount for each payday, when that is enough.
 */
@Composable
fun GoalScreen(
    form: Form.Goal,
    book: Book,
    message: String?,
    onChange: (Form.Goal) -> Unit,
    onSave: () -> Unit,
    /** True to finish it, false to open it again. */
    onFinish: (Boolean) -> Unit,
    onDelete: () -> Unit,
    /** Sets when pay comes, which a goal is planned by, or with true adds a single pay date. */
    onPayday: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    val saved = book.goals().find { it.goal.id == draft.id }
    var finishing by rememberSaveable { mutableStateOf(false) }
    fun change(next: GoalDraft) = onChange(form.copy(draft = next))

    val target = parseCentavos(draft.target)?.takeIf { it > 0 }
    val wanted = draft.wantedBy?.let(LocalDate::ofEpochDay)
    val starts = remember(book, today) { book.startChoices(today) }
    // Money goes to a goal on paydays, so without one there is nothing to plan by yet.
    val plannable = starts.isNotEmpty() || form.start.wantedBy != null || form.start.perPayday.isNotBlank()

    FormScreen(
        title = stringResource(if (draft.id == 0L) R.string.goal_new else R.string.goal_edit),
        tag = "screen_Goal",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
    ) {
        OutlinedTextField(
            value = draft.name,
            onValueChange = { change(draft.copy(name = it.take(40))) },
            label = { Text(stringResource(R.string.planned_name)) },
            placeholder = { Text(stringResource(R.string.goal_name_hint)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = ImeAction.Next,
            ),
            isError = troubled(Spot.NAME),
            modifier = Modifier.spot(Spot.NAME).fillMaxWidth().testTag("goal_name"),
        )
        MoneyField(draft.target, R.string.goal_target, "goal_target", Spot.TARGET) {
            // A date means nothing without an amount to reach by then.
            val none = (parseCentavos(it) ?: 0L) == 0L
            change(draft.copy(target = it, wantedBy = draft.wantedBy.takeUnless { none }))
        }
        if (starts.isEmpty()) PaydayFirst(onPayday)
        if (target != null && plannable) {
            Column {
                DateButton(
                    label = R.string.goal_when,
                    date = wanted,
                    first = today.plusDays(1),
                    last = today.plusYears(10),
                    onPick = { change(draft.copy(wantedBy = it.toEpochDay(), perPayday = "")) },
                )
                if (wanted != null) {
                    TextButton(
                        { change(draft.copy(wantedBy = null)) },
                        Modifier.heightIn(min = 48.dp).testTag("goal_no_date"),
                    ) { Text(stringResource(R.string.goal_no_date)) }
                }
            }
        }
        // Worked out while there is a date. Typing over it lets go of the date.
        val outlook = remember(book, draft, today) { book.outlook(draft, today) }
        val each = outlook?.each?.takeIf { wanted != null }
        if (plannable) MoneyField(
            if (each == null) draft.perPayday else plainAmount(each),
            R.string.goal_each_payday,
            "goal_each",
            Spot.EACH_PAYDAY,
        ) { change(draft.copy(perPayday = it, wantedBy = null)) }
        if (plannable) Text(
            outlook?.let { outlookText(it, wanted != null, today) } ?: stringResource(R.string.goal_each_note),
            Modifier.testTag("goal_plan_note"),
            style = if (outlook == null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall,
            color = if (outlook == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (starts.isNotEmpty() && (wanted != null || (parseCentavos(draft.perPayday) ?: 0L) > 0)) {
            StartField(draft, book, starts, today, ::change)
        }
        val takesUnused = remember(book, draft.id) { draft.id != 0L && book.savingsGoal()?.goal?.id == draft.id }
        AccountChoice(R.string.goal_keep_in, book.keptChoices(), draft.accountId, "goal_account") {
            change(draft.copy(accountId = it))
        }
        Text(
            stringResource(if (takesUnused) R.string.goal_keep_note_unused else R.string.goal_keep_note),
            Modifier.testTag("goal_keep_note"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (saved != null) {
            TextButton(
                { if (saved.open) finishing = true else onFinish(false) },
                Modifier.heightIn(min = 48.dp).testTag("finish_goal"),
            ) {
                Text(stringResource(if (saved.open) R.string.goal_finish else R.string.goal_reopen))
            }
            DeleteButton(R.string.goal_delete_title, R.string.goal_delete_text, onDelete)
        }
    }

    if (finishing) FinishDialog(saved?.saved ?: 0L, { finishing = false }) { onFinish(true) }
}

/** Said in place of a plan while no payday is known, with the two ways to set one. */
@Composable
private fun PaydayFirst(onPayday: (Boolean) -> Unit) {
    Column(Modifier.testTag("goal_needs_payday")) {
        Text(stringResource(R.string.goal_needs_payday), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton({ onPayday(false) }, Modifier.heightIn(min = 48.dp).testTag("goal_set_payday")) {
                Text(stringResource(R.string.goal_set_payday))
            }
            TextButton({ onPayday(true) }, Modifier.heightIn(min = 48.dp).testTag("goal_add_pay_date")) {
                Text(stringResource(R.string.add_pay_date))
            }
        }
    }
}

/** The first payday it is asked for on, out of the paydays to come. */
@Composable
private fun StartField(draft: GoalDraft, book: Book, choices: List<Payday>, today: LocalDate, onChange: (GoalDraft) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    // Of a goal that has begun, only the paydays still to come can be put off.
    val since = LocalDate.ofEpochDay(maxOf(draft.starts ?: 0L, book.planStart(today)))
    val picked = choices.find { it.scheduled >= since }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(stringResource(R.string.goal_starts))
        FilledTonalButton({ picking = true }, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("goal_starts")) {
            // One further ahead than the choices go was picked before, from a calendar.
            Text(formatDay(LocalResources.current, picked?.date ?: since, today))
        }
        Text(
            stringResource(R.string.goal_starts_note),
            Modifier.spot(Spot.STARTS),
            style = MaterialTheme.typography.bodySmall,
            color = if (troubled(Spot.STARTS)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (picking) {
        PaydayDialog(choices, picked, today, { picking = false }) {
            picking = false
            onChange(draft.copy(starts = it.scheduled.toEpochDay()))
        }
    }
}

/** The paydays to come, to pick one from. */
@Composable
private fun PaydayDialog(
    choices: List<Payday>,
    picked: Payday?,
    today: LocalDate,
    onDismiss: () -> Unit,
    onPick: (Payday) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goal_starts)) },
        text = {
            LazyColumn(Modifier.selectableGroup(), rememberLazyListState(maxOf(0, choices.indexOf(picked) - 1))) {
                items(choices, { it.scheduled.toEpochDay() }) { payday ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .selectable(payday == picked, role = Role.RadioButton, onClick = heard(Sound.CHOOSE) { onPick(payday) })
                            .heightIn(min = 48.dp)
                            .testTag("starts_${payday.scheduled.toEpochDay()}"),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(payday == picked, onClick = null)
                        Text(formatDay(LocalResources.current, payday.date, today), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onDismiss, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** "19 paydays left, until about Aug 15, 2027". */
@Composable
internal fun outlookText(outlook: Outlook, dated: Boolean, today: LocalDate): String {
    val left = pluralStringResource(R.plurals.paydays_left, outlook.paydays.toInt(), outlook.paydays.toInt())
    val on = outlook.reachedOn?.let { shortDay(it, today) } ?: return left
    return stringResource(if (dated) R.string.goal_outlook_by else R.string.goal_outlook_about, left, on)
}

@Composable
private fun FinishDialog(saved: Long, onDismiss: () -> Unit, onFinish: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goal_finish_title)) },
        text = { Text(stringResource(R.string.goal_finish_text, formatPesos(saved))) },
        confirmButton = {
            TextButton(
                onClick = {
                    onDismiss()
                    onFinish()
                },
                modifier = Modifier.testTag("confirm_finish"),
            ) { Text(stringResource(R.string.goal_finish_yes)) }
        },
        dismissButton = {
            TextButton(onDismiss, sound = Sound.CLOSE) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** A goal at a glance: what is there, what is still needed, and what was set aside last. */
@Composable
fun GoalSheet(
    goal: GoalState,
    book: Book,
    message: String?,
    onMoney: (GoalWay) -> Unit,
    onFinish: () -> Unit,
    onEdit: () -> Unit,
    onClose: () -> Unit,
) {
    val today = currentDay()
    val look = goalLook(goal.goal.name)
    val full = goal.toGo == 0L
    var finishing by rememberSaveable { mutableStateOf(false) }
    val due = remember(book, today, goal) {
        book.goalDues(today, today.plusDays(FAR_DAYS)).find { it.goal.goal.id == goal.goal.id }
    }
    val moves = remember(book, goal) {
        book.plans.goalMoves.filter { it.goalId == goal.goal.id }.sortedWith(compareBy({ it.date }, { it.id }))
            .takeLast(3).asReversed()
    }
    Sheet(
        title = goal.goal.name,
        tag = "screen_GoalSheet",
        message = message,
        action = stringResource(if (full) R.string.goal_finish else R.string.goal_set_aside),
        onClose = onClose,
        onSave = { if (full) finishing = true else onMoney(GoalWay.SET_ASIDE) },
        unsaved = false,
        canSave = true,
        foot = {
            if (goal.saved > 0) {
                SideAction(LiveIcons.Transfer, stringResource(R.string.goal_transfer), "goal_transfer") {
                    onMoney(GoalWay.TRANSFER)
                }
            }
            SideAction(LiveIcons.Edit, stringResource(R.string.edit), "sheet_edit", onEdit)
        },
    ) {
        val outlook = remember(book, goal, today) { book.outlook(goal.goal, today) }
        SheetHead(
            goal.goal.name,
            listOf(goalPlan(goal, due, outlook, today), keptIn(goal, book)).filter { it.isNotEmpty() }.joinToString("\n"),
        ) { GoalTile(goal, book) }
        val target = formatPesos(goal.goal.target)
        val toGo = goal.toGo
        goal.reached?.let { SavingsJar(if (goal.saved > 0) it else 0f, Modifier.align(Alignment.CenterHorizontally)) }
        SheetAmount(
            formatPesos(goal.saved),
            when {
                toGo == null -> stringResource(R.string.goal_set_aside_so_far)
                full -> stringResource(R.string.goal_reached, target)
                else -> stringResource(R.string.goal_to_go, formatPesos(toGo), target)
            },
            "goal_saved",
        )
        goal.reached?.let { GrowBar(if (goal.saved > 0) maxOf(0.02f, it) else 0f, look.color) }
        SheetList(stringResource(R.string.last_movements), moves.isNotEmpty(), "goal_moves") {
            moves.forEach { move ->
                // It never left the owner's accounts, so there is no plus or minus: the words say which way.
                val to = move.toId?.let { id -> book.accounts.find { it.id == id }?.name }
                val from = move.fromId?.let { id -> book.accounts.find { it.id == id }?.name }
                val day = shortDay(LocalDate.ofEpochDay(move.date), today)
                val other = remember(book, move) { book.otherSide(move) }
                val what = when {
                    other != null && from == null -> stringResource(R.string.goal_moved_from, other, day)
                    other != null -> stringResource(R.string.goal_moved_to, other, day)
                    from == null -> stringResource(R.string.goal_moved_in, to.orEmpty(), day)
                    to == null -> stringResource(R.string.goal_moved_out, from, day)
                    else -> stringResource(R.string.goal_moved_over, from, to, day)
                }
                Movement(what, formatPesos(move.amount))
            }
        }
    }
    if (finishing) FinishDialog(goal.saved, { finishing = false }, onFinish)
}

/** What was planned for a goal, from when and until when, in a few words. Empty without a plan. */
@Composable
internal fun goalPlan(goal: GoalState, due: GoalDue?, outlook: Outlook?, today: LocalDate): String {
    if (due == null) return ""
    val amount = formatPesos(due.amount)
    if (due.ready || due.date <= today) return stringResource(R.string.goal_plan_now, amount)
    // One that waits for a later payday says so, as nothing is asked for until then.
    val each = if (goal.goal.since > today.toEpochDay() && goal.saved == 0L) {
        stringResource(R.string.goal_plan_from, amount, shortDay(due.date, today))
    } else {
        stringResource(R.string.goal_plan_each, amount)
    }
    return if (outlook == null) each else each + "\n" + outlookText(outlook, goal.wantedBy != null, today)
}

/** What is on the other side of a transfer from a goal: the other goal, or the account it went to. */
private fun Book.otherSide(move: GoalMoveRow): String? {
    val other = plans.goalMoves.find {
        it.goalId != move.goalId && it.amount == move.amount && (it.fromId == null) != (move.fromId == null) &&
            (it.toId == null) != (move.toId == null) &&
            if (move.transactionId != null) it.transactionId == move.transactionId
            else it.transactionId == null && it.date == move.date && abs(it.id - move.id) == 1L && (it.toId ?: it.fromId) == (move.toId ?: move.fromId)
    }
    if (other != null) return plans.goals.find { it.id == other.goalId }?.name
    if (move.toId != null) return null
    val transfer = entries.find { it.transaction.id == move.transactionId }?.transaction?.event as? Event.Transfer
    return transfer?.let { to -> accounts.find { it.id == to.to.id }?.name }
}

/** Setting money aside for a goal, or transferring it from there: the amount, which account it is in, and where it goes. */
@Composable
fun GoalMoneySheet(
    form: Form.GoalMoney,
    book: Book,
    message: String?,
    onChange: (Form.GoalMoney) -> Unit,
    onSave: () -> Unit,
    onSkip: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    val goal = book.goals().find { it.goal.id == draft.goalId } ?: return
    val accounts = draft.accountChoices(book)
    val account = accounts.find { it.id == draft.accountId }
    val aside = draft.way == GoalWay.SET_ASIDE
    // Kept in more than one place, each is there to pick with its part.
    val parts = !aside && accounts.size > 1
    var open by rememberSaveable { mutableStateOf(account == null) }
    fun change(next: GoalMoneyDraft) = onChange(form.copy(draft = next))
    // The share of a payday that has come can be passed over.
    val due = remember(book, today, draft.goalId) {
        book.goalDues(today, today.plusDays(FAR_DAYS))
            .find { it.goal.goal.id == draft.goalId && (it.ready || it.date <= today) }
    }

    val cents = parseCentavos(draft.amount)
    val problem = remember(book, draft) { account?.takeIf { aside }?.let { book.notFree(it.id, cents ?: 0L) } }
    val title = stringResource(if (aside) R.string.goal_set_aside_for else R.string.goal_transfer_from, goal.goal.name)
    Sheet(
        title = title,
        tag = "screen_GoalMoney",
        message = message,
        action = stringResource(R.string.save),
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
        canSave = cents != null && cents > 0 && account != null && problem == null && (aside || draft.goesTo(book) != null),
        foot = if (aside && due != null) {
            { SideAction(LiveIcons.Skip, stringResource(R.string.skip), "sheet_skip", onSkip) }
        } else {
            null
        },
    ) {
        SheetHead(
            title,
            when {
                !aside -> stringResource(R.string.goals_set_aside, formatPesos(goal.saved))
                due != null -> dueWords(due.date, today)
                else -> goal.toGo?.let { stringResource(R.string.amount_to_go, formatPesos(it)) }.orEmpty()
            },
        ) { CategoryTile(goalLook(goal.goal.name)) }
        BigAmount(draft.amount, { change(draft.copy(amount = it)) }, "goal_amount", focus = form.start.amount.isBlank())
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!parts) TapText(
                if (account == null) {
                    stringResource(R.string.where_none)
                } else {
                    stringResource(if (aside) R.string.goal_kept_in else R.string.goal_from, account.name)
                },
                { open = !open },
                Modifier.testTag("where"),
                color = if (account == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            if (open || parts) {
                AccountChoice(
                    label = if (aside) R.string.goal_account else R.string.goal_take_from,
                    options = accounts,
                    selected = draft.accountId,
                    tag = "account",
                    name = { if (parts) stringResource(R.string.goal_part, it.name, formatPesos(goal.held[it.id] ?: 0L)) else it.name },
                ) { change(draft.copy(accountId = it)) }
            }
            if (aside) {
                Text(
                    stringResource(if (account?.forSpending == false) R.string.goal_not_spending else R.string.goal_set_aside_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = softer(),
                )
            } else {
                GoesTo(draft, goal, book, ::change)
            }
            if (problem != null) {
                Text(
                    problem,
                    Modifier.testTag("goal_not_free"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            when (val after = remember(book, draft, today) { book.safeAfter(draft, today).takeIf { problem == null } }) {
                is SafeToSpend.Enough -> Text(
                    stringResource(R.string.safe_after, formatPesos(after.amount)),
                    Modifier.testTag("goal_safe_after"),
                    style = MaterialTheme.typography.titleSmall,
                )
                is SafeToSpend.Short -> Text(
                    noneAfter(book.toReady(after)),
                    Modifier.testTag("goal_safe_after"),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error,
                )
                null, SafeToSpend.NoPayday -> Unit
            }
        }
    }
}

/** Where money of a goal is transferred: any account, or another goal, with what that means under it. */
@Composable
private fun GoesTo(draft: GoalMoneyDraft, goal: GoalState, book: Book, onChange: (GoalMoneyDraft) -> Unit) {
    val accounts = book.accounts.filter { it.kind.isMoney && (!it.hidden || it.id == draft.accountId) }
    AccountChoice(
        label = R.string.goal_transfer_to,
        options = accounts,
        selected = draft.toId,
        tag = "to",
        name = { if (it.id == draft.accountId) stringResource(R.string.goal_transfer_stay, it.name) else it.name },
        spot = Spot.TO,
    ) { onChange(draft.copy(toId = it, toGoalId = null)) }
    val goals = book.goalsToAdd().filter { it.id != goal.goal.id }
    if (goals.isNotEmpty()) {
        Choice(
            label = stringResource(R.string.goal_transfer_goal),
            options = goals,
            selected = goals.find { it.id == draft.toGoalId },
            name = { it.name },
            tag = { "to_goal_${it.id}" },
            onPick = { onChange(draft.copy(toId = null, toGoalId = it.id)) },
        )
    }
    val from = book.accounts.find { it.id == draft.accountId } ?: return
    val to = book.accounts.find { it.id == draft.goesTo(book) } ?: return
    val other = goals.find { it.id == draft.toGoalId }?.name
    val moved = if (from.id == to.id) null else stringResource(R.string.goal_transfer_move, from.name, to.name)
    val then = when {
        other != null && moved == null -> stringResource(R.string.goal_transfer_same, from.name, other)
        other != null -> stringResource(R.string.goal_transfer_saved, other)
        to.forSpending -> stringResource(R.string.goal_transfer_spend, goal.goal.name)
        else -> stringResource(R.string.goal_transfer_kept, goal.goal.name, to.name)
    }
    Text(
        listOfNotNull(then, moved).joinToString(" "),
        Modifier.testTag("goal_transfer_note"),
        style = MaterialTheme.typography.bodySmall,
        color = softer(),
    )
}
