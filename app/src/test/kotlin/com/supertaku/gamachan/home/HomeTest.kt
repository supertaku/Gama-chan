package com.supertaku.gamachan.home

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.confirmPayday
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.history.DayMoney
import com.supertaku.gamachan.mascot.Mood
import com.supertaku.gamachan.mascot.mood
import com.supertaku.gamachan.mascot.remembered
import com.supertaku.gamachan.plan.Coming
import com.supertaku.gamachan.plan.Repeat
import com.supertaku.gamachan.plan.paydayTomorrow
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HomeTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    /** A Thursday. The next payday is Friday the 15th. */
    private val today = LocalDate.of(2027, 1, 7)

    private fun open(cash: Long = 5_000_00, schedule: PaySchedule = PaySchedule.DEFAULT, since: LocalDate = today) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, cash, forSpending = true),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 300_00, forSpending = false),
            ),
            schedule,
            since,
        )
    }

    @After
    fun close() = database.close()

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private fun home() = store.snapshot().home(today)

    private fun bill(name: String, due: LocalDate, category: String = "Bills") = store.savePlanned(
        PlannedRow(
            name = name,
            amount = 1_000_00,
            firstDue = due.toEpochDay(),
            repeats = Repeat.ONCE.code,
            accountId = account("Cash").id,
            categoryId = account(category).id,
        ),
    )

    @Test
    fun theLinesOfTheSumAddUpAndZeroOnesAreLeftOut() {
        open()
        bill("Internet", today.plusDays(1))

        val parts = home().parts!!

        assertEquals(
            listOf(SumPart.BILLS to 1_000_00L, SumPart.CARDS to 300_00L, SumPart.CUSHION to 500_00L),
            parts.lines(),
        )
        assertEquals(parts.left, parts.money - parts.lines().sumOf { it.second })
        assertEquals(SafeToSpend.Enough(3_200_00, 400_00, 8, LocalDate.of(2027, 1, 15)), home().safe)
    }

    @Test
    fun withTooLittleItSaysWhatToGetReadyAndNothingAboutThePace() {
        open(cash = 100_00, since = today.minusDays(60))

        val home = home()

        assertEquals(SafeToSpend.Short(700_00, LocalDate.of(2027, 1, 15)), home.safe)
        val parts = home.parts!!
        // The cushion goes first: only the ₱300 of the card has to be paid.
        assertEquals(200_00L, parts.toReady)
        assertEquals(listOf(SumPart.CARDS to 300_00L), parts.lines())
        assertEquals(-200_00L, parts.money - parts.lines().sumOf { it.second })
        assertNull(home.pace)
    }

    @Test
    fun aCushionThatIsNotFullIsShownAsItIs() {
        open(cash = 500_00)

        val parts = home().parts!!
        assertEquals(0L, parts.toReady)
        assertEquals(listOf(SumPart.CARDS to 300_00L, SumPart.CUSHION to 200_00L), parts.lines())
    }

    @Test
    fun billsWithoutAnyMoneyAreToGetReadyForAndNotShort() {
        database = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(listOf(NewAccount("Cash", AccountKind.CASH, 0, forSpending = true)), PaySchedule.DEFAULT, today)
        assertEquals(0L, home().parts?.toReady)
        bill("Internet", today.plusDays(1))
        // After the payday, so for the pay.
        bill("Rent", LocalDate.of(2027, 1, 20))
        store.saveGoal(GoalRow(name = "Laptop", target = 40_000_00, perPayday = 1_000_00), today)

        val parts = home().parts!!
        assertEquals(true to 1_000_00L, parts.noMoneyYet to parts.toReady)
        assertEquals(listOf("Internet", "Rent"), home().dues.map { it.name })
        assertEquals(0L, store.snapshot().ledger.netWorth())
        assertEquals(Mood.GetReady(LocalDate.of(2027, 1, 15)), store.snapshot().mood(home(), today))
        assertNull(store.snapshot().remembered(today).shortSince)

        store.add(today, Event.Income(account("Cash"), account("Salary"), 100_00), today = today)
        assertEquals(false to 900_00L, home().parts!!.let { it.noMoneyYet to it.toReady })
    }

    @Test
    fun withNoPayDateAheadThereIsNoAmount() {
        open(schedule = PaySchedule.Irregular(emptySet()))

        assertEquals(SafeToSpend.NoPayday, home().safe)
        assertNull(home().parts)
        assertNull(home().pace)
    }

    @Test
    fun theUsualPaceIsLearnedForFourteenDays() {
        assertEquals(Pace.Learning(1), learning(today, today))
        assertEquals(Pace.Learning(14), learning(today.minusDays(13), today))
        assertNull(learning(today.minusDays(14), today))
        assertNull(learning(null, today))
        open()
    }

    @Test
    fun afterThatItSaysHowLongTheMoneyLasts() {
        open(since = today.minusDays(14))
        // Two days of 260 in the 14 before today. The highest is left out, so 260 over 13 days is 20 a day.
        listOf(3L, 5L).forEach {
            store.add(today.minusDays(it), Event.Expense(account("Cash"), account("Food"), 260_00), today = today)
        }

        val home = home()

        // 5,000 less what was spent, the card and the cushion.
        assertEquals(3_680_00L, (home.safe as SafeToSpend.Enough).amount)
        assertEquals(Pace.Lasts(today.plusDays(184)), home.pace)
    }

    @Test
    fun theNextThreePaymentsAreListedOverdueFirst() {
        open()
        bill("Water", today.plusDays(20))
        bill("Rent", today.plusDays(2))
        bill("Power", today.minusDays(1))
        bill("Phone", today.plusDays(3))

        assertEquals(listOf("Power", "Rent", "Phone"), home().dues.map { (it as Coming.Pay).due.item.name })
    }

    @Test
    fun theDayBeforePaydaySaysThatItIsToBeSplit() {
        open()
        val payday = LocalDate.of(2027, 1, 15)
        assertNull(store.snapshot().paydayTomorrow(payday.minusDays(2)))
        assertEquals(payday, store.snapshot().paydayTomorrow(payday.minusDays(1))?.date)
        assertNull(store.snapshot().paydayTomorrow(payday))
        // Pay that came early has nothing more to say.
        val early = Event.Income(account("Cash"), account("Salary"), 1_000_00)
        store.confirmPayday(payday, payday.minusDays(1), early, "", payday.minusDays(1))
        assertNull(store.snapshot().paydayTomorrow(payday.minusDays(1)))
    }

    @Test
    fun onlyTodaysEntriesAreShownNewestFirst() {
        open(since = today.minusDays(3))
        fun spend(date: LocalDate, amount: Long) =
            store.add(date, Event.Expense(account("Cash"), account("Food"), amount), today = today).id

        spend(today.minusDays(1), 10_00)
        val first = spend(today, 80_00)
        val second = spend(today, 20_00)

        assertEquals(listOf(second, first), home().entries.map { it.transaction.id })
        assertEquals(DayMoney(cameIn = 0, spent = 100_00), home().total)
    }
}
