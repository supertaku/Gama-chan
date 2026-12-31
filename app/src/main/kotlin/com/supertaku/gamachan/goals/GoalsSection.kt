package com.supertaku.gamachan.goals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.EmptyNote
import com.supertaku.gamachan.plan.placeOf
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.GrowBar
import com.supertaku.gamachan.ui.HeadingAdd
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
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
    val today = currentDay()
    val goals = remember(book) { book.goals() }
    val (open, finished) = goals.partition { it.open }
    val outlooks = remember(book, today) { open.associate { it.goal.id to book.outlook(it.goal, today) } }

    if (goals.isEmpty()) {
        EmptyNote(book, stringResource(R.string.goals_empty), Clip.LOOK_AROUND, "goals_empty")
    }
    if (open.isNotEmpty()) {
        FloatingCard(Modifier.rise(0)) {
            val total = stringResource(R.string.goals_set_aside, formatPesos(open.sumOf { it.saved }))
            CardHeading(stringResource(R.string.plan_goals), total, "goals_total", HeadingAdd(stringResource(R.string.goal_add), "add_goal", onAdd))
            open.forEach { goal -> GoalLine(goal, book, outlooks[goal.goal.id], today) { onOpen(goal) } }
        }
    }
    if (finished.isNotEmpty()) {
        FloatingCard(Modifier.rise(1)) {
            CardHeading(stringResource(R.string.goals_finished))
            finished.forEach { goal -> GoalLine(goal, book, null, today) { onChange(goal) } }
        }
    }
    if (open.isEmpty()) WideButton(stringResource(R.string.goal_add), onAdd, Modifier.rise(2).testTag("add_goal"))
}

@Composable
private fun GoalLine(goal: GoalState, book: Book, outlook: Outlook?, today: LocalDate, onClick: () -> Unit) {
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
    // The rest of its plan is on its own sheet. Only a goal with no account to keep it in says so here too.
    val steps = book.stepsOf(goal, outlook)?.let { stringResource(R.string.goal_steps, it.done, it.all) }
    val place = book.accounts.find { it.id == book.placeOf(goal) }
    val homeless = stringResource(R.string.no_account).takeIf { goal.open && place == null }
    ItemRow(
        name = goal.goal.name,
        note = listOfNotNull(note, steps, homeless).filter { it.isNotEmpty() }.joinToString("\n"),
        amount = formatPesos(goal.saved),
        onClick = onClick,
        modifier = Modifier.testTag("goal_${goal.goal.id}"),
        bar = goal.reached?.takeIf { goal.open }?.let { part ->
            { GrowBar(if (goal.saved > 0) maxOf(0.02f, part) else 0f, look.color) }
        },
    ) { GoalTile(goal, book) }
}

/** The mark of the bank a goal is kept in, or its own picture while it has no account. */
@Composable
internal fun GoalTile(goal: GoalState, book: Book) {
    val place = book.accounts.find { it.id == book.placeOf(goal) }
    if (place == null) CategoryTile(goalLook(goal.goal.name)) else BankTile(place)
}

/** "Kept in Maya", or that it has no account. */
@Composable
internal fun keptIn(goal: GoalState, book: Book): String =
    book.accounts.find { it.id == book.placeOf(goal) }?.let { stringResource(R.string.goal_kept_in, it.name) }
        ?: stringResource(R.string.no_account)
