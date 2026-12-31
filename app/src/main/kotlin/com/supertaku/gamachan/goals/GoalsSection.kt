package com.supertaku.gamachan.goals

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.ui.Action
import com.supertaku.gamachan.ui.Actions
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LetterTile
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.goalLook
import java.time.LocalDate

/**
 * The Goals part of the Plan tab: what is set aside for each, and what is still to go. [onChange] opens the
 * goal's form, and [onMoney] the one for its money.
 */
@Composable
fun GoalsList(
    book: Book,
    onAdd: () -> Unit,
    onChange: (GoalState) -> Unit,
    onMoney: (GoalState, GoalWay) -> Unit,
) {
    val today = LocalDate.now()
    val goals = remember(book) { book.goals() }
    val (open, finished) = goals.partition { it.open }
    var picked by rememberSaveable { mutableStateOf<Long?>(null) }

    if (goals.isEmpty()) {
        EmptyNote(book, stringResource(R.string.goals_empty), Clip.LOOK_AROUND, "goals_empty")
    }
    if (open.isNotEmpty()) {
        FloatingCard(Modifier.rise(0)) {
            val total = stringResource(R.string.goals_set_aside, formatPesos(open.sumOf { it.saved }))
            CardHeading(stringResource(R.string.plan_goals), total, "goals_total")
            open.forEach { goal -> GoalLine(goal, today) { picked = goal.goal.id } }
        }
    }
    if (finished.isNotEmpty()) {
        FloatingCard(Modifier.rise(1)) {
            CardHeading(stringResource(R.string.goals_finished))
            finished.forEach { goal -> GoalLine(goal, today) { onChange(goal) } }
        }
    }
    WideButton(stringResource(R.string.goal_add), onAdd, Modifier.rise(2).testTag("add_goal"))

    val goal = open.find { it.goal.id == picked }
    if (goal != null) {
        fun choose(action: () -> Unit) {
            picked = null
            action()
        }
        Actions(goal.goal.name, onDismiss = { picked = null }) {
            Action(stringResource(R.string.goal_set_aside), "goal_set_aside") {
                choose { onMoney(goal, GoalWay.SET_ASIDE) }
            }
            if (goal.saved > 0) {
                Action(stringResource(R.string.goal_take_back), "goal_take_back") {
                    choose { onMoney(goal, GoalWay.TAKE_BACK) }
                }
                if (book.accounts.count { it.kind.isMoney } > 1) {
                    Action(stringResource(R.string.goal_move), "goal_move") { choose { onMoney(goal, GoalWay.MOVE) } }
                }
            }
            Action(stringResource(R.string.goal_change), "goal_change") { choose { onChange(goal) } }
        }
    }
}

@Composable
private fun GoalLine(goal: GoalState, today: LocalDate, onClick: () -> Unit) {
    val look = goalLook(goal.goal.name)
    val target = formatPesos(goal.goal.target)
    val finishedOn = goal.goal.finishedOn?.let(LocalDate::ofEpochDay)
    val plannedDate = goal.plannedDate
    val note = when {
        finishedOn != null -> stringResource(R.string.goal_finished_on, shortDay(finishedOn, today))
        goal.toGo == 0L -> stringResource(R.string.goal_reached, target)
        else -> stringResource(R.string.goal_to_go, formatPesos(goal.toGo), target)
    }
    val plan = if (goal.open && goal.stillPlanned > 0 && plannedDate != null) {
        stringResource(R.string.goal_planned_line, formatPesos(goal.stillPlanned), shortDay(plannedDate, today))
    } else {
        null
    }
    ItemRow(
        name = goal.goal.name,
        note = listOfNotNull(note, plan).joinToString("\n"),
        amount = formatPesos(goal.saved),
        onClick = onClick,
        modifier = Modifier.testTag("goal_${goal.goal.id}"),
        bar = if (goal.open) {
            { GrowBar(if (goal.saved > 0) maxOf(0.02f, goal.reached) else 0f, look.color) }
        } else {
            null
        },
    ) { CategoryTile(look) }
}
