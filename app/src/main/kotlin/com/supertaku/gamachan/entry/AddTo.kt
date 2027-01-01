package com.supertaku.gamachan.entry

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.goals.goalsToAdd
import com.supertaku.gamachan.ui.Choice

/** What money that came in is added to. */
private sealed interface AddsTo {
    data object Account : AddsTo
    data class Goal(val row: GoalRow) : AddsTo
}

/** This money set aside for [goal], in the account the goal is kept in unless the owner chose one: [moves] is false then. */
internal fun EntryDraft.addedTo(goal: GoalRow?, moves: Boolean): EntryDraft = copy(
    goalId = goal?.id,
    accountId = goal?.accountId?.takeIf { moves || accountId == null } ?: accountId,
)

/**
 * Whether money that came in is added to a goal, or only to its account. [accountOpen] is whether the
 * account is still only a guess. With [quiet], over a locked phone, no goal is shown but the one it goes to already.
 */
@Composable
internal fun AddToChoice(
    draft: EntryDraft,
    book: Book,
    tag: String = "",
    accountOpen: Boolean = false,
    quiet: Boolean = false,
    onChange: (EntryDraft) -> Unit,
) {
    if (draft.type != EntryType.INCOME) return
    // Money of a saved entry that was set aside is changed on the page of its goal.
    if (draft.id != null && book.plans.goalMoves.any { it.transactionId == draft.id }) return
    val goals = if (draft.id != null) emptyList() else book.goalsToAdd().filter { !quiet || it.id == draft.goalId }.map { AddsTo.Goal(it) }
    if (goals.isEmpty()) return
    val only = stringResource(R.string.adds_to_account)
    Choice(
        label = stringResource(R.string.adds_to),
        options = goals + AddsTo.Account,
        selected = when {
            draft.goalId != null -> goals.find { it.row.id == draft.goalId }
            else -> AddsTo.Account
        },
        name = { to ->
            when (to) {
                AddsTo.Account -> only
                is AddsTo.Goal -> to.row.name
            }
        },
        tag = { to ->
            when (to) {
                AddsTo.Account -> "${tag}adds_account"
                is AddsTo.Goal -> "${tag}adds_goal_${to.row.id}"
            }
        },
        onPick = { to ->
            when (to) {
                AddsTo.Account -> onChange(draft.addedTo(null, moves = false))
                is AddsTo.Goal -> onChange(draft.addedTo(to.row, moves = accountOpen))
            }
        },
    )
}
