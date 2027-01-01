package com.supertaku.gamachan.mascot

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalMoveRow
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.deletePlanned
import com.supertaku.gamachan.data.finishGoal
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.payAlready
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.saveGoalMove
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.skipPlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.plan.Repeat
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The totals on his ID. */
@RunWith(RobolectricTestRunner::class)
class TogetherTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val first = LocalDate.of(2027, 1, 7)
    private val later = LocalDate.of(2027, 6, 1)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 50_000_00, forSpending = true),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 500_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            first,
        )
    }

    @After
    fun close() = database.close()

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private fun add(date: LocalDate, event: Event) = store.add(date, event, today = later)

    private fun together(today: LocalDate = later) = store.snapshot().together(today)

    private fun bill(name: String, installment: Boolean = false, payments: Int? = null) = store.savePlanned(
        PlannedRow(
            name = name,
            amount = 1_000_00,
            firstDue = date(1, 10).toEpochDay(),
            repeats = Repeat.MONTHLY.code,
            accountId = account("Cash").id,
            categoryId = account("Bills").id,
            payments = payments,
            installment = installment,
        ),
    )

    private fun pay(id: Long, due: LocalDate) =
        store.confirmPlanned(id, due, due, Event.Expense(account("Cash"), account("Bills"), 1_000_00), "", later)

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    @Test
    fun theFirstDayIsDayOneWithNothingDoneYet() {
        // What an account started with is neither an entry nor money that came in.
        assertEquals(Together(first, 1, 0, 0, 0, 0, 0, 0), together(first))
        assertEquals(2, together(first.plusDays(1)).days)
        // With the phone's clock set back, it is still the first day.
        assertEquals(1, together(first.minusDays(3)).days)
    }

    @Test
    fun billsCountOnceTheyArePaid() {
        val rent = bill("Rent")
        pay(rent, date(1, 10))
        pay(rent, date(2, 10))
        store.payAlready(rent, date(3, 10))
        store.skipPlanned(rent, date(4, 10))
        // The card's own bill was never planned.
        add(date(1, 20), Event.CardPayment(account("Cash"), account("Visa"), 500_00))
        assertEquals(4, together().billsPaid)
        // What was paid stays paid without the bill.
        store.deletePlanned(rent)
        assertEquals(3, together().billsPaid)
    }

    @Test
    fun moneyInIsPayAndNotWhatOnlyMoved() {
        val salary = account("Salary")
        val cash = account("Cash")
        store.confirmPayday(date(1, 15), date(1, 15), Event.Income(cash, salary, 20_000_00), "", later)
        add(date(2, 3), Event.Income(cash, salary, 1_500_50))
        add(date(2, 4), Event.Borrow(cash, store.person(AccountKind.I_OWE, "Ana"), 3_000_00))
        add(date(2, 5), Event.Expense(cash, account("Food"), 250_00))
        val all = together()
        assertEquals(21_500_50, all.moneyIn)
        assertEquals(1, all.paydays)
        assertEquals(4, all.entries)
    }

    @Test
    fun aLoanCountsEachTimeItIsPaidBackInFull() {
        val cash = account("Cash")
        val ana = store.person(AccountKind.I_OWE, "Ana")
        add(date(2, 1), Event.Borrow(cash, ana, 3_000_00))
        add(date(2, 2), Event.Repay(cash, ana, 1_000_00))
        assertEquals(0, together().paidOff)
        add(date(2, 3), Event.Repay(cash, ana, 2_000_00, 100_00))
        assertEquals(1, together().paidOff)
        add(date(3, 1), Event.Borrow(cash, ana, 500_00))
        assertEquals(1, together().paidOff)
        add(date(3, 2), Event.Repay(cash, ana, 500_00))
        assertEquals(2, together().paidOff)
    }

    @Test
    fun anInstallmentCountsAfterItsLastPayment() {
        val phone = bill("Phone", installment = true, payments = 2)
        pay(phone, date(1, 10))
        assertEquals(0, together().paidOff)
        pay(phone, date(2, 10))
        assertEquals(1, together().paidOff)
    }

    @Test
    fun aGoalCountsWithAllItNeedsOrWhenFinished() {
        val trip = store.saveGoal(GoalRow(name = "Trip", target = 5_000_00), first)
        store.saveGoal(GoalRow(name = "Whenever", target = 0), first)
        assertEquals(0, together().goals)
        store.saveGoalMove(
            GoalMoveRow(goalId = trip, date = first.toEpochDay(), amount = 5_000_00, toId = account("Cash").id),
        )
        assertEquals(1, together().goals)
        store.finishGoal(trip, date(3, 1), later)
        assertEquals(1, together().goals)
    }
}
