package com.supertaku.gamachan.count

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeCushion
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.count
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.countedAlready
import com.supertaku.gamachan.entry.shortage
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.areClear
import com.supertaku.gamachan.plan.Confirms
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Spending more than is safe to spend: 1,000 in cash, less 300 on the card and a cushion of 200, leaves 500. */
@RunWith(RobolectricTestRunner::class)
class OverspendingTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val today = LocalDate.of(2027, 1, 7)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true),
                NewAccount("Savings", AccountKind.BANK, 5_000_00, forSpending = false),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 300_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today.minusDays(6),
        )
        store.changeCushion(200_00)
    }

    @After
    fun close() = database.close()

    private fun id(name: String) = store.accounts().first { it.name == name }.id

    private fun balance(name: String) = store.snapshot().run { balance(accounts.first { it.name == name }) }

    private fun entries() = store.snapshot().entries.size

    private fun draft(amount: String, from: String = "Cash") = EntryDraft(
        date = today.toEpochDay(),
        amount = amount,
        accountId = id(from),
        categoryId = id("Food"),
        note = "party",
    )

    private fun over(vararg drafts: EntryDraft) = store.snapshot().overspent(drafts.map { LogCard(it) }, today)

    private fun ask(form: Form) =
        form.askBalance(assertThrows(BalanceFirst::class.java) { form.saveChecked(store, today) }.overspent)

    private fun Form.Overspending.typed(vararg amounts: String) =
        copy(counts = counts.zip(amounts) { count, amount -> count.copy(typed = amount) })

    @Test
    fun whatIsSafeToSpendIsSavedAtOnceAndMoreIsNot() {
        val before = entries()
        Form.Entry(draft("500")).saveChecked(store, today)
        assertEquals(before + 1, entries())

        val step = ask(Form.Entry(draft("0.01")))
        assertEquals(before + 1, entries())
        assertEquals(1L to 0L, step.spent to step.safe)
    }

    @Test
    fun theBalanceIsSavedWithTheSpendingAndOneUndoTakesBothBack() {
        val before = entries()
        val step = ask(Form.Entry(draft("800")))
        assertEquals(800_00L to 500_00L, step.spent to step.safe)
        assertEquals(listOf(CashCount(id("Cash"))), step.counts)

        // There was more in it than the records said.
        val changes = step.typed("650").save(store, today)
        assertEquals(650_00L, balance("Cash"))
        assertEquals(before + 2, entries())
        assertEquals(450_00L, (store.snapshot().entries.last().transaction.event as Event.BalanceCorrection).change)

        store.takeBack(changes, today)
        assertEquals(1_000_00L, balance("Cash"))
        assertEquals(before, entries())
    }

    @Test
    fun moreThanTheAccountHasIsSavedOnceItsBalanceIsRight() {
        val step = ask(Form.Entry(draft("1,500")))
        step.typed("0").save(store, today)
        assertEquals(0L, balance("Cash"))
        assertEquals(1_500_00L, (store.snapshot().entries.first { it.note == "party" }.transaction.event as Event.Expense).amount)
    }

    @Test
    fun aBalanceThatMatchesNeedsNoCorrection() {
        val before = entries()
        val step = ask(Form.Entry(draft("700")))
        val cash = store.snapshot().accounts.first { it.name == "Cash" }
        assertEquals(300_00L, store.snapshot().recordedAfter(cash, step.under.typedCards))
        step.typed("300").save(store, today)
        assertEquals(before + 1, entries())
        assertEquals(300_00L, balance("Cash"))
    }

    @Test
    fun forACardItAsksWhatIsOwed() {
        val step = ask(Form.Entry(draft("900", from = "Visa")))
        val visa = store.snapshot().accounts.first { it.name == "Visa" }
        assertEquals(1_200_00L, store.snapshot().recordedAfter(visa, step.under.typedCards))
        step.typed("950").save(store, today)
        assertEquals(-950_00L, balance("Visa"))
    }

    @Test
    fun severalTypedTogetherAreAddedUp() {
        assertNull(over(draft("300"), draft("200")))
        val both = checkNotNull(over(draft("300"), draft("300", from = "Visa")))
        assertEquals(600_00L, both.spent)

        val before = entries()
        val step = ask(Form.Confirm(listOf(LogCard(draft("300")), LogCard(draft("300", from = "Visa")))))
        step.typed("700", "600").save(store, today)
        assertEquals(before + 2, entries())
        assertEquals(700_00L to -600_00L, balance("Cash") to balance("Visa"))
    }

    @Test
    fun onlySpendingFromWhatIsSafeCounts() {
        assertNotNull(over(draft("600")))
        // Never part of safe to spend.
        assertNull(over(draft("600", from = "Savings")))
        assertNull(over(draft("600").copy(type = EntryType.INCOME)))
        // Taken off safe to spend bit by bit, on its own dates.
        assertNull(over(draft("600", from = "Visa").copy(installment = true, months = "6")))
        // An entry that is there already is only being put right.
        assertNull(over(draft("600").copy(id = 99)))

        val rent = store.savePlanned(
            PlannedRow(name = "Rent", amount = 600_00, firstDue = today.toEpochDay(), repeats = "monthly", accountId = id("Cash"), categoryId = id("Bills")),
        )
        val bill = LogCard(draft("600"), confirms = Confirms.Bill(rent, today.toEpochDay()))
        assertNull(store.snapshot().overspent(listOf(bill), today))
    }

    @Test
    fun whatACorrectionHasCountedIsNotSpentAgainAndNothingIsShort() {
        store.count(mapOf(id("Cash") to 100_00L), today)
        val forgotten = draft("800").copy(date = today.minusDays(1).toEpochDay())
        assertNotNull(store.snapshot().shortage(listOf(forgotten)))
        assertNotNull(over(forgotten))

        val correction = store.snapshot().entries.last().transaction.id
        val counted = forgotten.copy(lowerCorrectionId = correction)
        assertNotNull(counted.countedAlready(store.snapshot()))
        assertNull(store.snapshot().shortage(listOf(counted)))
        assertNull(over(counted))
        Form.Entry(counted).saveChecked(store, today)
        assertEquals(100_00L, balance("Cash"))
    }

    @Test
    fun withNoPaydayKnownNothingIsAsked() {
        store.changeSchedule(PaySchedule.Irregular(emptySet()), today)
        assertNull(over(draft("900")))
    }

    @Test
    fun aTypedLineThatIsTooMuchGoesStraightToTheBalance() {
        assertTrue(listOf(LogCard(draft("1,500"))).areClear(store.snapshot(), today))
    }
}
