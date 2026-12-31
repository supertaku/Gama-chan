package com.supertaku.gamachan.goals

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.plan.FAR_DAYS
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
 * The Goals part of the Plan tab: what is set aside for each, and what is still to go. [onOpen] opens the sheet
 * of a goal, and [onChange] the form of one that is finished.
 */
@Composable
fun GoalsList(
    book: Book,
    onAdd: () -> Unit,
    onOpen: (GoalState) -> Unit,
    onChange: (GoalState) -> Unit,
) {
    val today = LocalDate.now()
    val goals = remember(book) { book.goals() }
    val (open, finished) = goals.partition { it.open }
    val dues = remember(book, today) { book.goalDues(today, today.plusDays(FAR_DAYS)).groupBy { it.goal.goal.id } }

    if (goals.isEmpty()) {
        EmptyNote(book, stringResource(R.string.goals_empty), Clip.LOOK_AROUND, "goals_empty")
    }
    if (open.isNotEmpty()) {
        FloatingCard(Modifier.rise(0)) {
            val total = stringResource(R.string.goals_set_aside, formatPesos(open.sumOf { it.saved }))
            CardHeading(stringResource(R.string.plan_goals), total, "goals_total")
            open.forEach { goal -> GoalLine(goal, dues[goal.goal.id]?.first(), today) { onOpen(goal) } }
        }
    }
    if (finished.isNotEmpty()) {
        FloatingCard(Modifier.rise(1)) {
            CardHeading(stringResource(R.string.goals_finished))
            finished.forEach { goal -> GoalLine(goal, null, today) { onChange(goal) } }
        }
    }
    WideButton(stringResource(R.string.goal_add), onAdd, Modifier.rise(2).testTag("add_goal"))
}

@Composable
private fun GoalLine(goal: GoalState, due: GoalDue?, today: LocalDate, onClick: () -> Unit) {
    val look = goalLook(goal.goal.name)
    val target = formatPesos(goal.goal.target)
    val finishedOn = goal.goal.finishedOn?.let(LocalDate::ofEpochDay)
    val toGo = goal.toGo
    val note = when {
        finishedOn != null -> stringResource(R.string.goal_finished_on, shortDay(finishedOn, today))
        toGo == null -> ""
        toGo == 0L -> stringResource(R.string.goal_reached, target)
        else -> stringResource(R.string.goal_to_go, formatPesos(toGo), target)
    }
    ItemRow(
        name = goal.goal.name,
        note = listOf(note, goalPlan(goal, due, today)).filter { it.isNotEmpty() }.joinToString("\n"),
        amount = formatPesos(goal.saved),
        onClick = onClick,
        modifier = Modifier.testTag("goal_${goal.goal.id}"),
        bar = goal.reached?.takeIf { goal.open }?.let { part ->
            { GrowBar(if (goal.saved > 0) maxOf(0.02f, part) else 0f, look.color) }
        },
    ) { CategoryTile(look) }
}
