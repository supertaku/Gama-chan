package com.supertaku.gamachan.loans

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.unsettledDues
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

/**
 * The people some entry or planned repayment is about, on either side. Others, such as one whose only entry
 * was undone, are never listed.
 */
fun Book.knownPeople(): List<AccountRow> {
    val used = entries.flatMapTo(HashSet()) { entry -> entry.transaction.postings.map { it.account.id } }
    plans.planned.forEach { item -> item.lenderId?.let { used.add(it) } }
    return accounts.filter { it.kind.isLoan && it.id in used }
}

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
