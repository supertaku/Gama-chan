package com.supertaku.gamachan.goals

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.entry.DeleteButton
import com.supertaku.gamachan.plan.DateButton
import com.supertaku.gamachan.plan.MoneyField
import com.supertaku.gamachan.ui.Choice
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate

/** A goal, new or being changed, finished or removed. */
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
    val today = LocalDate.now()
    val saved = book.goals().find { it.goal.id == draft.id }
    var finishing by rememberSaveable { mutableStateOf(false) }
    fun change(next: GoalDraft) = onChange(form.copy(draft = next))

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
            modifier = Modifier.fillMaxWidth().testTag("goal_name"),
        )
        MoneyField(draft.target, R.string.goal_target, "goal_target") { change(draft.copy(target = it)) }
        SwitchRow(
            title = stringResource(R.string.goal_plan_switch),
            note = stringResource(R.string.goal_plan_note),
            checked = draft.planned,
            onChange = { change(draft.copy(planned = it)) },
            modifier = Modifier.testTag("goal_planned"),
        )
        if (draft.planned) {
            MoneyField(draft.plannedAmount, R.string.goal_plan_amount, "goal_planned_amount") {
                change(draft.copy(plannedAmount = it))
            }
            DateButton(
                label = R.string.goal_plan_date,
                date = LocalDate.ofEpochDay(draft.plannedDate),
                first = today,
                last = today.plusYears(5),
                onPick = { change(draft.copy(plannedDate = it.toEpochDay())) },
            )
        }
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

    if (finishing) {
        AlertDialog(
            onDismissRequest = { finishing = false },
            title = { Text(stringResource(R.string.goal_finish_title)) },
            text = { Text(stringResource(R.string.goal_finish_text, formatPesos(saved?.saved ?: 0L))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        finishing = false
                        onFinish(true)
                    },
                    modifier = Modifier.testTag("confirm_finish"),
                ) { Text(stringResource(R.string.goal_finish_yes)) }
            },
            dismissButton = {
                TextButton({ finishing = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** Setting money aside for a goal, taking it back, or moving it to another account. */
@Composable
fun GoalMoneyScreen(
    form: Form.GoalMoney,
    book: Book,
    message: String?,
    onChange: (Form.GoalMoney) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val draft = form.draft
    val resources = LocalResources.current
    val goal = book.goals().find { it.goal.id == draft.goalId }
    val accounts = draft.accountChoices(book)
    val account = accounts.find { it.id == draft.accountId }
    fun change(next: GoalMoneyDraft) = onChange(form.copy(draft = next))

    FormScreen(
        title = stringResource(
            when (draft.way) {
                GoalWay.SET_ASIDE -> R.string.goal_set_aside
                GoalWay.TAKE_BACK -> R.string.goal_take_back
                GoalWay.MOVE -> R.string.goal_move
            },
        ),
        tag = "screen_GoalMoney",
        message = message,
        onClose = onClose,
        onSave = onSave,
        unsaved = draft != form.start,
    ) {
        Text(goal?.goal?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
        MoneyField(draft.amount, R.string.field_amount, "goal_amount") { change(draft.copy(amount = it)) }
        Choice(
            label = stringResource(if (draft.way == GoalWay.MOVE) R.string.field_from else R.string.goal_account),
            options = accounts,
            selected = account,
            // What is there for this goal, except when adding to it.
            name = {
                val held = goal?.held?.get(it.id)
                if (draft.way == GoalWay.SET_ASIDE || held == null) {
                    it.name
                } else {
                    resources.getString(R.string.goal_account_held, it.name, formatPesos(held))
                }
            },
            tag = { "account_${it.id}" },
            onPick = { change(draft.copy(accountId = it.id, toId = draft.toId.takeIf { to -> to != it.id })) },
        )
        if (accounts.isEmpty()) Text(stringResource(R.string.no_accounts))
        if (draft.way == GoalWay.MOVE) {
            val places = draft.toChoices(book)
            Choice(
                label = stringResource(R.string.field_to),
                options = places,
                selected = places.find { it.id == draft.toId },
                name = { it.name },
                tag = { "to_${it.id}" },
                onPick = { change(draft.copy(toId = it.id)) },
            )
            SwitchRow(
                title = stringResource(R.string.goal_record),
                note = stringResource(R.string.goal_record_note),
                checked = draft.record,
                onChange = { change(draft.copy(record = it)) },
                modifier = Modifier.testTag("goal_record"),
            )
        } else {
            val note = when {
                account != null && !account.forSpending -> R.string.goal_not_spending
                draft.way == GoalWay.SET_ASIDE -> R.string.goal_set_aside_note
                else -> R.string.goal_take_back_note
            }
            Text(
                stringResource(note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
