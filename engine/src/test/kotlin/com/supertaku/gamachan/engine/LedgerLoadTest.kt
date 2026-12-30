package com.supertaku.gamachan.engine

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LedgerLoadTest {

    private val cash = Account(1, AccountKind.CASH)
    private val ben = Account(2, AccountKind.I_OWE)
    private val today = LocalDate.of(2026, 11, 15)

    // A valid history in which the payment has a lower id than the loan it pays, as edits can leave it.
    private val borrow = Transaction(5, today, Event.Borrow(cash, ben, 1_000_00))
    private val repay = Transaction(2, today, Event.Repay(cash, ben, 1_000_00))

    @Test
    fun loadsAHistoryThatWouldFailOneEntryAtATime() {
        assertThrows(IllegalArgumentException::class.java) { Ledger().add(repay.date, repay.event) }

        val ledger = Ledger.load(listOf(borrow, repay), lastId = 5)

        assertEquals(listOf(repay, borrow), ledger.transactions)
        assertEquals(0L, ledger.balance(ben))
    }

    @Test
    fun theNextIdFollowsTheLastOneEverUsed() {
        val ledger = Ledger.load(listOf(borrow, repay), lastId = 9)

        assertEquals(10L, ledger.add(today, Event.Borrow(cash, ben, 1_00)).id)
    }

    @Test
    fun changesAfterLoadingAreStillChecked() {
        val ledger = Ledger.load(listOf(borrow, repay), lastId = 5)

        assertThrows(IllegalArgumentException::class.java) { ledger.delete(borrow.id) }
    }

    @Test
    fun aLoadedHistoryCanBeCheckedForALoanPaidPastZero() {
        Ledger.load(listOf(borrow, repay), lastId = 5).requireAllLoansHold()

        val twice = repay.copy(id = 3)
        assertThrows(IllegalArgumentException::class.java) {
            Ledger.load(listOf(borrow, repay, twice), lastId = 5).requireAllLoansHold()
        }
        // Paid the day before it was borrowed, though it comes to nothing in the end.
        val early = repay.copy(date = today.minusDays(1))
        assertThrows(IllegalArgumentException::class.java) {
            Ledger.load(listOf(borrow, early), lastId = 5).requireAllLoansHold()
        }
    }

    @Test
    fun refusesRepeatedOrImpossibleIds() {
        assertThrows(IllegalArgumentException::class.java) { Ledger.load(listOf(borrow, borrow), lastId = 5) }
        assertThrows(IllegalArgumentException::class.java) { Ledger.load(listOf(borrow), lastId = 4) }
        assertThrows(IllegalArgumentException::class.java) { Ledger.load(listOf(borrow.copy(id = 0)), lastId = 5) }
    }
}
