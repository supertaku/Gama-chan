package com.supertaku.gamachan.plan

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.supertaku.gamachan.R
import com.supertaku.gamachan.cards.cardBillsUntil
import com.supertaku.gamachan.cards.nextCardBill
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.goals.GoalDue
import com.supertaku.gamachan.goals.goalDues
import com.supertaku.gamachan.ui.theme.CardLook
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.IOweLook
import java.time.LocalDate
import java.time.YearMonth

// Plain rules for the lists and the calendar of what is ahead. Nothing here saves anything.

/** One line of what is ahead: something to pay, or something to set aside. */
sealed interface Coming {
    val name: String
    val date: LocalDate
    val amount: Long
    val mark: Mark

    data class Pay(val due: Due) : Coming {
        override val name: String get() = due.item.name
        override val date: LocalDate get() = due.date
        override val amount: Long get() = due.item.amount
        override val mark: Mark get() = due.item.mark
    }

    /** It stays in the owner's account, so it is never written with a minus. */
    data class Save(val goal: GoalDue) : Coming {
        override val name: String get() = goal.goal.goal.name
        override val date: LocalDate get() = goal.date
        override val amount: Long get() = goal.amount
        override val mark: Mark get() = Mark.GOAL
    }
}

/** The dots of the calendar. */
enum class Mark(@StringRes val label: Int, val color: Color) {
    BILL(R.string.mark_bill, CategoryLook.BILLS.color),
    CARD(R.string.mark_card, CardLook.color),
    INSTALLMENT(R.string.mark_installment, CategoryLook.SHOPPING.color),
    REPAYMENT(R.string.mark_repayment, IOweLook.color),
    GOAL(R.string.mark_goal, CategoryLook.HEALTH.color),
}

val PlannedRow.mark: Mark
    get() = when {
        cardId != null -> Mark.CARD
        lenderId != null -> Mark.REPAYMENT
        installment -> Mark.INSTALLMENT
        else -> Mark.BILL
    }

/** Both kinds in one list, earliest first. On one day, what is to be paid comes before what is set aside. */
fun coming(dues: List<Due>, goals: List<GoalDue> = emptyList()): List<Coming> =
    (dues.map { Coming.Pay(it) } + goals.map { Coming.Save(it) }).sortedBy { it.date.toEpochDay() }

/** What is ahead in one month, by its day. */
data class DueDays(val month: YearMonth, val days: Map<LocalDate, List<Coming>>)

/** Every payment still to make in this month, cards included, and every share of a goal. */
fun Book.dueDays(month: YearMonth, today: LocalDate): DueDays {
    val last = month.atEndOfMonth()
    val cards = cardBillsUntil(today, last).map { it.due() }
    val all = coming(openDues(last) + cards, goalDues(today, last))
    return DueDays(month, all.filter { YearMonth.from(it.date) == month }.groupBy { it.date })
}

/** The next payment of this card or pay later account, planned by the owner or shown by itself. */
fun Book.nextCardDue(cardId: Long, today: LocalDate): Due? {
    val upcoming = upcoming(today)
    return (upcoming.before + upcoming.after + upcoming.later).find { it.item.cardId == cardId }
        // Paid for this month, it may still have a bill in a later one.
        ?: accounts.find { it.id == cardId }?.let { nextCardBill(it, today)?.due() }
}

/** The payments made of this item, the latest first. */
fun Book.lastPayments(item: PlannedRow, most: Int = 3): List<Entry> {
    val ids = plans.settled.filter { it.plannedId == item.id }.mapNotNull { it.transactionId }.toSet()
    return latest(most) { it.transaction.id in ids }
}

/** The payments made to this card, the latest first. */
fun Book.lastCardPayments(cardId: Long, most: Int = 3): List<Entry> =
    latest(most) { (it.transaction.event as? Event.CardPayment)?.card?.id == cardId }

private fun Book.latest(most: Int, which: (Entry) -> Boolean): List<Entry> = entries.filter(which)
    .sortedWith(compareByDescending<Entry> { it.transaction.date }.thenByDescending { it.transaction.id })
    .take(most)
