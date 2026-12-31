package com.supertaku.gamachan.plan

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.goals.GoalDue
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.onTile
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CardLook
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.IOweLook
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.goalLook
import com.supertaku.gamachan.ui.tile
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** What is ahead, a row each. [looks] comes from `Book.looks`. With [inDays] a row says how far off it is. */
@Composable
internal fun ComingRows(
    list: List<Coming>,
    looks: Map<Long, CategoryLook>,
    today: LocalDate,
    onDue: (Due) -> Unit,
    onGoalDue: (GoalDue) -> Unit = {},
    inDays: Boolean = false,
    /** Given to say where the money for each is, if anywhere. */
    book: Book? = null,
) {
    val money = remember(book) { book?.billMoney().orEmpty() }
    if (list.isEmpty()) Text(stringResource(R.string.nothing_due), Modifier.padding(bottom = 8.dp))
    val resources = LocalResources.current
    list.forEach { coming ->
        val days = ChronoUnit.DAYS.between(today, coming.date).toInt()
        val goal = (coming as? Coming.Save)?.goal
        val late = days < 0 && goal == null
        val notes = listOfNotNull(
            if (goal != null) resources.getString(R.string.goal_due_row) else null,
            when {
                // A share of a payday gone by is not overdue: it is only not set aside yet.
                days < 0 -> if (goal == null) resources.getString(R.string.due_overdue) else null
                days == 0 -> resources.getString(R.string.due_today)
                days == 1 -> resources.getString(R.string.due_tomorrow)
                inDays -> resources.getQuantityString(R.plurals.in_days, days, days)
                else -> null
            },
            if (coming is Coming.Pay && coming.due.item.estimated) resources.getString(R.string.bill_estimate) else null,
        )
        val kept = if (book != null && coming is Coming.Pay) {
            asideText(book, coming.due.item, money[coming.due.bill].orEmpty().aside(coming.amount))
        } else {
            null
        }
        val (look, tag) = when (coming) {
            is Coming.Save -> goalLook(coming.name) to "goal_due_${coming.goal.goal.goal.id}"
            is Coming.Pay -> {
                val item = coming.due.item
                val look = when (coming.mark) {
                    Mark.CARD -> CardLook
                    Mark.REPAYMENT -> IOweLook
                    else -> item.categoryId?.let { looks[it] } ?: CategoryLook.OTHER
                }
                look to "due_${item.id}_${coming.date.toEpochDay()}"
            }
        }
        ItemRow(
            name = coming.name,
            note = (notes + listOfNotNull(kept)).joinToString(" · "),
            // Money set aside stays where it is, so it has no minus.
            amount = formatPesos(if (goal == null) -coming.amount else coming.amount),
            onClick = { if (coming is Coming.Pay) onDue(coming.due) else if (goal != null) onGoalDue(goal) },
            modifier = Modifier.testTag(tag),
            noteColor = if (late) MaterialTheme.colorScheme.error else softer(),
        ) { DateTile(coming.date, today, look.tile(), look.onTile()) }
    }
}

@Composable
internal fun PayRow(
    payday: Payday,
    note: String,
    amount: Long?,
    today: LocalDate,
    tag: String,
    onClick: () -> Unit,
) {
    ItemRow(
        name = stringResource(R.string.sweldo),
        note = note,
        amount = amount?.let { "+" + formatPesos(it) }.orEmpty(),
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    ) { DateTile(payday.date, today, Gold, OnGold) }
}
