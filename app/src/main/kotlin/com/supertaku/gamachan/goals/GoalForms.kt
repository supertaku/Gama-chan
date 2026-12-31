package com.supertaku.gamachan.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Spot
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
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.plainAmount
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.spot
import com.supertaku.gamachan.ui.theme.goalLook
import com.supertaku.gamachan.ui.troubled
import java.time.LocalDate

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
    onClose: () -> Unit,
) {
    val draft = form.draft
    val today = currentDay()
    val saved = book.goals().find { it.goal.id == draft.id }
    var finishing by rememberSaveable { mutableStateOf(false) }
    fun change(next: GoalDraft) = onChange(form.copy(draft = next))

    val target = parseCentavos(draft.target)?.takeIf { it > 0 }
    val wanted = draft.wantedBy?.let(LocalDate::ofEpochDay)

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
        if (target != null) {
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
        MoneyField(
            if (each == null) draft.perPayday else plainAmount(each),
            R.string.goal_each_payday,
            "goal_each",
            Spot.EACH_PAYDAY,
        ) { change(draft.copy(perPayday = it, wantedBy = null)) }
        Text(
            outlook?.let { outlookText(it, wanted != null, today) } ?: stringResource(R.string.goal_each_note),
            Modifier.testTag("goal_plan_note"),
            style = if (outlook == null) MaterialTheme.typography.bodySmall else MaterialTheme.typography.titleSmall,
            color = if (outlook == null) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        )
        if (wanted != null || (parseCentavos(draft.perPayday) ?: 0L) > 0) StartField(draft, book, today, ::change)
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

/** The first payday it is asked for on. Any day picked stands for the payday on it or after it. */
@Composable
private fun StartField(draft: GoalDraft, book: Book, today: LocalDate, onChange: (GoalDraft) -> Unit) {
    // Of a goal that has begun, only the paydays still to come can be put off.
    val since = maxOf(draft.starts ?: 0L, book.planStart(today))
    val first = remember(book, since) { book.firstPayday(since) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        DateButton(
            label = R.string.goal_starts,
            date = first ?: LocalDate.ofEpochDay(since),
            first = today,
            last = today.plusYears(2),
            tag = "goal_starts",
            onPick = { onChange(draft.copy(starts = it.toEpochDay())) },
        )
        Text(
            stringResource(R.string.goal_starts_note),
            Modifier.spot(Spot.STARTS),
            style = MaterialTheme.typography.bodySmall,
            color = if (troubled(Spot.STARTS)) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
                SideAction(LiveIcons.TakeBack, stringResource(R.string.goal_take_back), "goal_take_back") {
                    onMoney(GoalWay.TAKE_BACK)
                }
            }
            SideAction(LiveIcons.Edit, stringResource(R.string.edit), "sheet_edit", onEdit)
        },
    ) {
        val outlook = remember(book, goal, today) { book.outlook(goal.goal, today) }
        SheetHead(
            goal.goal.name,
            listOf(goalPlan(goal, due, outlook, today), keptIn(goal, book)).filter { it.isNotEmpty() }.joinToString("\n"),
        ) { CategoryTile(look) }
        val target = formatPesos(goal.goal.target)
        val toGo = goal.toGo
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
                val what = when {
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

/** Setting money aside for a goal, or taking it back: the amount, and which account it is in. */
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
    val title = stringResource(if (aside) R.string.goal_set_aside_for else R.string.goal_take_back_from, goal.goal.name)
    Sheet(
        title = title,
        tag = "screen_GoalMoney",
        message = message,
        action = stringResource(R.string.save),
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
        canSave = cents != null && cents > 0 && account != null && problem == null,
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
                ) { id ->
                    // Taking back starts from all there is in the account picked.
                    val all = goal.held[id]?.takeIf { !aside }?.let(::plainAmount)
                    change(draft.copy(accountId = id, amount = all ?: draft.amount))
                }
            }
            Text(
                stringResource(
                    when {
                        account != null && !account.forSpending -> R.string.goal_not_spending
                        aside -> R.string.goal_set_aside_note
                        else -> R.string.goal_take_back_note
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = softer(),
            )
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
