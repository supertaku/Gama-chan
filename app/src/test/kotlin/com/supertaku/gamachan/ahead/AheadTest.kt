package com.supertaku.gamachan.ahead

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.plan.Repeat
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Pay is expected on Jan 15, on Jan 29 (the 31st is a Sunday) and on Feb 15. */
@RunWith(RobolectricTestRunner::class)
class AheadTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val today = date(1, 18)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 14_000_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 9_000_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            date(1, 1),
        )
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun row(name: String) = store.accounts().first { it.name == name }

    private fun account(name: String) = row(name).let { Account(it.id, it.kind) }

    private fun confirmPay(into: String) = store.confirmPayday(
        date(1, 15),
        date(1, 15),
        Event.Income(account(into), account("Salary"), 15_000_00),
        "Salary",
        today,
    )

    private fun guess(on: LocalDate = today) = store.snapshot().ahead(on) as Ahead.Guess

    @Test
    fun nothingIsGuessedForTheFirstFourteenDays() {
        assertEquals(Ahead.Learning(10), store.snapshot().ahead(date(1, 10)))
        assertFalse(store.snapshot().canLookAhead(date(1, 14)))
        assertTrue(store.snapshot().canLookAhead(date(1, 15)))
    }

    @Test
    fun itRunsToTheDayBeforeThePaydayAfterNext() {
        val guess = guess()

        assertEquals(today, guess.ahead.days.first().date)
        assertEquals(date(1, 29), guess.ahead.payday)
        assertEquals(date(2, 14), guess.ahead.days.last().date)
        assertFalse(guess.stopsEarly)
    }

    @Test
    fun withNoPayConfirmedNoneIsExpected() {
        val guess = guess()

        assertEquals(PayGuess.NotKnown, guess.pay)
        assertEquals(0L, guess.ahead.days.sumOf { it.pay })
        assertTrue(guess.latePay)
    }

    @Test
    fun theNextPayIsGuessedToBeLikeTheLastOne() {
        confirmPay("Cash")

        val guess = guess()

        assertEquals(PayGuess.Counted(15_000_00), guess.pay)
        assertEquals(15_000_00L, guess.ahead.days.first { it.date == date(1, 29) }.pay)
        assertEquals(29_000_00L, guess.ahead.money)
        assertFalse(guess.latePay)
    }

    @Test
    fun payIntoAnAccountNotForSpendingIsLeftOut() {
        confirmPay("BDO")

        val guess = guess()

        assertEquals(PayGuess.NotForSpending, guess.pay)
        assertEquals(0L, guess.ahead.days.sumOf { it.pay })
    }

    @Test
    fun aPlannedBillIsNamedOnItsDayAndTakenOnce() {
        store.savePlanned(
            PlannedRow(
                name = "Rent",
                amount = 3_000_00,
                firstDue = date(1, 20).toEpochDay(),
                repeats = Repeat.ONCE.code,
                accountId = row("Cash").id,
                categoryId = row("Bills").id,
            ),
        )

        val guess = guess()

        val day = guess.ahead.days.first { it.date == date(1, 20) }
        assertEquals(3_000_00L, day.planned)
        assertEquals(0L, day.unnamed)
        assertEquals(listOf("Rent"), guess.planned[date(1, 20)])
        assertEquals(11_000_00L, guess.ahead.days.last().money)
    }

    @Test
    fun irregularPayHasNoAmountToExpect() {
        store.changeSchedule(PaySchedule.Irregular(setOf(date(1, 29))), today)

        val guess = guess()

        assertEquals(PayGuess.Irregular, guess.pay)
        assertTrue(guess.stopsEarly)
        assertEquals(date(1, 28), guess.ahead.days.last().date)
    }

    @Test
    fun withNoPayDateAheadThereIsNoGuess() {
        store.changeSchedule(PaySchedule.Irregular(emptySet()), today)

        assertEquals(Ahead.NoPayday, store.snapshot().ahead(today))
        assertFalse(store.snapshot().canLookAhead(today))
    }
}
