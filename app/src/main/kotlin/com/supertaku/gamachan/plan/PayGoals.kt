package com.supertaku.gamachan.plan

import com.supertaku.gamachan.Form
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GoalMoveRow
import com.supertaku.gamachan.data.GoalPaydayRow
import com.supertaku.gamachan.data.PaydayRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changePayAccount
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.goals.GoalMoneyDraft
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.GoalWay
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.outlook
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.plainAmount
import java.io.Serializable
import java.time.LocalDate

// Plain rules for pay and goals on one sheet. Only the last one here saves anything.

/** A goal offered with pay, and what was planned for it. Zero when nothing was. */
data class GoalShare(val goal: GoalState, val amount: Long)

/** Every open goal that has started and still needs money, with its share of the payday on [scheduled]. */
fun Book.goalShares(today: LocalDate, scheduled: LocalDate? = null): List<GoalShare> {
    val dues = goalDues(today, today.plusDays(FAR_DAYS)).groupBy { it.goal.goal.id }
    val payday = (scheduled?.takeIf { it > today } ?: today).toEpochDay()
    return goals().filter { it.open && it.toGo != 0L && !(it.planned && it.goal.since > payday) }.map { goal ->
        // With irregular pay and no date ahead, the plan is still what the owner meant to set aside.
        val planned = dues[goal.goal.id]?.first()?.amount ?: outlook(goal.goal, today)?.each ?: goal.goal.perPayday ?: 0L
        GoalShare(goal, minOf(planned, goal.toGo ?: planned))
    }
}

/** The shares as they are filled in, by goal id. */
fun List<GoalShare>.typed(): Map<Long, String> =
    associate { it.goal.goal.id to if (it.amount > 0) plainAmount(it.amount) else "" }

/** What is filled in for each bill and each goal when pay comes in, as it would be typed. */
data class PayShares(val bills: Map<BillDue, String>, val goals: Map<Long, String>)

/**
 * The shares to start from. Never more than the [pay] together: what is due first gets its money first, and the goals
 * what is left. With no pay known yet they are filled in whole.
 */
fun Book.payShares(pay: Long?, scheduled: LocalDate, today: LocalDate): PayShares {
    var left = pay ?: Long.MAX_VALUE
    fun share(wanted: Long): String {
        val amount = minOf(wanted, left)
        left -= amount
        return if (amount > 0) plainAmount(amount) else ""
    }
    val bills = billShares(paydays().dateOf(scheduled), today).associate { it.due.bill to share(it.missing) }
    val goals = goalShares(today, scheduled).associate { it.goal.goal.id to share(it.amount) }
    return PayShares(bills, goals)
}

/** What was typed for each of them. Throws [IllegalArgumentException] with a message to show. */
fun <K> Map<K, String>.centavos(): Map<K, Long> =
    mapValues { requireNotNull(parseCentavos(it.value)) { "Type each amount like 1,250.50." } }

/**
 * Whether goals are offered with this entry: with a payday it confirms, and with irregular pay with every salary,
 * as there may be no payday to confirm.
 */
fun Book.takesGoals(draft: EntryDraft, confirms: Confirms?): Boolean {
    if (confirms is Confirms.Pay) return true
    if (settings.paySchedule !is PaySchedule.Irregular || draft.type != EntryType.INCOME) return false
    return accounts.any { it.id == draft.categoryId && it.kind == AccountKind.INCOME && it.isStarter("Salary") }
}

/** What of the pay moves on from an account that is not for spending, as typed. [toId] is null until picked. */
data class SpendingMove(val amount: String = "", val toId: Long? = null) : Serializable

/** The accounts pay can move on to for spending. None when the one it goes into is for spending itself. */
fun Book.spendingAfter(payInto: Long?): List<AccountRow> {
    val into = accounts.find { it.id == payInto } ?: return emptyList()
    if (into.forSpending) return emptyList()
    return accounts.filter { it.kind.isMoney && it.forSpending && !it.hidden }
}

/** Where that money last went from there, or else the first one. */
fun Book.usualSpending(payInto: Long?): AccountRow? {
    val choices = spendingAfter(payInto)
    val last = done.map { it.transaction }.filter { (it.event as? Event.Transfer)?.from?.id == payInto }
        .maxWithOrNull(compareBy({ it.date }, { it.id }))
    val to = (last?.event as? Event.Transfer)?.to?.id
    return choices.find { it.id == to } ?: choices.firstOrNull()
}

/**
 * The transfer to save with the pay, or null when nothing moves. Throws [IllegalArgumentException] with a message
 * to show.
 */
fun Book.moveAfterPay(pay: Event.Income, move: SpendingMove): Event.Transfer? {
    if (spendingAfter(pay.to.id).isEmpty()) return null
    val amount = requireNotNull(parseCentavos(move.amount)) { "Type the amount to move like 1,250.50." }
    if (amount == 0L) return null
    val to = accounts.find { it.id == move.toId } ?: usualSpending(pay.to.id) ?: return null
    return Event.Transfer(pay.to, Account(to.id, to.kind), amount)
}

/**
 * Safe to spend as it would be with this pay recorded and split, and [move] moved on for spending, or null while
 * something is missing. The transfers in [notYet] are not made, and what they are for is not ready.
 */
fun Book.safeAfterPay(
    draft: EntryDraft,
    scheduled: LocalDate?,
    goals: Map<Long, Long>,
    today: LocalDate,
    move: SpendingMove = SpendingMove(),
    bills: Map<BillDue, Long> = emptyMap(),
    unused: Long = 0,
    notYet: Set<Route> = emptySet(),
): SafeToSpend? {
    val event = try {
        draft.toEvent(accounts) as? Event.Income
    } catch (_: IllegalArgumentException) {
        null
    } ?: return null
    val on = try {
        moveAfterPay(event, move)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val parts = try {
        payParts(event.to.id, event.amount, goals, bills, unused).made(notYet)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val id = nextId
    val date = LocalDate.ofEpochDay(draft.date)
    // What stays belongs to the pay itself, and each transfer to its own entry after it.
    var last = id
    val saved = parts.map { part -> (if (part.moves) ++last else id) to part }
    val events = listOf(id to event) + saved.filter { it.second.moves }.map { (entry, part) -> entry to transferOf(part) } +
        listOfNotNull(on?.let { ++last to it })
    val new = events.map { (entry, what) -> Transaction(entry, date, what) }
    val rows = if (scheduled == null) {
        plans.paydays
    } else {
        val key = scheduled.toEpochDay()
        val old = plans.paydays.find { it.scheduled == key } ?: PaydayRow(key)
        plans.paydays.filter { it.scheduled != key } + old.copy(transactionId = id)
    }

    val paid = trying(plans.copy(paydays = rows), new)
    val dealtWith = parts.flatMap { it.goals.keys }.toSet()
    val dealt = paid.goalDues(today, today.plusDays(FAR_DAYS))
        .filter { it.goal.goal.id in dealtWith && (it.ready || it.date <= today) }
        .flatMap { due -> due.covers.map { GoalPaydayRow(due.goal.goal.id, it.toEpochDay(), transactionId = id) } }
    val after = trying(
        plans.copy(
            paydays = rows,
            goalMoves = plans.goalMoves + saved.flatMap { (entry, part) -> part.goalMoves(draft.date, entry) },
            goalPaydays = plans.goalPaydays + dealt,
            billMoney = plans.billMoney + saved.flatMap { (entry, part) -> part.billMoney(draft.date, entry) },
        ),
        new,
    )
    return after.ledger.safeToSpend(after.budget(today), today)
}

/** The transfer that brings [part] of the pay to its account. */
internal fun Book.transferOf(part: PayPart): Event.Transfer {
    fun account(id: Long) = accounts.first { it.id == id }.let { Account(it.id, it.kind) }
    return Event.Transfer(account(part.route.fromId), account(part.route.toId), part.amount)
}

/** Safe to spend with this money set aside for a goal, or null while something is missing. */
fun Book.safeAfter(draft: GoalMoneyDraft, today: LocalDate): SafeToSpend? {
    val amount = parseCentavos(draft.amount)?.takeIf { it > 0 && draft.way == GoalWay.SET_ASIDE } ?: return null
    val account = draft.accountId ?: return null
    // Saving it deals with the paydays that have come, so their share is not waiting any more.
    val dealt = goalDues(today, today.plusDays(FAR_DAYS))
        .filter { it.goal.goal.id == draft.goalId && (it.ready || it.date <= today) }
        .flatMap { due -> due.covers.map { GoalPaydayRow(draft.goalId, it.toEpochDay()) } }
    val move = GoalMoveRow(goalId = draft.goalId, date = today.toEpochDay(), amount = amount, toId = account)
    val after = trying(plans.copy(goalMoves = plans.goalMoves + move, goalPaydays = plans.goalPaydays + dealt))
    return after.ledger.safeToSpend(after.budget(today), today)
}

/** Saves the pay of [form], and what of it moves on for spending. Nothing when that payday was confirmed already. */
internal fun savePay(store: Store, form: Form.Sweldo, today: LocalDate = LocalDate.now()): List<Change> {
    val date = LocalDate.ofEpochDay(form.draft.date)
    val pay = form.draft.toEvent(store.accounts())
    val change = store.confirmPayday(
        LocalDate.ofEpochDay(form.scheduled),
        date,
        pay,
        form.draft.note,
        today,
        goals = form.goals.centavos(),
        bills = form.bills.centavos(),
        unused = requireNotNull(parseCentavos(form.unused)) { "Type each amount like 1,250.50." },
        notYet = form.notYet,
    ) ?: return emptyList()
    // The first pay says where the next ones go.
    if (store.snapshot().payAccount() == null) form.draft.accountId?.let(store::changePayAccount)
    val on = (pay as? Event.Income)?.let { store.snapshot().moveAfterPay(it, form.move) }
    return listOfNotNull(change, on?.let { Change(store.add(date, it, today = today, paidWith = change.id).id) })
}
