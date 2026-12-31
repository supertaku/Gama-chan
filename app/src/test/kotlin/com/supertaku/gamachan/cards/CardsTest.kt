package com.supertaku.gamachan.cards

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeAccount
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.skipPlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.SharesLeft
import com.supertaku.gamachan.engine.safeToSpend
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.plan.Repeat
import com.supertaku.gamachan.plan.budget
import com.supertaku.gamachan.plan.cardDraft
import com.supertaku.gamachan.plan.dueDays
import com.supertaku.gamachan.plan.nextCardDue
import com.supertaku.gamachan.plan.upcoming
import com.supertaku.gamachan.remind.reminding
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Installments on a card, what is due on it, and its payment showing by itself. */
@RunWith(RobolectricTestRunner::class)
class CardsTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Thursday. The next payday is Friday the 15th, and the card is due on the 10th. */
    private val today = date(1, 7)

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
                NewAccount("Visa", AccountKind.CREDIT_CARD, 5_000_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today,
        )
        dueOn(10)
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun row(name: String) = store.accounts().first { it.name == name }

    private fun dueOn(day: Int) = store.changeAccount(row("Visa").id, "Visa", forSpending = false, dueDay = day)

    private fun running(amount: String, lower: Boolean) = EntryDraft(
        date = today.toEpochDay(),
        type = EntryType.RUNNING,
        amount = amount,
        accountId = row("Visa").id,
        categoryId = row("Shopping").id,
        months = "3",
        firstMonth = "2027-01",
        lowerOpening = lower,
    )

    private fun payVisa(amount: String) = EntryDraft(
        date = today.toEpochDay(),
        type = EntryType.TRANSFER,
        amount = amount,
        accountId = row("Cash").id,
        toId = row("Visa").id,
    ).save(store, today)

    private fun opening() = store.ledger().openingOf(row("Visa").id)?.let { (it.event as Event.OpeningBalance).amount }

    private fun owed() = store.snapshot().let { -it.balance(row("Visa")) }

    private fun safe(on: LocalDate = today) = store.snapshot().let { it.ledger.safeToSpend(it.budget(on), on) }

    private fun cardRows(on: LocalDate = today) = store.snapshot().upcoming(on).let { upcoming ->
        (upcoming.before + upcoming.after + upcoming.later).map { Triple(it.item.name, it.date, it.item.amount) }
    }

    @Test
    fun everyInstallmentIsListedWithHowFarAlongItIs() {
        running("900", lower = true).save(store, today)

        val row = store.snapshot().allInstallments(today).single()
        assertEquals("Visa", row.card.name)
        assertEquals(300_00L, row.share)
        assertEquals(3, row.count)
        assertEquals(date(1, 10), row.next)

        val book = store.snapshot()
        val bill = book.nextCardDue(row.card.id, today)!!
        val parts = book.billParts(row.card, bill.item.amount, bill.date, today)
        assertEquals(bill.item.amount, parts.sumOf { it.amount })
        assertEquals(300_00L, parts.first { it.entry != null }.amount)

        // In the calendar each month has its own share only.
        val bills = book.cardBillsUntil(today, date(3, 31))
        assertEquals(listOf(date(1, 10), date(2, 10), date(3, 10)), bills.map { it.date })
        assertEquals(listOf(300_00L, 300_00L), bills.drop(1).map { it.amount })
        assertEquals(1, book.dueDays(YearMonth.of(2027, 2), today).days.size)
    }

    @Test
    fun anInstallmentPaidBeforeItsDayMovesOnAtOnce() {
        val visa = row("Visa").let { Account(it.id, it.kind) }
        val cash = row("Cash").let { Account(it.id, it.kind) }
        running("900", lower = true).save(store, today)
        val bill = store.snapshot().nextCardDue(visa.id, today)!!
        store.add(today, Event.CardPayment(cash, visa, bill.item.amount), today = today)

        val state = store.snapshot().allInstallments(today).single()
        assertEquals(1, state.paid)
        assertEquals(date(2, 10), state.next)
        // Its card has nothing to pay this month, and says when it does.
        assertEquals(date(2, 10), store.snapshot().nextCardDue(visa.id, today)?.date)
        assertEquals(600_00L, state.left.amount)

        // With all of it paid, nothing is left to list.
        store.add(today, Event.CardPayment(cash, visa, 600_00), today = today)
        assertEquals(emptyList<Any>(), store.snapshot().allInstallments(today))
    }

    @Test
    fun aRunningInstallmentLowersTheOpeningBalanceOnlyWhenChosen() {
        running("900", lower = false).save(store, today)

        assertEquals(5_000_00L, opening())
        assertEquals(5_900_00L, owed())
    }

    @Test
    fun loweredInTheSameSaveItIsNotCountedTwiceAndUndoTakesBothBack() {
        val before = store.snapshot().entries

        val changes = running("900", lower = true).save(store, today)

        assertEquals(4_100_00L, opening())
        assertEquals(5_000_00L, owed())
        store.takeBack(changes, today)
        assertEquals(before, store.snapshot().entries)
    }

    @Test
    fun anOpeningBalanceLoweredToNothingIsRemovedAndUndoPutsItBack() {
        val before = store.snapshot().entries

        val changes = running("5,000", lower = true).save(store, today)

        assertEquals(null, opening())
        assertEquals(5_000_00L, owed())
        store.takeBack(changes, today)
        assertEquals(before, store.snapshot().entries)
    }

    @Test
    fun theOpeningBalanceNeverGoesBelowZeroAndARefusalSavesNothing() {
        val before = store.snapshot().entries

        assertThrows(IllegalArgumentException::class.java) { running("5,001", lower = true).save(store, today) }

        assertEquals(before, store.snapshot().entries)
    }

    @Test
    fun anInstallmentIsMarkedAsEndedOnADayUpToToday() {
        val id = running("900", lower = false).save(store, today).single().id
        val draft = running("900", lower = false).copy(id = id)

        assertThrows(IllegalArgumentException::class.java) {
            draft.copy(endedOn = today.toEpochDay() + 1).save(store, today)
        }
        draft.copy(endedOn = today.toEpochDay()).save(store, today)

        assertEquals(today, (store.entry(id).transaction.event as Event.RunningInstallment).endedOn)
        assertEquals(5_900_00L, store.snapshot().cardSum(row("Visa"), today).due)
        assertEquals(emptyList<Any>(), store.snapshot().installments(row("Visa"), today))
    }

    @Test
    fun theAmountDueIsSaidApartFromAllThatIsOwed() {
        running("900", lower = false).save(store, today)

        val book = store.snapshot()

        // The opening balance and January's share.
        assertEquals(CardSum(due = 5_300_00, owed = 5_900_00), book.cardSum(row("Visa"), today))
        val installment = book.installments(row("Visa"), today).single()
        assertEquals(300_00L, installment.share)
        assertEquals(SharesLeft(3, 900_00), installment.left)
    }

    @Test
    fun aCardWithSomethingDueShowsByItselfAndLeavesSafeToSpendAlone() {
        val upcoming = store.snapshot().upcoming(today)

        val due = upcoming.before.single()
        assertEquals(true, due.auto)
        assertEquals(Triple("Visa", date(1, 10), 5_000_00L), cardRows().single())
        assertEquals(5_000_00L, upcoming.beforeTotal)
        // 14,000 less the card's 5,000, once, and the 500 cushion.
        assertEquals(emptyList<Any>(), store.snapshot().budget(today).commitments)
        assertEquals(SafeToSpend.Enough(8_500_00, 1_062_50, 8, date(1, 15)), safe())
    }

    @Test
    fun aCardDueOnThe31stShowsOnTheLastDayOfFebruary() {
        dueOn(31)

        assertEquals(date(2, 28), cardRows(date(2, 3)).single().second)
    }

    @Test
    fun aCardWithoutADueDayOrWithNothingDueDoesNotShow() {
        store.changeAccount(row("Visa").id, "Visa", forSpending = false, dueDay = null)
        assertEquals(emptyList<Any>(), cardRows())

        dueOn(10)
        payVisa("5,000")

        assertEquals(emptyList<Any>(), cardRows())
        assertEquals(emptyList<Any>(), store.snapshot().cardReminders(today))
    }

    @Test
    fun aCardPaymentAddedByHandTakesItsPlace() {
        val id = store.savePlanned(
            PlannedRow(
                name = "Visa payment",
                amount = 1_000_00,
                firstDue = date(1, 13).toEpochDay(),
                repeats = Repeat.ONCE.code,
                accountId = row("Cash").id,
                cardId = row("Visa").id,
            ),
        )

        assertEquals(listOf("Visa payment"), cardRows().map { it.first })
        assertEquals(listOf("Visa payment"), store.snapshot().reminding(today).filter { !it.pay }.map { it.name })

        // Once that one is dealt with, the card shows by itself again.
        store.skipPlanned(id, date(1, 13))
        assertEquals(listOf("Visa"), cardRows().map { it.first })
    }

    @Test
    fun aCardIsRemindedOfOnItsDueDateAndTheDayAfter() {
        fun dates(on: LocalDate) = store.snapshot().reminding(on).filter { !it.pay }.map { it.name to it.due }

        assertEquals(listOf("Visa" to date(1, 10), "Visa" to date(2, 10)), dates(today))
        // The day after, it still says that it was due.
        assertEquals(listOf("Visa" to date(1, 10), "Visa" to date(2, 10)), dates(date(1, 11)))
        assertEquals(listOf("Visa" to date(2, 10), "Visa" to date(3, 10)), dates(date(1, 12)))
    }

    @Test
    fun aPurchaseTheDayAfterTheDueDateWasNotDueYesterday() {
        payVisa("5,000")
        val dayAfter = date(1, 11)
        EntryDraft(
            date = dayAfter.toEpochDay(),
            amount = "100",
            accountId = row("Visa").id,
            categoryId = row("Shopping").id,
        ).save(store, dayAfter)

        val dates = store.snapshot().reminding(dayAfter).filter { !it.pay }.map { it.due }

        assertEquals(listOf(date(2, 10), date(3, 10)), dates)
    }

    @Test
    fun tappingTheCardFillsInItsPaymentWhichThenMakesItGo() {
        val book = store.snapshot()

        val draft = book.cardDraft(book.upcoming(today).before.single(), today)

        assertEquals(EntryType.TRANSFER, draft.type)
        assertEquals("5,000.00", draft.amount)
        assertEquals(row("Cash").id, draft.accountId)
        assertEquals(row("Visa").id, draft.toId)
        draft.save(store, today)
        assertEquals(emptyList<Any>(), cardRows())
        assertEquals(0L, owed())
    }
}
