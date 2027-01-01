package com.supertaku.gamachan.statistics

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.hideCategory
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.SystemAccounts
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class StatisticsTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val later = LocalDate.of(2027, 12, 31)

    @Before
    fun setUp() = begin(date(1, 1))

    private fun begin(since: LocalDate) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 14_000_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 9_000_00, forSpending = false),
                NewAccount("Visa", AccountKind.CREDIT_CARD, 500_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            since,
        )
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun month(month: Int) = YearMonth.of(2027, month)

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private fun add(date: LocalDate, event: Event) = store.add(date, event, today = later)

    private fun spend(date: LocalDate, amount: Long, category: String = "Food") =
        add(date, Event.Expense(account("Cash"), account(category), amount))

    private fun statistics(month: Int, today: LocalDate = date(3, 31)) =
        store.snapshot().statistics(month(month), today)

    private fun Statistics.byName(): Map<String, Long> {
        val names = store.accounts().associate { it.id to it.name } +
            (SystemAccounts.FEES.id to "Fees") + (SystemAccounts.INTEREST.id to "Interest")
        return categories.associate { names.getValue(it.category.id) to it.spent }
    }

    // One of everything that is not spending, and of everything that is.
    private fun aBusyJanuary() {
        val ana = store.person(AccountKind.OWES_ME, "Ana")
        val ben = store.person(AccountKind.I_OWE, "Ben")
        add(date(1, 2), Event.Income(account("BDO"), account("Salary"), 20_000_00))
        spend(date(1, 3), 100_00)
        spend(date(1, 4), 250_00, "Transport")
        add(date(1, 5), Event.Refund(account("Cash"), account("Food"), 30_00))
        add(date(1, 6), Event.InstallmentPurchase(account("Visa"), account("Shopping"), 3_000_00, 3))
        add(date(1, 7), Event.Transfer(account("BDO"), account("Cash"), 1_000_00, fee = 15_00))
        add(date(1, 8), Event.CardPayment(account("BDO"), account("Visa"), 500_00))
        add(date(1, 9), Event.Borrow(account("Cash"), ben, 800_00))
        add(date(1, 10), Event.Repay(account("Cash"), ben, principal = 200_00, interest = 20_00))
        add(date(1, 11), Event.Lend(account("Cash"), ana, 300_00))
        add(date(1, 12), Event.Collect(account("Cash"), ana, 100_00))
        add(date(1, 13), Event.BalanceCorrection(account("Cash"), -77_00))
        add(date(1, 14), Event.BalanceCorrection(account("BDO"), 66_00))
        add(date(1, 15), Event.CardPurchaseForSomeone(account("Visa"), ana, 400_00))
    }

    @Test
    fun onlySpendingAndMoneyReceivedCount() {
        aBusyJanuary()

        val january = statistics(1)

        assertEquals(
            mapOf("Shopping" to 1_000_00L, "Transport" to 250_00L, "Food" to 70_00L, "Interest" to 20_00L, "Fees" to 15_00L),
            january.byName(),
        )
        assertEquals(1_355_00L, january.spent)
        assertEquals(january.spent, january.categories.sumOf { it.spent })
        assertEquals(20_000_00L, january.income)
        // The most spent comes first.
        assertEquals(january.categories.map { it.spent }.sortedDescending(), january.categories.map { it.spent })
    }

    @Test
    fun aRunningInstallmentCountsThoughNothingWasBoughtThatMonth() {
        aBusyJanuary()
        store.add(
            date(1, 20),
            Event.RunningInstallment(account("Visa"), account("Home"), 900_00, 3, month(1)),
            today = later,
        )

        assertEquals(300_00L, statistics(2).byName()["Home"])
    }

    @Test
    fun anInstallmentCountsItsShareInEachMonth() {
        add(date(1, 31), Event.InstallmentPurchase(account("Visa"), account("Shopping"), 1_000_00, 3))

        assertEquals(333_33L, statistics(1).spent)
        assertEquals(333_33L, statistics(2).spent)
        assertEquals(333_34L, statistics(3).spent)
    }

    @Test
    fun aRefundOfLastMonthsPurchaseIsTakenOffThisMonth() {
        spend(date(1, 5), 100_00)
        add(date(2, 3), Event.Refund(account("Cash"), account("Food"), 40_00))

        assertEquals(100_00L, statistics(1).spent)
        assertEquals(-40_00L, statistics(2).spent)
        assertEquals(mapOf("Food" to -40_00L), statistics(2).byName())
    }

    @Test
    fun aHiddenCategoryStillShows() {
        spend(date(1, 5), 100_00)
        store.hideCategory(account("Food").id, hidden = true)

        assertEquals(mapOf("Food" to 100_00L), statistics(1).byName())
    }

    @Test
    fun theMonthsRunFromTheFirstWithRecordsToThisOne() {
        spend(date(1, 5), 100_00)
        spend(date(3, 5), 300_00)

        val march = statistics(3)
        assertEquals(listOf(month(1), month(2), month(3)), march.months.map { it.month })
        assertEquals(listOf(100_00L, 0L, 300_00L), march.months.map { it.spent })
        assertEquals(month(1), march.first)
        assertEquals(month(3), march.last)
        // A month outside them shows the nearest one.
        assertEquals(month(1), store.snapshot().statistics(YearMonth.of(2026, 5), date(3, 31)).month)
        assertEquals(month(3), statistics(9).month)
        // No more than six are compared.
        assertEquals(MONTHS_COMPARED, statistics(12, date(12, 1)).months.size)
    }

    @Test
    fun aFirstShareFromBeforeSetupCanBeLookedAt() {
        store.add(
            date(1, 2),
            Event.RunningInstallment(account("Visa"), account("Home"), 600_00, 2, YearMonth.of(2026, 12)),
            today = later,
        )

        assertEquals(YearMonth.of(2026, 12), statistics(1).first)
        assertEquals(300_00L, store.snapshot().statistics(YearMonth.of(2026, 12), date(1, 31)).spent)
    }

    @Test
    fun theLineAddsUpDayByDayAndIsComparedByTheSameDay() {
        spend(date(1, 5), 100_00)
        spend(date(1, 25), 300_00)
        spend(date(2, 3), 50_00)
        spend(date(2, 10), 200_00, "Transport")

        val now = statistics(2, today = date(2, 10))

        assertEquals(10, now.line.days.size)
        assertEquals(listOf(0L, 50_00L, 250_00L), listOf(1, 3, 10).map { now.line.by(it) })
        assertEquals(now.spent, now.line.days.last())
        val before = checkNotNull(now.before)
        assertEquals(31, before.days.size)
        assertEquals(listOf(100_00L, 400_00L), listOf(10, 31).map { before.by(it) })
        // By the tenth, January had 100 in Food and nothing in Transport.
        assertEquals(listOf(0L, 100_00L), now.categories.map { it.before })
        // A month that is over is compared whole.
        assertEquals(400_00L, statistics(2, today = date(3, 1)).categories.last().before)
    }

    @Test
    fun aMonthRecordsBeganInIsNotComparedWith() {
        assertNull(statistics(1).before)
        assertNotNull(statistics(2).before)
        database.close()
        begin(date(1, 9))
        assertNull(statistics(2).before)
        assertNotNull(statistics(3).before)
    }

    @Test
    fun anInstallmentIsInTheLineOfEachOfItsMonths() {
        aBusyJanuary()
        for (month in 1..3) assertEquals(statistics(month).spent, statistics(month).line.days.last())
    }

    @Test
    fun whatIsInRandomAndWhereMoneyCameFromAreNamed() {
        fun log(line: String) = readLog(line, store.accounts(), emptyList(), date(1, 8)).cards.save(store, date(1, 8))
        log("- 300 Genshin Cash; - 200 genshin Cash; - 90 coffee Cash")
        log("+ 18000 Salary BDO; + 500 Raffle Cash")

        val january = statistics(1)

        assertEquals(listOf(ItemSpending("Genshin", 2, 500_00), ItemSpending("Coffee", 1, 90_00)), january.inRandom)
        assertEquals(listOf(null to 18_000_00L, "Raffle" to 500_00L), january.sources.map { it.name to it.amount })
        assertEquals(january.income, january.sources.sumOf { it.amount })
    }
}
