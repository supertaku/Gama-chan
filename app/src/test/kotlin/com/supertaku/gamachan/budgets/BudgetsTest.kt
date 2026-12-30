package com.supertaku.gamachan.budgets

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BudgetsTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val later = LocalDate.of(2027, 12, 31)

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
                NewAccount("Visa", AccountKind.CREDIT_CARD, 0, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            date(1, 1),
        )
    }

    @After
    fun close() = database.close()

    private fun date(month: Int, day: Int) = LocalDate.of(2027, month, day)

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private fun spend(date: LocalDate, amount: Long, category: String = "Food") =
        store.add(date, Event.Expense(account("Cash"), account(category), amount), today = later)

    private fun spent(today: LocalDate) = store.snapshot().budgets(today).rows.map { it.category.name to it.spent }

    @Test
    fun onlyTheMonthItselfCounts() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 31), 100_00)
        spend(date(2, 1), 20_00)
        spend(date(2, 28), 3_00)
        spend(date(3, 1), 500_00)

        assertEquals(listOf("Food" to 100_00L), spent(date(1, 1)))
        assertEquals(listOf("Food" to 100_00L), spent(date(1, 31)))
        assertEquals(listOf("Food" to 23_00L), spent(date(2, 1)))
        assertEquals(listOf("Food" to 23_00L), spent(date(2, 28)))
        assertEquals(listOf("Food" to 500_00L), spent(date(3, 1)))
        assertEquals(YearMonth.of(2027, 2), store.snapshot().budgets(date(2, 28)).month)
        // What was left in January is not added to February.
        assertEquals(977_00L, store.snapshot().budgets(date(2, 1)).left)
    }

    @Test
    fun theSameMonthOfAnotherYearDoesNotCount() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 5), 100_00)

        assertEquals(listOf("Food" to 0L), spent(LocalDate.of(2028, 1, 5)))
    }

    @Test
    fun anInstallmentCountsItsMonthlyShare() {
        store.setBudget(account("Shopping").id, 900_00)
        // Bought on the last day of January, in three shares.
        store.add(
            date(1, 31),
            Event.InstallmentPurchase(account("Visa"), account("Shopping"), 3_000_00, 3),
            today = later,
        )

        val january = store.snapshot().budgets(date(1, 31)).rows.single()
        assertEquals(1_000_00L, january.spent)
        assertEquals(-100_00L, january.left)
        assertTrue(january.over)
        assertEquals(1f, january.used, 0f)
        assertEquals(listOf("Shopping" to 1_000_00L), spent(date(3, 31)))
        assertEquals(listOf("Shopping" to 0L), spent(date(4, 1)))
    }

    @Test
    fun aRefundGivesRoomBack() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 5), 300_00)
        store.add(date(1, 6), Event.Refund(account("Cash"), account("Food"), 100_00), today = later)

        assertEquals(800_00L, store.snapshot().budgets(date(1, 31)).left)
    }

    @Test
    fun whatIsOverComesFirstAndExactlyUsedUpIsNotOver() {
        store.setBudget(account("Food").id, 100_00)
        store.setBudget(account("Transport").id, 100_00)
        spend(date(1, 5), 100_00)
        spend(date(1, 5), 150_00, "Transport")

        val budgets = store.snapshot().budgets(date(1, 31))

        assertEquals(listOf("Transport", "Food"), budgets.rows.map { it.category.name })
        assertFalse(budgets.rows.last().over)
        assertEquals(-50_00L, budgets.left)
    }

    @Test
    fun aBudgetIsChangedRemovedAndPutBack() {
        val food = account("Food").id
        fun amount() = store.plans().budgets.singleOrNull()?.amount

        val set = BudgetDraft(food, "1,000").save(store)
        assertEquals(1_000_00L, amount())
        val changed = BudgetDraft(food, "2,000", saved = true).save(store)
        assertEquals(2_000_00L, amount())
        val removed = store.removeBudget(food)
        assertEquals(null, amount())

        store.takeBack(listOf(removed))
        assertEquals(2_000_00L, amount())
        store.takeBack(listOf(changed))
        assertEquals(1_000_00L, amount())
        store.takeBack(listOf(set))
        assertEquals(null, amount())
    }

    @Test
    fun aBudgetNeedsASpendingCategoryAndAnAmount() {
        fun refused(draft: BudgetDraft) =
            assertThrows(IllegalArgumentException::class.java) { draft.save(store) }.message

        assertEquals("Choose a category.", refused(BudgetDraft(amount = "100")))
        assertEquals("Type the amount like 1,250.50.", refused(BudgetDraft(account("Food").id, "abc")))
        assertEquals("Type an amount more than zero.", refused(BudgetDraft(account("Food").id, "")))
        assertEquals("Only spending has a budget.", refused(BudgetDraft(account("Salary").id, "100")))
        assertEquals(emptyList<Any>(), store.plans().budgets)
    }

    @Test
    fun aHiddenCategoryKeepsItsBudgetButIsNotOfferedForANewOne() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 5), 100_00)
        store.hideCategory(account("Food").id, hidden = true)
        store.hideCategory(account("Fun").id, hidden = true)

        assertEquals(listOf("Food" to 100_00L), spent(date(1, 31)))
        val offered = store.snapshot().unbudgeted().map { it.name }
        assertEquals(listOf("Transport", "Bills", "Home", "Family", "Health", "Shopping"), offered)
    }
}
