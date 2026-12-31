package com.supertaku.gamachan.loans

import com.supertaku.gamachan.accounts.startOf
import com.supertaku.gamachan.budgets.inAMonth
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.log.guessAccount
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.Repeat
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.paymentsMade
import com.supertaku.gamachan.plan.unsettledDues
import com.supertaku.gamachan.ui.plainAmount
import java.time.LocalDate

// Plain rules for loans: nothing here saves anything, and nothing here knows about screens.

/** What is left on the loan with [person], as a positive figure. [without] leaves out an entry being changed. */
fun Book.left(person: AccountRow, without: Long? = null): Long = leftOn(person, entries, without)

/** [left], for when only the entries are at hand. */
fun leftOn(person: AccountRow, entries: List<Entry>, without: Long? = null): Long {
    val sum = entries
        .filter { it.transaction.id != without }
        .flatMap { it.transaction.postings }
        .filter { it.account.id == person.id }
        .sumOf { it.amount }
    return if (person.kind.isDebt) -sum else sum
}

/** Money to or from someone on a loan, with the account usual for them. The amount is the owner's to type. */
fun Book.loanDraft(person: AccountRow, type: EntryType, today: LocalDate): EntryDraft {
    // Paid back in full is what is left. Less can be typed over it.
    val back = left(person).takeIf { it > 0 && (type == EntryType.COLLECT || type == EntryType.REPAY) }
    val draft = EntryDraft(
        date = today.toEpochDay(),
        type = type,
        amount = back?.let(::plainAmount).orEmpty(),
        personId = person.id,
    )
    val choices = draft.accountChoices(accounts)
    fun usual(like: EntryType) = guessAccount(like, "", null, person.id, choices, entries)
    val account = choices.singleOrNull()?.id ?: usual(type) ?: when (type) {
        // The first time, money goes back to where it came from.
        EntryType.COLLECT -> usual(EntryType.LEND)
        EntryType.REPAY -> usual(EntryType.BORROW)
        else -> null
    }
    return draft.copy(accountId = account)
}

/**
 * The people some entry or planned repayment is about, on either side. Others, such as one whose only entry
 * was undone, are never listed.
 */
fun Book.knownPeople(): List<AccountRow> {
    val used = entries.flatMapTo(HashSet()) { entry -> entry.transaction.postings.map { it.account.id } }
    plans.planned.forEach { item -> item.lenderId?.let { used.add(it) } }
    return accounts.filter { it.kind.isLoan && it.id in used }
}

/** One thing that happened to a loan. */
data class LoanMove(
    val entry: Entry,
    /** Above zero when it made the loan larger. */
    val change: Long,
    /** What came into the owner's accounts, below zero for what went out. Zero when no money moved. */
    val money: Long,
)

/** The loan running now: all that was lent on it, what has been paid back, and what happened last. */
data class LoanStory(
    val lent: Long,
    val paid: Long,
    val last: List<LoanMove>,
    /** The entry for a loan from before the app. */
    val start: Entry?,
) {
    /** How much of it is paid back, from 0 to 1. */
    val part: Float get() = if (lent <= 0) 0f else (paid.toDouble() / lent).coerceIn(0.0, 1.0).toFloat()
}

/** A loan that was paid off is over: one after it starts from nothing. */
fun Book.loanStory(person: AccountRow, most: Int = 3): LoanStory {
    val moves = entries
        .sortedWith(compareBy<Entry> { it.transaction.date }.thenBy { it.transaction.id })
        .mapNotNull { entry ->
            val postings = entry.transaction.postings
            val change = postings.filter { it.account.id == person.id }.sumOf { it.amount }
            if (change == 0L) return@mapNotNull null
            LoanMove(
                entry,
                if (person.kind.isDebt) -change else change,
                postings.filter { it.account.kind.isMoney }.sumOf { it.amount },
            )
        }
    var lent = 0L
    var paid = 0L
    for (move in moves) {
        if (move.change > 0) lent += move.change else paid -= move.change
        if (paid >= lent) {
            lent = 0
            paid = 0
        }
    }
    val since = moves.filter { it.entry.transaction.event !is Event.OpeningBalance }
    return LoanStory(lent, paid, since.takeLast(most).asReversed(), startOf(person.id))
}

/** An installment paid straight to who sold it, and how far along it is. */
data class DirectInstallment(val item: PlannedRow, val next: Due, val paid: Int, val count: Int) {
    val left: Long get() = item.amount * (count - paid)
}

/** Every one with a payment still to make, the one due next first. */
fun Book.directInstallments(today: LocalDate): List<DirectInstallment> {
    val dues = openDues(today.plusDays(FAR_DAYS)).filter { it.item.installment }.distinctBy { it.item.id }
    return dues.map { due ->
        val item = due.item
        DirectInstallment(item, due, paymentsMade(item) + item.paidBefore, (item.payments ?: 0) + item.paidBefore)
    }
}

/** What an installment comes to in a month. One paid on every payday is paid more than once in it. */
fun Book.monthly(item: PlannedRow): Long =
    if (item.repeats == Repeat.PAYDAY.code) settings.paySchedule.inAMonth(item.amount) ?: item.amount else item.amount

/** One row of the Loans section. */
data class PersonLoan(
    val person: AccountRow,
    val left: Long,
    /** The next planned repayment to make, if there is one. */
    val next: Due? = null,
    /** A planned repayment that has not run out of dates, so that it can be changed. */
    val plan: PlannedRow? = null,
)

data class Loans(val iOwe: List<PersonLoan>, val owedToMe: List<PersonLoan>) {
    val isEmpty: Boolean get() = iOwe.isEmpty() && owedToMe.isEmpty()
    val iOweTotal: Long get() = iOwe.sumOf { it.left }
    val owedToMeTotal: Long get() = owedToMe.sumOf { it.left }
}

/** Everyone with something left, and anyone paid off who still has a repayment planned. */
fun Book.loans(today: LocalDate): Loans {
    val far = today.plusDays(FAR_DAYS)
    val dues = openDues(far)
    val waiting = unsettledDues(far)
    val rows = knownPeople()
        .sortedWith(compareBy<AccountRow> { it.name.lowercase() }.thenBy { it.id })
        .map { person ->
            val next = dues.find { it.item.lenderId == person.id }
            val id = next?.item?.id ?: waiting.find { it.item.lenderId == person.id }?.item?.id
            PersonLoan(person, left(person), next, plans.planned.find { it.id == id })
        }
        .filter { it.left > 0 || it.plan != null }
    return Loans(
        iOwe = rows.filter { it.person.kind == AccountKind.I_OWE },
        owedToMe = rows.filter { it.person.kind == AccountKind.OWES_ME },
    )
}
