package com.supertaku.gamachan.plan

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Plans
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addPayDate
import com.supertaku.gamachan.data.changeAccount
import com.supertaku.gamachan.data.changePayday
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.deletePlanned
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.removePayDate
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.skipPlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Ledger
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import com.supertaku.gamachan.remind.reminding
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The rules behind the Plan tab: due dates, what is still to pay, the budget and confirming. */
@RunWith(RobolectricTestRunner::class)
class PlanTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Thursday. By default the next payday is Friday the 15th. */
    private val today = LocalDate.of(2027, 1, 7)

    private fun open(schedule: PaySchedule) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 14_000_00, forSpending = true),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 1_500_00, forSpending = false),
            ),
            schedule,
            today,
        )
    }

    @Before
    fun setUp() = open(PaySchedule.DEFAULT)

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun row(name: String) = store.accounts().first { it.name == name }

    private fun account(name: String) = row(name).let { Account(it.id, it.kind) }

    private fun bill(
        name: String,
        amount: Long,
        due: LocalDate,
        repeats: Repeat = Repeat.MONTHLY,
        category: String = "Bills",
    ) = store.savePlanned(
        PlannedRow(
            name = name,
            amount = amount,
            firstDue = due.toEpochDay(),
            repeats = repeats.code,
            accountId = row("Cash").id,
            categoryId = row(category).id,
        ),
    )

    private fun cardPayment(due: LocalDate) = store.savePlanned(
        PlannedRow(
            name = "Visa payment",
            amount = 1_500_00,
            firstDue = due.toEpochDay(),
            repeats = Repeat.MONTHLY.code,
            accountId = row("Cash").id,
            cardId = row("Visa").id,
        ),
    )

    private fun dues(last: LocalDate) = store.snapshot().openDues(last).map { it.item.name to it.date }

    /** Saves the entry that paying this date would make, dated today. */
    private fun pay(id: Long, due: LocalDate): Change? {
        val item = store.plans().planned.first { it.id == id }
        val event = payingDraft(item, today).toEvent(store.accounts())
        return store.confirmPlanned(id, due, today, event, item.name, today)
    }

    private fun salary() = Event.Income(account("Cash"), account("Salary"), 15_000_00)

    private fun datesOf(item: PlannedRow, last: LocalDate): List<LocalDate> =
        Book(emptyList(), emptyList(), Ledger.load(emptyList(), 0), plans = Plans(planned = listOf(item)))
            .openDues(last).map { it.date }

    @Test
    fun aMonthlyBillOnTheLastDayComesBackToItAfterFebruary() {
        val rent = PlannedRow(1, "Rent", 1, date(1, 31).toEpochDay(), Repeat.MONTHLY.code, accountId = 1)

        assertEquals(listOf(date(1, 31), date(2, 28), date(3, 31), date(4, 30)), datesOf(rent, date(4, 30)))
    }

    @Test
    fun itemsRepeatAsTheySay() {
        fun item(repeats: Repeat) = PlannedRow(1, "x", 1, date(1, 10).toEpochDay(), repeats.code, accountId = 1)

        assertEquals(listOf(date(1, 10)), datesOf(item(Repeat.ONCE), date(12, 31)))
        assertEquals(listOf(date(1, 10), date(1, 17), date(1, 24)), datesOf(item(Repeat.WEEKLY), date(1, 24)))
        assertEquals(
            listOf(date(1, 10), LocalDate.of(2028, 1, 10)),
            datesOf(item(Repeat.YEARLY), LocalDate.of(2028, 6, 1)),
        )
        assertEquals(emptyList<LocalDate>(), datesOf(item(Repeat.MONTHLY), date(1, 9)))
    }

    @Test
    fun whatIsPaidOrSkippedLeavesTheListAndARemovedPaymentComesBack() {
        val power = bill("Electricity", 2_000_00, date(1, 10))
        assertEquals(listOf("Electricity" to date(1, 10), "Electricity" to date(2, 10)), dues(date(2, 28)))

        val change = pay(power, date(1, 10))!!
        store.skipPlanned(power, date(2, 10))
        assertEquals(emptyList<Any>(), dues(date(2, 28)))

        store.delete(change.id)
        assertEquals(listOf("Electricity" to date(1, 10)), dues(date(2, 28)))
    }

    @Test
    fun confirmingTwiceSavesOneEntry() {
        val power = bill("Electricity", 2_000_00, date(1, 10))
        val before = store.ledger().transactions.size

        val first = pay(power, date(1, 10))
        val second = pay(power, date(1, 10))

        assertNotNull(first)
        assertNull(second)
        // Paid three days early, it is dated the day it was paid.
        assertEquals(listOf(today), store.ledger().transactions.drop(before).map { it.date })
    }

    @Test
    fun aBillIsNotPaidWithSomethingElse() {
        val power = bill("Electricity", 2_000_00, date(1, 10))
        val card = cardPayment(date(1, 13))
        val cardPaid = Event.CardPayment(account("Cash"), account("Visa"), 1_00)
        val spent = Event.Expense(account("Cash"), account("Bills"), 1_00)
        val before = store.ledger().transactions

        assertThrows(IllegalArgumentException::class.java) {
            store.confirmPlanned(power, date(1, 10), today, cardPaid, "", today)
        }
        assertThrows(IllegalArgumentException::class.java) {
            store.confirmPlanned(card, date(1, 13), today, spent, "", today)
        }
        assertEquals(before, store.ledger().transactions)
    }

    @Test
    fun theListIsSplitAtPaydayAndTheTotalIsTheSumOfIt() {
        bill("Electricity", 5_000_00, date(1, 10))
        bill("Padala", 2_000_00, date(1, 12), category = "Family")
        cardPayment(date(1, 13))
        bill("Internet", 1_699_00, date(1, 20))
        bill("Insurance", 3_000_00, date(3, 1), repeats = Repeat.YEARLY)

        val upcoming = store.snapshot().upcoming(today)

        assertEquals(date(1, 15), upcoming.payday?.date)
        assertEquals(listOf("Electricity", "Padala", "Visa payment"), upcoming.before.map { it.item.name })
        assertEquals(8_500_00L, upcoming.beforeTotal)
        assertEquals(listOf("Internet"), upcoming.after.map { it.item.name })
        assertEquals(1_699_00L, upcoming.afterTotal)
        assertEquals(listOf("Insurance"), upcoming.later.map { it.item.name })
        assertEquals(emptyList<Any>(), upcoming.late)
    }

    @Test
    fun anOverdueBillStaysBeforePayday() {
        bill("Water", 500_00, date(1, 2), repeats = Repeat.ONCE)

        assertEquals(listOf(date(1, 2)), store.snapshot().upcoming(today).before.map { it.date })
    }

    @Test
    fun theBudgetGivesTheEnginesSafeToSpend() {
        bill("Electricity", 5_000_00, date(1, 10))
        bill("Padala", 2_000_00, date(1, 12), category = "Family")
        cardPayment(date(1, 13))
        val book = store.snapshot()

        // 14,000 less 5,000, 2,000, the card's 1,500 and the 500 cushion, over the 8 days to payday.
        assertEquals(
            SafeToSpend.Enough(5_000_00, 625_00, 8, date(1, 15)),
            book.ledger.safeToSpend(book.budget(today), today),
        )
    }

    @Test
    fun payingABillLeavesSafeToSpendAsItWas() {
        val power = bill("Electricity", 5_000_00, date(1, 10))
        fun safe() = store.snapshot().let { it.ledger.safeToSpend(it.budget(today), today) }
        val before = safe()

        pay(power, date(1, 10))

        assertEquals(before, safe())
    }

    @Test
    fun aPaydayIsConfirmedOnceAndThenIsNoLongerTheNextOne() {
        val first = store.confirmPayday(date(1, 15), today, salary(), "Sweldo", today)
        val second = store.confirmPayday(date(1, 15), today, salary(), "Sweldo", today)

        assertNotNull(first)
        assertNull(second)
        // The 31st is a Sunday.
        assertEquals(date(1, 29), store.snapshot().upcoming(today).payday?.date)
        assertEquals(15_000_00L, store.snapshot().lastPay())
    }

    @Test
    fun aPaydayIsOnlyConfirmedWithMoneyReceived() {
        val spent = Event.Expense(account("Cash"), account("Bills"), 1_00)

        assertThrows(IllegalArgumentException::class.java) {
            store.confirmPayday(date(1, 15), today, spent, "", today)
        }
    }

    @Test
    fun takingBackAConfirmedPaydayLeavesItWaiting() {
        val change = store.confirmPayday(date(1, 15), today, salary(), "", today)!!

        store.takeBack(listOf(change), today)

        val book = store.snapshot()
        assertEquals(date(1, 15), book.upcoming(today).payday?.date)
        assertEquals(emptyList<Long>(), book.plans.paydays.mapNotNull { it.transactionId })
    }

    @Test
    fun aPaydayThatPassedUnconfirmedIsLate() {
        assertEquals(listOf(date(1, 15)), store.snapshot().latePaydays(date(1, 18)).map { it.date })
        // One from before the records started is not asked about.
        assertEquals(emptyList<Any>(), store.snapshot().latePaydays(today))
    }

    @Test
    fun aMovedPaydayCanBePutBack() {
        store.changePayday(date(1, 15), date(1, 8))
        assertEquals(date(1, 8), store.snapshot().upcoming(today).payday?.date)

        store.changePayday(date(1, 15), null)

        assertEquals(date(1, 15), store.snapshot().upcoming(today).payday?.date)
        assertEquals(emptyList<Any>(), store.plans().paydays)
    }

    @Test
    fun onlyIrregularPayHasDatesOfItsOwn() {
        assertThrows(IllegalArgumentException::class.java) { store.addPayDate(date(1, 20)) }
    }

    @Test
    fun irregularPayDatesAreAddedAndRemoved() {
        database.close()
        open(PaySchedule.Irregular(emptySet()))
        assertNull(store.snapshot().upcoming(today).payday)

        store.addPayDate(date(1, 20))
        assertEquals(date(1, 20), store.snapshot().upcoming(today).payday?.date)

        store.removePayDate(date(1, 20))
        assertNull(store.snapshot().upcoming(today).payday)
    }

    @Test
    fun aNewFirstDateForgetsTheSkipsFromThenOn() {
        val power = bill("Electricity", 2_000_00, date(1, 10))
        store.skipPlanned(power, date(2, 10))
        val item = store.plans().planned.single()

        store.savePlanned(item.copy(firstDue = date(2, 10).toEpochDay()))

        assertEquals(listOf("Electricity" to date(2, 10)), dues(date(2, 28)))
    }

    @Test
    fun deletingAnItemKeepsThePaymentsMade() {
        val power = bill("Electricity", 2_000_00, date(1, 10))
        val change = pay(power, date(1, 10))!!

        store.deletePlanned(power)

        assertEquals(emptyList<Any>(), dues(date(12, 31)))
        assertEquals(change.id, store.plans().settled.single().transactionId)
    }

    @Test
    fun anItemNeedsANameAndWhatPayingItNeeds() {
        assertThrows(IllegalArgumentException::class.java) { bill("  ", 1_00, date(1, 10)) }
        assertThrows(IllegalArgumentException::class.java) { bill("Water", 0, date(1, 10)) }
        assertThrows(IllegalArgumentException::class.java) {
            // No category.
            store.savePlanned(PlannedRow(0, "Water", 1, 0, Repeat.ONCE.code, accountId = row("Cash").id))
        }
        assertEquals(emptyList<Any>(), store.plans().planned)
    }

    @Test
    fun anItemOpenedAndSavedAsItIsKeepsItsFirstDate() {
        val power = bill("Electricity", 2_000_00, date(1, 10))
        pay(power, date(1, 10))
        val item = store.plans().planned.single()

        val draft = item.toPlannedDraft(date(2, 10))

        assertEquals(item, draft.toRow())
        assertEquals(date(2, 12).toEpochDay(), draft.copy(due = date(2, 12).toEpochDay()).toRow().firstDue)
    }

    @Test
    fun changingHowOftenABillRepeatsMakesNoOverdueOnes() {
        val power = bill("Electricity", 2_000_00, date(1, 10))
        pay(power, date(1, 10))

        val draft = store.plans().planned.single().toPlannedDraft(date(2, 10))
        store.savePlanned(draft.copy(repeat = Repeat.WEEKLY).toRow())

        assertEquals(listOf("Electricity" to date(2, 10), "Electricity" to date(2, 17)), dues(date(2, 20)))
    }

    @Test
    fun aBillEveryPaydayFollowsThePaydayEvenWhenItMoves() {
        val padala = bill("Padala", 2_000_00, today, repeats = Repeat.PAYDAY, category = "Family")
        // The 31st is a Sunday, so that payday is Friday the 29th.
        assertEquals(listOf("Padala" to date(1, 15), "Padala" to date(1, 29)), dues(date(1, 31)))

        store.changePayday(date(1, 15), date(1, 18))
        assertEquals(date(1, 18), dues(date(1, 31)).first().second)

        // Paid under the payday's own date, it is still paid once the payday is moved back.
        val due = store.snapshot().openDues(date(1, 31)).first()
        assertEquals(date(1, 15), due.key)
        pay(padala, due.key)
        store.changePayday(date(1, 15), null)
        assertEquals(listOf("Padala" to date(1, 29)), dues(date(1, 31)))
    }

    @Test
    fun anotherPayScheduleMakesNoOverduePaydayBills() {
        bill("Padala", 2_000_00, today, repeats = Repeat.PAYDAY)
        store.changeSchedule(PaySchedule.Monthly(setOf(10, 25)), date(1, 20))

        assertEquals(listOf("Padala" to date(1, 25)), dues(date(1, 31)))
    }

    @Test
    fun aBillWithALastPaymentStopsAfterIt() {
        val course = bill("Course", 1_000_00, date(1, 10))
        val item = store.plans().planned.single()
        store.savePlanned(item.copy(payments = 3))
        assertEquals(listOf(date(1, 10), date(2, 10), date(3, 10)), dues(date(12, 31)).map { it.second })

        pay(course, date(1, 10))
        assertEquals(1, store.snapshot().paymentsMade(item))
        assertEquals(listOf(date(2, 10), date(3, 10)), dues(date(12, 31)).map { it.second })

        // Another date for the next one, and there are still two to go.
        store.savePlanned(item.copy(payments = 3, firstDue = date(2, 20).toEpochDay()))
        assertEquals(listOf(date(2, 20), date(3, 20)), dues(date(12, 31)).map { it.second })
    }

    @Test
    fun howManyPaymentsHasToBeTypedOnlyWhenABillStops() {
        val draft = newPlanned(store.accounts(), today).copy(name = "Course", amount = "100")

        assertNull(draft.toRow().payments)
        assertEquals(12, draft.copy(limited = true, payments = "12").toRow().payments)
        assertNull(draft.copy(limited = true, payments = "12", repeat = Repeat.ONCE).toRow().payments)
        assertThrows(IllegalArgumentException::class.java) { draft.copy(limited = true).toRow() }
        assertThrows(IllegalArgumentException::class.java) { draft.copy(limited = true, payments = "0").toRow() }
    }

    @Test
    fun whatAfterPaydayAlreadyHoldsBackIsSaid() {
        store.changeAccount(row("Visa").id, "Visa", forSpending = false, dueDay = 20)

        val upcoming = store.snapshot().upcoming(today)

        assertEquals(listOf("Visa"), upcoming.after.map { it.item.name })
        assertEquals(1_500_00L, upcoming.afterTotal)
        assertEquals(1_500_00L, upcoming.heldAlready)
    }

    @Test
    fun aTypedLineOffersTheBillItNames() {
        bill("Electricity", 2_000_00, date(1, 10))
        bill("Internet", 1_699_00, date(1, 20))
        cardPayment(date(1, 13))
        val book = store.snapshot()

        fun offered(line: String) = readLog(line, book.accounts, book.entries, today).cards.single()
            .let { card -> book.offers(card.draft, today).map { it.name to it.date } }

        assertEquals(listOf("Electricity" to date(1, 10)), offered("bayad kuryente 500"))
        assertEquals(listOf("Visa payment" to date(1, 13)), offered("paid Visa 1500 from Cash"))
        assertEquals(emptyList<Any>(), offered("kape 80"))
    }

    @Test
    fun aSalaryOffersThePaydayAndNothingElseDoes() {
        val book = store.snapshot()
        val payday = date(1, 14)

        fun offered(line: String) = readLog(line, book.accounts, book.entries, payday).cards.single()
            .let { card -> book.offers(card.draft, payday).map { it.confirms } }

        assertEquals(listOf(Confirms.Pay(date(1, 15).toEpochDay())), offered("sweldo 15000"))
        assertEquals(emptyList<Any>(), offered("kape 80"))
    }

    @Test
    fun aCardThatConfirmsABillSavesTheEntryAndMarksItPaid() {
        bill("Electricity", 2_000_00, date(1, 10))
        val book = store.snapshot()
        val typed = readLog("bayad kuryente 500 Cash", book.accounts, book.entries, today).cards.single()
        val card = typed.copy(
            draft = typed.draft.copy(categoryId = row("Bills").id),
            confirms = book.offers(typed.draft, today).single().confirms,
        )

        val saved = listOf(card).save(store, today)

        assertEquals(500_00L, (store.entry(saved.single().id).transaction.event as Event.Expense).amount)
        assertEquals(listOf("Electricity" to date(2, 10)), dues(date(2, 28)))
        // The same date cannot be paid again.
        assertThrows(IllegalArgumentException::class.java) { listOf(card).save(store, today) }
    }

    @Test
    fun onlyWhatIsStillOpenIsReminded() {
        val power = bill("Electricity", 2_000_00, date(1, 10), repeats = Repeat.ONCE)
        fun named() = store.snapshot().reminding(today).filter { !it.pay }.map { it.name }
        assertEquals(listOf("Electricity"), named())

        pay(power, date(1, 10))

        assertEquals(emptyList<String>(), named())
    }
}
