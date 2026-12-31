package com.supertaku.gamachan.plan

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.calendar.calendarMonth
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.makeDueAgain
import com.supertaku.gamachan.data.payAlready
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.savePlannedPaidAlready
import com.supertaku.gamachan.data.setAsideForBill
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A due date paid in advance or by someone else, with nothing in the account it is paid from. */
@RunWith(RobolectricTestRunner::class)
class AlreadyPaidTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val today = date(1, 7)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 0, forSpending = true),
                NewAccount("Savings", AccountKind.BANK, 2_000_00, forSpending = false),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 500_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today,
        )
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun id(name: String) = store.accounts().first { it.name == name }.id

    private fun draft(due: LocalDate = date(1, 12), repeat: Repeat = Repeat.MONTHLY) = PlannedDraft(
        name = "Rent",
        amount = "8,000",
        repeat = repeat,
        due = due.toEpochDay(),
        accountId = id("Cash"),
        categoryId = id("Bills"),
    )

    private fun dues(last: LocalDate = date(3, 31)) = store.snapshot().openDues(last).map { it.date }

    @Test
    fun theClosestDueDateIsClosedWithoutAnyMoney() {
        val rent = store.savePlanned(draft().toRow())
        val before = store.snapshot()
        val paid = checkNotNull(store.payAlready(rent, date(1, 12)))

        assertEquals(listOf(date(2, 12), date(3, 12)), dues())
        assertEquals(before.entries, store.snapshot().entries)
        assertEquals(before.accounts.map { before.balance(it) }, store.snapshot().run { accounts.map { balance(it) } })
        // It is closed once.
        assertNull(store.payAlready(rent, date(1, 12)))

        store.takeBack(listOf(paid), today)
        assertEquals(listOf(date(1, 12), date(2, 12), date(3, 12)), dues())
        assertEquals(emptyList<Any>(), store.snapshot().alreadyPaid())
    }

    @Test
    fun itShowsAsPaidInTheCalendarOnTheDayItWasDue() {
        val rent = store.savePlanned(draft().toRow())
        store.payAlready(rent, date(1, 12))
        val month = store.snapshot().calendarMonth(YearMonth.of(2027, 1), today)

        val day = month.days.getValue(date(1, 12))
        assertEquals(listOf(Mark.BILL), day.paid)
        assertEquals(0L, day.spent)
        assertEquals(emptyList<Any>(), month.ahead)
        val shown = month.settled.single() as Settled.Already
        assertEquals(Triple("Rent", 8_000_00L, date(1, 12)), Triple(shown.item.name, shown.amount, shown.shownOn))
    }

    @Test
    fun whatItCostStaysWhenTheBillChangesLater() {
        val rent = store.savePlanned(draft().toRow())
        store.payAlready(rent, date(1, 12))
        store.savePlanned(store.plans().planned.single().copy(amount = 9_000_00))
        assertEquals(8_000_00L, store.snapshot().alreadyPaid().single().amount)
    }

    @Test
    fun itCanBeMadeDueAgainAndThatUndoneToo() {
        val rent = store.savePlanned(draft().toRow())
        val bill = BillDue(rent, date(1, 12).toEpochDay())
        assertNull(store.makeDueAgain(bill))
        store.payAlready(rent, date(1, 12))

        val again = checkNotNull(store.makeDueAgain(bill))
        assertEquals(date(1, 12), dues().first())
        store.takeBack(listOf(again), today)
        assertEquals(date(2, 12), dues().first())
        assertEquals(8_000_00L, store.snapshot().alreadyPaid().single().amount)
    }

    @Test
    fun aNewBillCanStartWithTheDateAfter() {
        val typed = draft()
        assertEquals(listOf(date(1, 12), date(2, 12)), store.snapshot().closestDates(typed))
        assertFalse(typed.closesFirst)
        assertTrue(typed.copy(paidAlready = true).closesFirst)
        // One that is due once would be over before it starts, and one that is saved has the button.
        assertFalse(typed.copy(paidAlready = true, repeat = Repeat.ONCE).closesFirst)
        assertFalse(typed.copy(paidAlready = true, id = 4).closesFirst)

        store.savePlannedPaidAlready(typed.copy(paidAlready = true).toRow())
        assertEquals(listOf(date(2, 12), date(3, 12)), dues())
        assertEquals(date(1, 12), store.snapshot().alreadyPaid().single().date)
    }

    @Test
    fun forABillOfEachPaydayTheClosestPaydayIsClosed() {
        val typed = draft(due = today, repeat = Repeat.PAYDAY)
        assertEquals(listOf(date(1, 15), date(1, 29)), store.snapshot().closestDates(typed))
        store.savePlannedPaidAlready(typed.toRow())
        assertEquals(date(1, 29), dues().first())
        assertEquals(date(1, 15), store.snapshot().alreadyPaid().single().date)
    }

    @Test
    fun forAnInstallmentItIsOnePaymentMade() {
        val phone = store.savePlanned(
            store.snapshot().newInstallment(today).copy(
                name = "Phone",
                amount = "1,500",
                payments = "3",
                paid = "1",
                due = date(1, 10).toEpochDay(),
                accountId = id("Cash"),
                categoryId = id("Shopping"),
            ).toRow(),
        )
        assertEquals(2, dues(date(12, 31)).size)
        store.payAlready(phone, date(1, 10))
        val item = store.plans().planned.single()
        assertEquals(1, store.snapshot().paymentsMade(item))
        assertEquals(listOf(date(2, 10)), dues(date(12, 31)))
        store.payAlready(phone, date(2, 10))
        assertEquals(emptyList<Any>(), dues(date(12, 31)))
    }

    @Test
    fun moneyThatWasReadyForItMovesOnToTheNextDate() {
        val rent = store.savePlanned(draft().toRow())
        val ready = store.setAsideForBill(BillDue(rent, date(1, 12).toEpochDay()), id("Savings"), 2_000_00, today = today)
        assertNotNull(ready)
        store.payAlready(rent, date(1, 12))
        // The money is still in the account: none of it was used.
        assertEquals(2_000_00L, store.snapshot().run { balance(accounts.first { it.name == "Savings" }) })
    }

    @Test
    fun whatIsOwedIsPaidWithAnEntry() {
        val card = store.savePlanned(
            PlannedRow(name = "Card", amount = 500_00, firstDue = date(1, 12).toEpochDay(), repeats = "monthly", accountId = id("Cash"), cardId = id("Visa")),
        )
        assertThrows(IllegalArgumentException::class.java) { store.payAlready(card, date(1, 12)) }
    }
}
