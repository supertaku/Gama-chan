package com.supertaku.gamachan.mascot

import com.supertaku.gamachan.budgets.BudgetState
import com.supertaku.gamachan.budgets.budgets
import com.supertaku.gamachan.budgets.isNone
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.outlook
import com.supertaku.gamachan.history.category
import com.supertaku.gamachan.loans.loans
import com.supertaku.gamachan.ui.capitalized
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

// Plain rules for what he notices in the records, by counting alone. The words are in Lines.kt.

/** Something he noticed. [key] tells it from the others, and [rest] is how many days pass before he says it again. */
sealed interface Notice {
    val key: String
    val rest: Long get() = NEXT_BUT_ONE

    /** A budget is half gone, nearly gone or over. Said once for each in its time. */
    data class BudgetUsed(
        val name: String,
        val level: Int,
        val left: Long,
        val daysLeft: Int,
        override val key: String,
    ) : Notice {
        override val rest get() = ONCE
    }

    /** With what is spent a day until now, a budget is gone on [on]. */
    data class BudgetPace(val name: String, val on: LocalDate, override val key: String) : Notice

    /** What the most was spent on yesterday. */
    data class Yesterday(val item: String, val amount: Long, val treat: Boolean, val day: LocalDate) : Notice {
        override val key get() = "yesterday:$day"
    }

    /** The same thing again and again since Monday. */
    data class Habit(val item: String, val times: Int, val total: Long, val monday: LocalDate) : Notice {
        override val key get() = "habit:${item.lowercase()}:$monday"
    }

    /** More than usual is spent on this day of the week. */
    data class Weekday(val day: DayOfWeek, val usual: Long) : Notice {
        override val key get() = "weekday:$day"
    }

    data class NoSpending(val days: Int) : Notice {
        override val key get() = "none"
    }

    /** A goal that is nearly there. [paydays] is known when something is set aside for it on each. */
    data class GoalNear(val name: String, val paydays: Int?, val left: Long, val id: Long) : Notice {
        override val key get() = "goal:$id"
        override val rest get() = A_WEEK
    }

    /** What is in Random, and the thing that most of it went to. */
    data class InRandom(val total: Long, val most: String) : Notice {
        override val key get() = "random"
        override val rest get() = A_WEEK
    }

    /** A bill that was paid with more or less than the time before. */
    data class BillChanged(val name: String, val amount: Long, val change: Long, override val key: String) : Notice

    /** Money that is still with someone, or that is still to be given back to them. */
    data class LoanOpen(val name: String, val left: Long, val mine: Boolean, val id: Long) : Notice {
        override val key get() = "loan:$id"
        override val rest get() = A_WEEK
    }

    private companion object {
        /** Not two days in a row. */
        const val NEXT_BUT_ONE = 2L
        const val A_WEEK = 7L
        const val ONCE = Long.MAX_VALUE
    }
}

/** The most he says in a day besides what the day itself is about. */
private const val MOST = 5

private const val HALF = 50
private const val MOST_OF_IT = 80
private const val ALL = 100

/** So many days into its time, what was spent of a budget says something about the rest. */
private const val PACE_DAYS = 5
private const val PACE_PERCENT = 30

/** What counts as a habit in one week. */
private const val HABIT = 3

/** A day of the week is told from the others only after this many weeks, by half as much again. */
private const val WEEKS = 4L
private const val WEEKS_BACK = 8L

private const val PESO = 100L
private const val LONGEST_PAUSE = 14
private const val NEAR_PAYDAYS = 3L
private const val NEAR_PART = 0.8f
private const val IN_RANDOM = 3
private const val BILL_DAYS = 7L
private const val LOAN_DAYS = 30L

/** One thing that was bought. */
private data class Bought(val item: String, val amount: Long, val date: LocalDate, val serious: Boolean, val treat: Boolean, val random: Boolean)

/**
 * What he has noticed [today], the most useful first. [said] has the day, since 1970-01-01, on which each was said last:
 * what was said today stays, and the rest waits its time. Family, health and debt are never among what he wonders about.
 */
fun Book.notices(today: LocalDate, said: Map<String, Long> = emptyMap()): List<Notice> {
    val bought = bought(today)
    val rows = budgets(today).rows
    val used = rows.mapNotNull { budgetUsed(it, today) }.filter { it.due(said, today) }
    val paced = rows.filter { row -> used.none { it.name == row.name } }.mapNotNull { budgetPace(it, today) }
    val all = used.sortedByDescending { it.level } + paced + listOfNotNull(billChanged(today)) + goalsNear(today) +
        loansOpen(today) + listOfNotNull(
            habit(bought, today),
            yesterday(bought, today),
            weekday(bought, today),
            noSpending(bought, today),
            inRandom(bought, today),
        )
    return all.filter { it.due(said, today) }.take(MOST)
}

private fun Notice.due(said: Map<String, Long>, today: LocalDate): Boolean {
    val last = said[key] ?: return true
    val days = today.toEpochDay() - last
    return days <= 0 || days >= rest
}

// Bills are planned, so he does not wonder about them.
private fun Book.bought(today: LocalDate): List<Bought> {
    val planned = plans.settled.mapNotNull { it.transactionId }.toSet()
    return entries.mapNotNull { entry ->
        val event = entry.transaction.event
        val amount = when (event) {
            is Event.Expense -> event.amount
            is Event.CardPurchase -> event.amount
            else -> return@mapNotNull null
        }
        if (entry.transaction.id in planned || entry.transaction.date > today) return@mapNotNull null
        val category = accounts.find { it.id == event.category()?.id }
        Bought(
            entry.note.trim().capitalized(),
            amount,
            entry.transaction.date,
            serious = isSerious(event),
            treat = category != null && TREATS.any(category::isStarter),
            random = category != null && category.isStarter("Random"),
        )
    }
}

private val TREATS = listOf("Fun", "Food", "Shopping", "Random")

/** The first and last day a budget is for, as far as they are known. */
private fun Book.timeOf(row: BudgetState, today: LocalDate): Pair<LocalDate, LocalDate> {
    val first = row.budget.startsOn?.let(LocalDate::ofEpochDay)
    val last = row.budget.endsOn?.let(LocalDate::ofEpochDay)
    val month = today.withDayOfMonth(1) to today.with(TemporalAdjusters.lastDayOfMonth())
    val period = budgets(today).period?.takeIf { row.eachPayday } ?: return (first ?: month.first) to (last ?: month.second)
    return period.from to (period.to ?: month.second)
}

private fun Book.budgetUsed(row: BudgetState, today: LocalDate): Notice.BudgetUsed? {
    if (row.amount <= 0) return null
    val percent = row.spent * ALL / row.amount
    val level = when {
        row.over -> ALL
        percent >= MOST_OF_IT -> MOST_OF_IT
        percent >= HALF -> HALF
        else -> return null
    }
    val (first, last) = timeOf(row, today)
    val days = (last.toEpochDay() - today.toEpochDay()).toInt()
    return Notice.BudgetUsed(row.name, level, row.left, days, "budget:${row.budget.id}:$first:$level")
}

private fun Book.budgetPace(row: BudgetState, today: LocalDate): Notice.BudgetPace? {
    val (first, last) = timeOf(row, today)
    val gone = today.toEpochDay() - first.toEpochDay() + 1
    if (row.amount <= 0 || row.over || gone < PACE_DAYS || row.spent * ALL < row.amount * PACE_PERCENT) return null
    val until = first.plusDays(row.amount * gone / row.spent)
    // A day or two before the end is close enough.
    if (until > last.minusDays(2) || until <= today) return null
    return Notice.BudgetPace(row.name, until, "pace:${row.budget.id}:$first")
}

private fun yesterday(bought: List<Bought>, today: LocalDate): Notice.Yesterday? {
    val day = today.minusDays(1)
    val most = bought.filter { it.date == day && !it.serious && it.item.isNotEmpty() }.maxByOrNull { it.amount } ?: return null
    return Notice.Yesterday(most.item, most.amount, most.treat, day)
}

private fun habit(bought: List<Bought>, today: LocalDate): Notice.Habit? {
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val same = bought.filter { it.date >= monday && !it.serious && it.item.isNotEmpty() }
        .groupBy { it.item.lowercase() }.values
        .filter { it.size >= HABIT }
        .maxByOrNull { all -> all.sumOf { it.amount } } ?: return null
    return Notice.Habit(same.last().item, same.size, same.sumOf { it.amount }, monday)
}

private fun Book.weekday(bought: List<Bought>, today: LocalDate): Notice.Weekday? {
    val since = maxOf(settings.recordsSince ?: return null, today.minusWeeks(WEEKS_BACK))
    if (since > today.minusWeeks(WEEKS)) return null
    val days = generateSequence(today.minusDays(1)) { it.minusDays(1) }.takeWhile { it >= since }.toList()
    val spent = bought.groupBy { it.date }.mapValues { (_, all) -> all.sumOf { it.amount } }
    val (same, others) = days.partition { it.dayOfWeek == today.dayOfWeek }
    // One big day is no pattern.
    if (same.size < WEEKS || same.count { (spent[it] ?: 0) > 0 } < WEEKS - 1) return null
    val usual = same.map { spent[it] ?: 0 }.sorted().let { it[it.size / 2] }
    val other = others.sumOf { spent[it] ?: 0 } / others.size
    return Notice.Weekday(today.dayOfWeek, usual - usual % PESO).takeIf { usual >= PESO && usual * 2 > other * 3 }
}

private fun noSpending(bought: List<Bought>, today: LocalDate): Notice.NoSpending? {
    val last = bought.maxOfOrNull { it.date } ?: return null
    val days = (today.toEpochDay() - last.toEpochDay()).toInt() - 1
    return Notice.NoSpending(days).takeIf { days in 2..LONGEST_PAUSE }
}

private fun Book.goalsNear(today: LocalDate): List<Notice> = goals().filter { it.open && it.saved > 0 }.mapNotNull { goal ->
    val left = goal.toGo?.takeIf { it > 0 } ?: return@mapNotNull null
    val paydays = outlook(goal.goal, today)?.paydays?.takeIf { it <= NEAR_PAYDAYS }?.toInt()
    if (paydays == null && (goal.reached ?: 0f) < NEAR_PART) return@mapNotNull null
    Notice.GoalNear(goal.goal.name, paydays, left, goal.goal.id)
}

private fun Book.inRandom(bought: List<Bought>, today: LocalDate): Notice.InRandom? {
    val budgets = budgets(today)
    val state = budgets.none ?: budgets.rows.find { it.budget.isNone } ?: return null
    val from = timeOf(state, today).first
    val inside = bought.filter { it.random && it.date >= from && it.item.isNotEmpty() }
    if (inside.size < IN_RANDOM || state.spent <= 0) return null
    val most = inside.groupBy { it.item.lowercase() }.values.maxBy { all -> all.sumOf { it.amount } }
    return Notice.InRandom(state.spent, most.last().item)
}

private fun Book.billChanged(today: LocalDate): Notice.BillChanged? = plans.planned
    .filter { it.cardId == null && it.lenderId == null }
    .mapNotNull { bill ->
        val paid = plans.settled.filter { it.plannedId == bill.id }.sortedByDescending { it.due }
            .mapNotNull { mark -> entries.find { it.transaction.id == mark.transactionId }?.transaction }.take(2)
        if (paid.size < 2 || paid[0].date < today.minusDays(BILL_DAYS)) return@mapNotNull null
        val (now, before) = paid.map { paid -> paid.postings.filter { it.account.kind == AccountKind.EXPENSE }.sumOf { it.amount } }
        // A tenth more or less is worth a word.
        if (abs(now - before) * 10 < before || now == before) return@mapNotNull null
        Notice.BillChanged(bill.name, now, now - before, "bill:${bill.id}:${paid[0].id}")
    }
    .maxByOrNull { abs(it.change) }

/** One that is still with someone for a month, and one of his own that has no planned date. */
private fun Book.loansOpen(today: LocalDate): List<Notice> {
    fun old(id: Long) = entries.filter { entry -> entry.transaction.postings.any { it.account.id == id } }
        .minOfOrNull { it.transaction.date }?.let { it <= today.minusDays(LOAN_DAYS) } == true
    val loans = loans(today)
    val theirs = loans.owedToMe.filter { it.left > 0 && old(it.person.id) }.maxByOrNull { it.left }
    val mine = loans.iOwe.filter { it.left > 0 && it.next == null && old(it.person.id) }.maxByOrNull { it.left }
    return listOfNotNull(theirs, mine).map {
        Notice.LoanOpen(it.person.name, it.left, it.person.kind == AccountKind.I_OWE, it.person.id)
    }
}

/** Pay and bills come before anything he noticed. */
val Mood.needsYou: Boolean get() = this !is Mood.Day
