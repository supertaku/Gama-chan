package com.supertaku.gamachan.data

import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.goals.lowestHeld
import com.supertaku.gamachan.goals.planStart
import com.supertaku.gamachan.goals.planned
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.freeIn
import com.supertaku.gamachan.ui.formatPesos
import java.time.LocalDate

// What the store saves: goals and the money set aside for them.

/**
 * Adds a goal, or changes the one with the same id. It starts on the day in [GoalRow.since], or with zero there from
 * the next payday whose pay is not in yet. Returns the goal's id.
 */
fun Store.saveGoal(goal: GoalRow, today: LocalDate = LocalDate.now()): Long = database.runInTransaction<Long> {
    val row = goal.copy(name = goal.name.trim())
    demand(row.name.isNotEmpty(), Spot.NAME) { "Give it a name." }
    require(row.target >= 0) { "The amount cannot be below zero." }
    require(row.perPayday == null || row.wantedBy == null) { "Plan an amount or a date, not both." }
    demand(row.perPayday == null || row.perPayday > 0, Spot.EACH_PAYDAY) { "Plan an amount more than zero." }
    demand(row.wantedBy == null || row.target > 0, Spot.TARGET) { "Type how much you need, or leave the date out." }
    val saved = if (row.id == 0L) null else savedGoal(row.id)
    require(row.wantedBy == null || row.wantedBy == saved?.wantedBy || row.wantedBy > today.toEpochDay()) {
        "Pick a date that is still to come."
    }
    row.accountId?.let { moneyAccount(it) }
    val first = planStart(today)
    val since = when {
        // It was not touched, so the paydays it asked for already stay as they are.
        saved?.planned == true && (row.since == 0L || row.since == saved.since) -> saved.since
        else -> maxOf(row.since, first)
    }
    demand(row.wantedBy == null || row.wantedBy > since || saved?.since == since, Spot.STARTS) {
        "It has to start before the day you want it."
    }
    if (saved == null) return@runInTransaction dao.insert(row.copy(since = since, finishedOn = null))
    dao.update(row.copy(since = since, finishedOn = saved.finishedOn))
    row.id
}

// The first day a new plan counts from, as days since 1970-01-01.
private fun Store.planStart(today: LocalDate): Long = readBook().planStart(today)

/**
 * Marks a goal finished on [on], or with null opens it again. What was set aside stays on record, but a
 * finished goal holds nothing back.
 */
fun Store.finishGoal(id: Long, on: LocalDate?, today: LocalDate = LocalDate.now()) {
    database.runInTransaction {
        val goal = savedGoal(id)
        // The paydays that passed while it was finished were not missed.
        val since = if (on == null && goal.finishedOn != null) planStart(today) else goal.since
        dao.update(goal.copy(finishedOn = on?.toEpochDay(), since = since))
    }
}

/** Forgets a goal and what was set aside for it. Every entry stays, transfers too. */
fun Store.deleteGoal(id: Long): GoalRemoval = database.runInTransaction<GoalRemoval> {
    val plans = plans()
    val removal = GoalRemoval(
        savedGoal(id),
        plans.goalMoves.filter { it.goalId == id },
        plans.goalPaydays.filter { it.goalId == id },
    )
    dao.deleteGoal(id)
    dao.deleteMovesOfGoal(id)
    dao.deletePaydaysOfGoal(id)
    removal
}

/**
 * Sets money in an account aside for a goal. It moves no money. Whatever the amount, it is this goal's share
 * of the paydays that have come: the rest is spread over those ahead.
 */
fun Store.setAside(goalId: Long, accountId: Long, amount: Long, today: LocalDate = LocalDate.now()): GoalChange =
    database.runInTransaction<GoalChange> {
        val come = paydaysCome(goalId, today)
        val move = GoalMoveRow(goalId = goalId, date = today.toEpochDay(), amount = amount, toId = accountId)
        val change = saveGoalMove(move)
        come.forEach { dao.save(GoalPaydayRow(goalId, it, moveId = change.moveId)) }
        change
    }

/** Passes over a goal's share of the paydays that have come. */
fun Store.skipGoal(goalId: Long, today: LocalDate = LocalDate.now()): GoalSkipped =
    database.runInTransaction<GoalSkipped> {
        val come = paydaysCome(goalId, today)
        come.forEach { dao.save(GoalPaydayRow(goalId, it)) }
        GoalSkipped(goalId, come)
    }

// The paydays that have come whose share of a goal is still waiting, by the schedule's own dates.
internal fun Store.paydaysCome(goalId: Long, today: LocalDate): List<Long> = readBook()
    .goalDues(today, today.plusDays(FAR_DAYS))
    .filter { it.goal.goal.id == goalId && (it.ready || it.date <= today) }
    .flatMap { due -> due.covers.map { it.toEpochDay() } }

/** Frees money that was set aside in an account. It moves no money. */
fun Store.takeFromGoal(goalId: Long, accountId: Long, amount: Long, today: LocalDate = LocalDate.now()): GoalChange =
    saveGoalMove(GoalMoveRow(goalId = goalId, date = today.toEpochDay(), amount = amount, fromId = accountId))

/**
 * Transfers money of a goal out of [accountId]: to the account [toId], to another goal [toGoalId] kept there, or both
 * the same. What goes to an account is no longer set aside. Between two accounts it is an ordinary transfer, and in
 * one account only what the money is for changes.
 */
fun Store.transferFromGoal(
    goalId: Long,
    accountId: Long,
    amount: Long,
    toId: Long = accountId,
    toGoalId: Long? = null,
    today: LocalDate = LocalDate.now(),
): Undoable = together {
    require(toGoalId != goalId) { "Choose another goal." }
    val date = today.toEpochDay()
    demand(amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
    val held = held(goalId, accountId, except = null)
    demand(amount <= held, Spot.AMOUNT) { "Only ${formatPesos(held)} is set aside there for this goal." }
    val entry = if (toId == accountId) {
        null
    } else {
        add(today, Event.Transfer(moneyAccount(accountId), moneyAccount(toId), amount), "From ${savedGoal(goalId).name}", today).id
    }
    val out = saveGoalMove(GoalMoveRow(goalId = goalId, date = date, amount = amount, fromId = accountId, transactionId = entry))
    val into = toGoalId?.let {
        saveGoalMove(GoalMoveRow(goalId = it, date = date, amount = amount, toId = toId, transactionId = entry))
    }
    if (entry != null) Change(entry) else if (into != null) GoalMoved(out.moveId, into.moveId) else out
}

/**
 * Ties a transfer just saved to a goal, so that the goal's money is not taken off safe to spend a second time. With
 * [keep] it goes on being set aside where it went, and without it that money is used. No more than the goal has where
 * the money came from.
 */
fun Store.tieToGoal(transactionId: Long, goalId: Long, keep: Boolean = true) {
    database.runInTransaction {
        val transaction = entry(transactionId).transaction
        val event = transaction.event
        require(event is Event.Transfer) { "Only a transfer can move a goal's money." }
        val held = held(goalId, event.from.id, except = null)
        require(held > 0) { "Nothing is set aside there for that goal." }
        saveGoalMove(
            GoalMoveRow(
                goalId = goalId,
                date = transaction.date.toEpochDay(),
                amount = minOf(event.amount, held),
                fromId = event.from.id,
                toId = event.to.id.takeIf { keep },
                transactionId = transactionId,
            ),
        )
    }
}

/**
 * Sets money that just came in aside for a goal, where it came in. It is extra, so the share of a payday is still
 * asked for. When the account already lacked some of what is kept there, only what is free is set aside.
 */
internal fun Store.addToGoal(transactionId: Long, goalId: Long) {
    val transaction = entry(transactionId).transaction
    val event = transaction.event
    require(event is Event.Income) { "Only money received can be added to a goal." }
    val amount = minOf(event.amount, readBook().freeIn(event.to.id))
    if (amount <= 0) return
    saveGoalMove(
        GoalMoveRow(
            goalId = goalId,
            date = transaction.date.toEpochDay(),
            amount = amount,
            toId = event.to.id,
            transactionId = transactionId,
        ),
    )
}

private fun Store.savedGoal(id: Long): GoalRow = requireNotNull(dao.goals().find { it.id == id }) { "Choose a goal." }

internal fun Store.saveGoalMove(move: GoalMoveRow): GoalChange = database.runInTransaction<GoalChange> {
    require(savedGoal(move.goalId).finishedOn == null) { "That goal is finished. Open it again first." }
    demand(move.amount > 0, Spot.AMOUNT) { "Type an amount more than zero." }
    require(move.fromId != move.toId) { "Choose two different accounts." }
    listOfNotNull(move.fromId, move.toId).forEach { moneyAccount(it) }
    if (move.fromId == null && move.toId != null) requireFree(move.toId, move.amount)
    if (move.fromId != null) {
        val held = held(move.goalId, move.fromId, except = null)
        require(move.amount <= held) { "Only ${formatPesos(held)} is set aside there for this goal." }
    }
    GoalChange(dao.insert(move))
}

// What a goal has in one account, leaving out the move with the id [except].
internal fun Store.held(goalId: Long, accountId: Long, except: Long?): Long = dao.goalMoves()
    .filter { it.goalId == goalId && it.id != except }
    .sumOf { move ->
        (if (move.toId == accountId) move.amount else 0L) - (if (move.fromId == accountId) move.amount else 0L)
    }

/**
 * Money set aside with an entry goes along when that entry is changed from [before]. The entry has to stay the same
 * kind, or Undo could not put the money back. A transfer that got smaller has less for what comes last.
 */
internal fun Store.followed(transaction: Transaction, before: Event) {
    val moves = dao.goalMoves().filter { it.transactionId == transaction.id }
    val money = dao.billMoney().filter { it.transactionId == transaction.id }
    if (moves.isEmpty() && money.isEmpty()) return
    val event = transaction.event
    require(event::class == before::class) {
        "This moved money for a bill or a goal, so it has to stay the same kind of entry."
    }
    val date = transaction.date.toEpochDay()
    when (event) {
        is Event.Income -> {
            val paidInto = (before as Event.Income).to.id
            // What was unused before the pay is in other accounts, and stays there.
            moves.forEach {
                // All of it was for one goal, and still is.
                val amount = if (it.amount == before.amount) event.amount else it.amount
                dao.update(it.copy(date = date, amount = amount, toId = if (it.toId == paidInto) event.to.id else it.toId))
            }
            money.forEach {
                dao.update(it.copy(date = date, accountId = event.to.id, amount = minOf(it.amount, event.amount)))
            }
        }
        is Event.Transfer -> {
            var left = event.amount
            fun share(wanted: Long) = minOf(wanted, left).also { left -= it }
            money.forEach {
                val amount = share(it.amount)
                if (amount == 0L) dao.deleteBillMoney(it.id) else dao.update(it.copy(date = date, accountId = event.to.id, amount = amount))
            }
            // Out of one goal and into another, which then get the same.
            val used = moves.find { it.fromId != null && it.toId == null }
            moves.forEach {
                // One that took a goal's money along moves no more than the goal has where it came from.
                val most = if (it.fromId == null) it.amount else maxOf(0L, held(it.goalId, event.from.id, except = it.id))
                val amount = when {
                    it.fromId != null -> minOf(event.amount, most)
                    used != null -> minOf(event.amount, maxOf(0L, held(used.goalId, event.from.id, except = used.id)))
                    else -> share(most)
                }
                val from = if (it.fromId == null) null else event.from.id
                if (amount == 0L && from == null) {
                    dao.deleteGoalMove(it.id)
                } else {
                    dao.update(it.copy(date = date, amount = amount, fromId = from, toId = it.toId?.let { event.to.id }))
                }
            }
        }
        else -> error("Only pay and transfers set money aside")
    }
}

// No goal may have less than nothing in an account, or safe to spend would come out too high.
internal fun Store.requireGoalsHold() = require(lowestHeld(dao.goalMoves()) >= 0) {
    "Money set aside with this entry was taken back or moved later. Change that in Plan, Goals first."
}
