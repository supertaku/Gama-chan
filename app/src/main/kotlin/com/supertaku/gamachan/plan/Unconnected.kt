package com.supertaku.gamachan.plan

import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.goals
import java.time.LocalDate

// Every bill, installment and goal has an account, or pay cannot get to it. This finds the ones that lost theirs, or are
// from before goals had one.

/** Something without an open account to pay it from or keep it in. */
sealed interface Unconnected {
    val name: String

    data class Payment(val item: PlannedRow) : Unconnected {
        override val name get() = item.name
    }

    data class Goal(val goal: GoalState) : Unconnected {
        override val name get() = goal.goal.name
    }
}

/** What has to be given an account: payments still to be made, then open goals. */
fun Book.unconnected(today: LocalDate): List<Unconnected> {
    val open = accounts.filter { !it.hidden && (it.kind.isMoney || it.kind.isCard) }.map { it.id }.toSet()
    val payments = plans.planned.filter { it.accountId !in open }
    val due = if (payments.isEmpty()) emptySet() else openDues(today.plusDays(FAR_DAYS)).map { it.item.id }.toSet()
    return payments.filter { it.id in due }.map { Unconnected.Payment(it) } +
        goals().filter { goal -> goal.open && placeOf(goal) == null }.map { Unconnected.Goal(it) }
}
