package com.supertaku.gamachan.plan

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.calendar.PayState
import com.supertaku.gamachan.calendar.calendarMonth
import com.supertaku.gamachan.calendar.guess
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeAccount
import com.supertaku.gamachan.data.changeCushion
import com.supertaku.gamachan.data.changeUsualPay
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.deletePlanned
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.freeBillMoney
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.setAsideForBill
import com.supertaku.gamachan.data.setBillAmount
import com.supertaku.gamachan.data.skipPlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.engine.safeToSpendParts
import com.supertaku.gamachan.remind.Kept
import com.supertaku.gamachan.remind.reminding
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Money set aside for bills, and how it and the paydays show in the calendar. */
@RunWith(RobolectricTestRunner::class)
class BillMoneyTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Thursday. The next paydays are Friday the 15th and Friday the 29th. */
    private val today = date(1, 7)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 20_000_00, forSpending = true),
                NewAccount("Savings", AccountKind.BANK, 5_000_00, forSpending = false),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 0, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today,
        )
        store.changeCushion(0)
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    @Test
    fun anEstimateGivesWayToWhatTheBillSaysForThatDateOnly() {
        val cash = store.accounts().first { it.name == "Cash" }.id
        val bills = store.accounts().first { it.name == "Bills" }.id
        val id = store.savePlanned(
            PlannedRow(
                name = "Electricity",
                amount = 2_500_00,
                firstDue = date(1, 12).toEpochDay(),
                repeats = "monthly",
                accountId = cash,
                categoryId = bills,
                estimated = true,
            ),
        )
        fun safe() = (store.snapshot().let { it.ledger.safeToSpend(it.budget(today), today) } as SafeToSpend.Enough).amount
        fun dues() = store.snapshot().openDues(date(2, 28)).map { it.item.amount to it.item.estimated }
        assertEquals(17_500_00L, safe())

        val change = store.setBillAmount(BillDue(id, date(1, 12).toEpochDay()), 3_100_00)
        assertEquals(16_900_00L, safe())
        assertEquals(listOf(3_100_00L to false, 2_500_00L to true), dues())
        assertEquals(3_100_00L, store.snapshot().bills(today).single().aside.needed)

        // Changing the bill keeps what the last one said.
        val saved = store.snapshot().plans.planned.single()
        store.savePlanned(saved.toPlannedDraft(date(1, 12)).copy(name = "Meralco").toRow())
        assertEquals(3_100_00L, dues().first().first)

        store.takeBack(listOf(change))
        assertEquals(17_500_00L, safe())
    }

    private fun row(name: String) = store.accounts().first { it.name == name }

    private fun account(name: String) = row(name).let { Account(it.id, it.kind) }

    private fun bill(due: LocalDate, from: String = "Cash", amount: Long = 8_000_00): BillDue {
        val id = store.savePlanned(
            PlannedRow(
                name = "Rent",
                amount = amount,
                firstDue = due.toEpochDay(),
                repeats = Repeat.MONTHLY.code,
                accountId = row(from).id,
                categoryId = row("Bills").id,
            ),
        )
        return BillDue(id, due.toEpochDay())
    }

    private fun safe(on: LocalDate = today) =
        store.snapshot().let { checkNotNull(it.ledger.safeToSpendParts(it.budget(on), on)).left }

    private fun pay(bill: BillDue) = store.confirmPlanned(
        bill.plannedId,
        LocalDate.ofEpochDay(bill.due),
        today,
        Event.Expense(account("Cash"), account("Bills"), 8_000_00),
        "Rent",
        today,
    )

    @Test
    fun aBillDueBeforePaydayIsNeverTakenOffTwice() {
        val rent = bill(date(1, 12))
        assertEquals(12_000_00L, safe())

        store.setAsideForBill(rent, row("Cash").id, 5_000_00, today = today)
        assertEquals(12_000_00L, safe())
        store.setAsideForBill(rent, row("Cash").id, 3_000_00, today = today)
        assertEquals(12_000_00L, safe())
        pay(rent)
        assertEquals(12_000_00L, safe())
    }

    @Test
    fun moneyForALaterBillIsHeldFromTheDayItIsSetAside() {
        val rent = bill(date(1, 20))
        assertEquals(20_000_00L, safe())

        val aside = store.setAsideForBill(rent, row("Cash").id, 8_000_00, today = today)
        assertEquals(12_000_00L, safe())
        store.takeBack(listOf(aside))
        assertEquals(20_000_00L, safe())
    }

    @Test
    fun aBillWithItsMoneyInSavingsIsNotTakenOffTheMoneyForSpending() {
        val rent = bill(date(1, 12))
        store.setAsideForBill(rent, row("Savings").id, 5_000_00, today = today)

        // Only what is still missing has to come from cash.
        assertEquals(17_000_00L, safe())
    }

    @Test
    fun movingItThereIsOneStepAndOneUndo() {
        val rent = bill(date(1, 12))
        val moved = store.setAsideForBill(rent, row("Savings").id, 8_000_00, from = row("Cash").id, today = today)
        assertEquals(13_000_00L, store.ledger().balance(account("Savings")))
        assertEquals(12_000_00L, safe())

        store.takeBack(listOf(moved))
        assertEquals(5_000_00L, store.ledger().balance(account("Savings")))
        assertEquals(emptyList<Any>(), store.plans().billMoney)
        assertEquals(12_000_00L, safe())
    }

    @Test
    fun theSheetSaysWhatSafeToSpendWillBe() {
        val rent = bill(date(1, 20))
        val book = store.snapshot()
        val draft = book.billMoneyDraft(book.openDues(date(1, 25)).single())
        assertEquals(BillMoneyDraft(rent, "8,000.00", row("Cash").id), draft)

        val before = book.safeAfter(draft, today)
        draft.save(store, today)
        val after = safe()
        assertEquals(after, (before as SafeToSpend.Enough).amount)
    }

    @Test
    fun noMoreIsSetAsideThanTheBillNeeds() {
        val rent = bill(date(1, 12))
        store.setAsideForBill(rent, row("Cash").id, 6_000_00, today = today)
        val refused = assertThrows(IllegalArgumentException::class.java) {
            store.setAsideForBill(rent, row("Cash").id, 3_000_00, from = row("Savings").id, today = today)
        }
        assertEquals("Only ₱2,000 is still needed for Rent.", refused.message)
        // The transfer was not left behind either.
        assertEquals(5_000_00L, store.ledger().balance(account("Savings")))
    }

    @Test
    fun aPaidBillLetsGoOfItsMoneyAndTakingItBackHoldsItAgain() {
        val rent = bill(date(1, 12))
        store.setAsideForBill(rent, row("Cash").id, 8_000_00, today = today)
        val paid = checkNotNull(pay(rent))
        assertEquals(emptyMap<Any, Any>(), store.snapshot().billMoney())
        val settled = store.snapshot().settled().values.single() as Settled.Bill
        assertEquals("Rent" to 8_000_00L, settled.name to settled.amount)

        // It was not paid after all.
        val removed = store.delete(paid.id)
        val aside = store.snapshot().setAsideFor(rent).aside(8_000_00)
        assertTrue(aside.full)
        assertEquals(date(1, 12), store.snapshot().openDues(date(1, 31)).first().date)
        store.takeBack(listOf(removed))
        assertEquals(emptyMap<Any, Any>(), store.snapshot().billMoney())
        assertEquals(1, store.snapshot().settled().size)
    }

    @Test
    fun skippingAndDeletingABillFreeItsMoneyUntilUndone() {
        val rent = bill(date(1, 20))
        store.setAsideForBill(rent, row("Cash").id, 8_000_00, today = today)
        val skipped = checkNotNull(store.skipPlanned(rent.plannedId, date(1, 20)))
        assertEquals(20_000_00L, safe())
        store.takeBack(listOf(skipped))
        assertEquals(12_000_00L, safe())

        val deleted = store.deletePlanned(rent.plannedId)
        assertEquals(20_000_00L, safe())
        store.takeBack(listOf(deleted))
        assertEquals(12_000_00L, safe())

        val freed = store.freeBillMoney(rent)
        assertEquals(20_000_00L, safe())
        store.takeBack(listOf(freed))
        assertEquals(12_000_00L, safe())
    }

    @Test
    fun payOffersTheBillsBeforeTheNextOneAndTakingItBackFreesThem() {
        val rent = bill(date(1, 20))
        val book = store.snapshot()
        // A bill after the payday that follows can wait for that one.
        bill(date(1, 30), amount = 1_000_00)
        assertEquals(listOf(rent), store.snapshot().billShares(date(1, 15), today).map { it.due.bill })
        assertEquals(mapOf(rent to "8,000.00"), book.payShares(null, date(1, 15), today).bills)
        assertEquals(mapOf(rent to "3,000.00"), book.payShares(3_000_00, date(1, 15), today).bills)

        val income = Event.Income(account("Cash"), account("Salary"), 15_000_00)
        val pay = checkNotNull(store.confirmPayday(date(1, 15), today, income, "", today, bills = mapOf(rent to 8_000_00L)))
        assertEquals(27_000_00L, safe())
        assertEquals(emptyList<Any>(), store.snapshot().billShares(date(1, 15), today).filter { it.due.bill == rent })

        store.delete(pay.id)
        assertEquals(20_000_00L, safe())
        assertEquals(emptyList<Any>(), store.plans().billMoney)
    }

    @Test
    fun aCardPaysItsBillsItself() {
        bill(date(1, 12), from = "Visa")
        val book = store.snapshot()
        assertEquals(emptyList<Any>(), book.billShares(date(1, 15), today))
        assertEquals(Kept.NOT_ASKED, book.reminding(today).first { !it.pay }.kept)
    }

    @Test
    fun remindersSayWhereTheMoneyIsAndPaydayNamesWhatIsMissing() {
        val rent = bill(date(1, 20))
        fun reminding(name: String) = store.snapshot().reminding(today).first { it.name == name }
        assertEquals(Kept.NOT_READY to "Cash", reminding("Rent").let { it.kept to it.places })
        assertEquals("Rent", store.snapshot().reminding(today).first { it.pay }.name)

        store.setAsideForBill(rent, row("Savings").id, 1_000_00, today = today)
        assertEquals(Kept.NOT_READY to "Cash", reminding("Rent").let { it.kept to it.places })
        store.setAsideForBill(rent, row("Cash").id, 7_000_00, today = today)
        assertEquals(Kept.READY to "Savings and Cash", reminding("Rent").let { it.kept to it.places })
        assertEquals("", store.snapshot().reminding(today).first { it.pay }.name)
    }

    @Test
    fun anInstallmentWithoutACardIsKeptApartLikeABill() {
        val draft = store.snapshot().newInstallment(today).copy(
            name = "Phone",
            amount = "1,500",
            payments = "12",
            paid = "4",
            due = date(1, 10).toEpochDay(),
            accountId = row("Cash").id,
            categoryId = row("Shopping").id,
        )
        store.savePlanned(draft.toRow())
        assertEquals(18_500_00L, safe())
        val item = store.plans().planned.single()
        assertEquals(Triple(true, 4, 8), Triple(item.installment, item.paidBefore, item.payments))
        // Listed with the loans and not twice.
        assertEquals(emptyList<Any>(), store.snapshot().bills(today))
        assertEquals(8, store.snapshot().openDues(date(12, 31).plusYears(2)).size)
    }

    @Test
    fun anInstallmentOfEachPaydayIsOnThePaydaySheet() {
        val draft = store.snapshot().newInstallment(today).copy(
            name = "Phone",
            amount = "1,500",
            payments = "12",
            repeat = Repeat.PAYDAY,
            due = today.toEpochDay(),
            accountId = row("Cash").id,
            categoryId = row("Shopping").id,
        )
        store.savePlanned(draft.toRow())
        val payday = date(1, 15)
        // Only the one of this payday, not that of the next.
        val share = store.snapshot().billShares(payday, payday).single()
        assertEquals(Triple("Phone", payday, 1_500_00L), Triple(share.due.item.name, share.due.date, share.missing))
        assertEquals(listOf("1,500.00"), store.snapshot().payShares(20_000_00, payday, payday).bills.values.toList())
    }

    @Test
    fun whatIsDueOnACardIsShownWithThePayButNotAskedFor() {
        val visa = row("Visa")
        val shop = row("Shopping")
        store.changeAccount(visa.id, "Visa", false, 20)
        store.add(
            today,
            Event.InstallmentPurchase(Account(visa.id, visa.kind), Account(shop.id, shop.kind), 6_000_00, 6),
            today = today,
        )
        val book = store.snapshot()
        assertEquals(emptyList<Any>(), book.billShares(date(1, 15), today))
        assertEquals(listOf(Triple("Visa", date(1, 20), 1_000_00L)), book.keptShares(date(1, 15), today).map { Triple(it.item.name, it.date, it.item.amount) })
    }

    @Test
    fun aMonthToComeSaysWhatItShouldLeave() {
        bill(date(1, 20))
        val february = YearMonth.of(2027, 2)
        fun month() = store.snapshot().calendarMonth(february, today)
        assertNull(month().guess().left)

        store.changeUsualPay(15_000_50)
        val shown = month()
        assertEquals(listOf(PayState.EXPECTED, PayState.EXPECTED), shown.pays.map { it.state })
        assertEquals(30_001_00L, shown.guess().pay)
        // In whole pesos, as it is a guess.
        assertEquals(22_001_00L, shown.guess().left)
        assertEquals(listOf(Mark.BILL), shown.days.getValue(date(2, 20)).ahead.map { it.mark })
        // Expected pay is never money the owner has.
        assertEquals(20_000_00L, safe())
    }

    @Test
    fun whatWasPaidStaysOnItsDayInTheCalendar() {
        val rent = bill(date(1, 12))
        pay(rent)
        val january = store.snapshot().calendarMonth(YearMonth.of(2027, 1), today)

        assertEquals(listOf(Mark.BILL), january.days.getValue(today).paid)
        assertEquals(8_000_00L, january.days.getValue(today).spent)
        assertEquals(emptyList<Any>(), january.ahead)
        assertEquals(1, january.settled.size)
    }
}
