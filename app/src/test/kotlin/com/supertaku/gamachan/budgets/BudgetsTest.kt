package com.supertaku.gamachan.budgets

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.BudgetRow
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NO_BUDGET
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.PlannedRow
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeSchedule
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.hideCategory
import com.supertaku.gamachan.data.removeBudget
import com.supertaku.gamachan.data.saveBudget
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.ui.plainAmount
import java.time.LocalDate
import java.time.YearMonth
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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
    fun budgetsCanComeToMoreThanIsSafeToSpendAndTheFormSaysByHowMuch() {
        val today = date(1, 5)
        val safe = 14_000_00L - store.settings().cushion
        fun budget(name: String, amount: Long, id: Long = 0) =
            BudgetDraft(id, account(name).id, amount = plainAmount(amount), eachPayday = true)
        fun id(name: String) = store.snapshot().plans.budgets.first { it.categoryId == account(name).id }.id

        budget("Food", 5_000_00).save(store, today)
        assertEquals(safe - 5_000_00, store.snapshot().roomFor(budget("Shopping", 1), today)?.free)
        assertEquals(true, store.snapshot().roomFor(budget("Shopping", safe - 5_000_00 + 1), today)?.over)
        budget("Shopping", safe - 5_000_00).save(store, today)

        // Spending from a budget lowers both, so nothing is over.
        store.add(today, Event.Expense(account("Cash"), account("Food"), 1_000_00), today = today)
        assertEquals(0L, store.snapshot().budgets(today).slice(safe - 1_000_00)?.rest)
        assertEquals(false, store.snapshot().roomFor(budget("Food", 5_000_00, id("Food")), today)?.over)

        // With less money than before, a budget can still be raised, and there is no room left to speak of.
        store.add(today, Event.Expense(account("Cash"), account("Bills"), 3_000_00), today = today)
        budget("Food", 50_000_00, id("Food")).save(store, today)
        assertEquals(50_000_00L, store.snapshot().plans.budgets.first { it.id == id("Food") }.amount)
        assertEquals(true, checkNotNull(store.snapshot().budgets(today).slice(safe - 4_000_00)).rest < 0)
    }

    private fun setDays(name: String, from: LocalDate, to: LocalDate, today: LocalDate) = store.saveBudget(
        BudgetRow(
            categoryId = account("Food").id,
            name = name,
            amount = 1_000_00,
            startsOn = from.toEpochDay(),
            endsOn = to.toEpochDay(),
        ),
        today,
    ).id

    @Test
    fun aBudgetForSomeDaysCountsOnlyThemAndIsGoneAfter() {
        setDays("", date(2, 10), date(2, 12), today = date(2, 1))
        spend(date(2, 9), 1_00)
        spend(date(2, 10), 20_00)
        spend(date(2, 12), 300_00)
        spend(date(2, 13), 4_000_00)

        fun some(day: Int) = store.snapshot().budgets(date(2, day)).someDays.map { it.spent }
        assertEquals(listOf(0L), some(9))
        assertEquals(listOf(20_00L), some(11))
        assertEquals(listOf(320_00L), some(12))
        assertEquals(emptyList<Long>(), some(13))
        // It is no part of safe to spend until it starts.
        assertEquals(null, store.snapshot().budgets(date(2, 9)).slice(5_000_00))
        assertEquals(4_000_00L, store.snapshot().budgets(date(2, 10)).slice(5_000_00)?.rest?.minus(20_00))
    }

    @Test
    fun spendingOutsideTheDaysGoesToTheBudgetOfTheCategory() {
        val all = store.setBudget(account("Food").id, 3_000_00)
        val trip = setDays("Trip", date(2, 10), date(2, 12), today = date(2, 1))
        spend(date(2, 5), 50_00)

        val book = store.snapshot()
        assertEquals(50_00L, book.budgets(date(2, 11)).rows.first { it.budget.id == all }.spent)
        fun choices(day: Int) = book.plans.budgets.choicesFor(EntryDraft(date = date(2, day).toEpochDay(), categoryId = account("Food").id)).map { it.id }
        assertEquals(listOf(all, trip), choices(11))
        assertEquals(emptyList<Long>(), choices(13))
    }

    @Test
    fun theNameOfABudgetThatIsOverCanBeUsedAgain() {
        setDays("Trip", date(2, 10), date(2, 12), today = date(2, 1))
        assertThrows(IllegalArgumentException::class.java) { setDays("Trip", date(2, 11), date(2, 20), today = date(2, 11)) }
        setDays("Trip", date(3, 1), date(3, 3), today = date(2, 13))
        assertThrows(IllegalArgumentException::class.java) { setDays("Old", date(1, 1), date(1, 3), today = date(2, 13)) }
    }

    @Test
    fun onlyTheMonthItselfCounts() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 31), 100_00)
        spend(date(2, 1), 20_00)
        spend(date(2, 28), 3_00)
        spend(date(3, 1), 500_00)

        assertEquals(listOf("Food" to 0L), spent(date(1, 1)))
        assertEquals(listOf("Food" to 100_00L), spent(date(1, 31)))
        assertEquals(listOf("Food" to 20_00L), spent(date(2, 1)))
        assertEquals(listOf("Food" to 23_00L), spent(date(2, 28)))
        assertEquals(listOf("Food" to 500_00L), spent(date(3, 1)))
        assertEquals(YearMonth.of(2027, 2), store.snapshot().budgets(date(2, 28)).month)
        // What was left in January is not added to February.
        assertEquals(980_00L, store.snapshot().budgets(date(2, 1)).rows.left)
    }

    @Test
    fun theSameMonthOfAnotherYearDoesNotCount() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 5), 100_00)

        assertEquals(listOf("Food" to 0L), spent(LocalDate.of(2028, 1, 5)))
    }

    @Test
    fun billsAndInstallmentsCountInNoBudget() {
        store.setBudget(account("Shopping").id, 900_00)
        store.add(
            date(1, 5),
            Event.InstallmentPurchase(account("Visa"), account("Shopping"), 3_000_00, 3),
            today = later,
        )
        val bill = store.savePlanned(
            PlannedRow(
                name = "Lay-away",
                amount = 200_00,
                firstDue = date(1, 6).toEpochDay(),
                repeats = "monthly",
                accountId = account("Cash").id,
                categoryId = account("Shopping").id,
            ),
        )
        val paid = Event.Expense(account("Cash"), account("Shopping"), 200_00)
        store.confirmPlanned(bill, date(1, 6), date(1, 6), paid, "", today = later)
        spend(date(1, 7), 50_00, "Shopping")

        val shopping = store.snapshot().budgets(date(1, 31)).rows.single()
        assertEquals(50_00L, shopping.spent)
        assertEquals(850_00L, shopping.left)
        // The bar starts full and goes down.
        assertEquals(850f / 900f, shopping.full, 0.001f)
    }

    @Test
    fun aCategoryCanHaveSeveralBudgetsAndAnEntryCountsInTheOneSaid() {
        val dates = store.setBudget(account("Fun").id, 2_000_00, name = "Dates")
        val games = store.setBudget(account("Fun").id, 500_00, name = "Games")
        fun play(budget: Long?, amount: Long) = store.add(
            date(1, 5),
            Event.Expense(account("Cash"), account("Fun"), amount),
            today = later,
            budgetId = budget,
        )
        play(dates, 300_00)
        play(games, 100_00)
        play(NO_BUDGET, 40_00)
        // Never asked, as before there was a second one: it stays with the oldest.
        play(null, 5_00)

        val left = store.snapshot().budgets(date(1, 31)).rows.associate { it.name to it.left }
        assertEquals(mapOf("Dates" to 1_695_00L, "Games" to 400_00L), left)

        // What was said to be for dates is not put on games when dates are no longer budgeted. What never said so
        // counts in the only budget there is.
        store.removeBudget(dates)
        assertEquals(395_00L, store.snapshot().budgets(date(1, 31)).rows.single().left)
    }

    @Test
    fun twoBudgetsOfACategoryNeedNamesOfTheirOwn() {
        val fun1 = account("Fun").id
        store.setBudget(fun1, 100_00)
        fun refused(name: String) =
            assertThrows(IllegalArgumentException::class.java) { store.setBudget(fun1, 100_00, name = name) }.message

        assertEquals("This category has a budget already. Give this one a name.", refused(""))
        // The name of the category is the same as none.
        assertEquals("This category has a budget already. Give this one a name.", refused(" fun "))
        store.setBudget(fun1, 100_00, name = "Dates")
        assertEquals("Another budget here has that name.", refused("dates"))
    }

    @Test
    fun theFormSaysWhatWasSpentAlready() {
        spend(date(1, 5), 100_00)
        val book = store.snapshot()

        assertEquals(null, book.spentSoFar(BudgetDraft(eachPayday = false), date(1, 31)))
        val food = BudgetDraft(categoryId = account("Food").id, eachPayday = false)
        assertEquals(100_00L, book.spentSoFar(food, date(1, 31)))
        store.setBudget(account("Food").id, 1_000_00)
        // It counts in the budget that is there, so a second one starts at nothing.
        assertEquals(0L, store.snapshot().spentSoFar(food.copy(name = "Coffee"), date(1, 31)))
    }

    @Test
    fun safeToSpendIsSlicedByWhatIsLeftInEachBudget() {
        assertEquals(null, store.snapshot().budgets(date(1, 31)).slice(1_000_00))
        store.setBudget(account("Food").id, 600_00)
        store.setBudget(account("Fun").id, 100_00)
        spend(date(1, 5), 150_00, "Fun")

        val budgets = store.snapshot().budgets(date(1, 31))
        val slices = checkNotNull(budgets.slice(1_000_00))
        // One that is over has nothing left to keep apart.
        assertEquals(listOf("Food" to 600_00L), slices.budgets.map { it.name to it.left })
        assertEquals(400_00L, slices.rest)
        assertEquals(-100_00L, checkNotNull(budgets.slice(500_00)).rest)
    }

    @Test
    fun aRefundGivesRoomBack() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 5), 300_00)
        store.add(date(1, 6), Event.Refund(account("Cash"), account("Food"), 100_00), today = later)

        assertEquals(800_00L, store.snapshot().budgets(date(1, 31)).rows.left)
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
        assertEquals(-50_00L, budgets.rows.left)
    }

    @Test
    fun aBudgetIsChangedRemovedAndPutBack() {
        val food = account("Food").id
        fun amount() = store.plans().budgets.singleOrNull()?.amount

        val set = BudgetDraft(categoryId = food, amount = "1,000").save(store, date(1, 5))
        assertEquals(1_000_00L, amount())
        val id = store.plans().budgets.single().id
        val changed = BudgetDraft(id, food, amount = "2,000").save(store, date(1, 5))
        assertEquals(2_000_00L, amount())
        val removed = store.removeBudget(id)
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
            assertThrows(IllegalArgumentException::class.java) { draft.save(store, date(1, 5)) }.message

        assertEquals("Choose a category.", refused(BudgetDraft(amount = "100")))
        assertEquals("Type the amount like 1,250.50.", refused(BudgetDraft(categoryId = account("Food").id, amount = "abc")))
        assertEquals("Type an amount more than zero.", refused(BudgetDraft(categoryId = account("Food").id, amount = "")))
        assertEquals("Only spending has a budget.", refused(BudgetDraft(categoryId = account("Salary").id, amount = "100")))
        assertEquals(emptyList<Any>(), store.plans().budgets)
    }

    @Test
    fun aHiddenCategoryKeepsItsBudgetButIsNotOfferedForANewOne() {
        store.setBudget(account("Food").id, 1_000_00)
        spend(date(1, 5), 100_00)
        store.hideCategory(account("Food").id, hidden = true)
        store.hideCategory(account("Fun").id, hidden = true)

        assertEquals(listOf("Food" to 100_00L), spent(date(1, 31)))
        // Bills are paid before there is anything to budget.
        val offered = store.snapshot().budgetCategories().map { it.name }
        assertEquals(listOf("Transport", "Home", "Family", "Health", "Shopping"), offered)
    }

    @Test
    fun aPaydayBudgetRunsFromOnePaydayToTheDayBeforeTheNext() {
        store.setBudget(account("Food").id, 1_000_00, eachPayday = true)
        // Paydays are Friday the 15th and Friday the 29th, as the 31st is a Sunday.
        spend(date(1, 14), 100_00)
        spend(date(1, 15), 20_00)
        spend(date(1, 28), 3_00)
        spend(date(1, 29), 500_00)

        assertEquals(listOf("Food" to 20_00L), spent(date(1, 15)))
        assertEquals(listOf("Food" to 23_00L), spent(date(1, 28)))
        assertEquals(listOf("Food" to 500_00L), spent(date(1, 29)))
        val budgets = store.snapshot().budgets(date(1, 20))
        assertEquals(PayPeriod(date(1, 15), date(1, 28)), budgets.period)
        assertEquals(listOf("Food"), budgets.eachPayday.map { it.category.name })
        assertEquals(emptyList<Any>(), budgets.monthly)
    }

    @Test
    fun aBudgetSaysWhatItComesToInAMonth() {
        assertEquals(2_000_00L, PaySchedule.DEFAULT.inAMonth(1_000_00))
        assertEquals(4_333_33L, PaySchedule.Weekly(java.time.DayOfWeek.FRIDAY).inAMonth(1_000_00))
        assertEquals(null, PaySchedule.Irregular(emptySet()).inAMonth(1_000_00))
    }

    @Test
    fun withoutAPayDateABudgetCannotBeForEachPayday() {
        store.changeSchedule(PaySchedule.Irregular(emptySet()), date(1, 1))
        val refused = assertThrows(IllegalArgumentException::class.java) {
            store.setBudget(account("Food").id, 1_000_00, eachPayday = true)
        }
        assertEquals("Add your next pay date first, in the calendar.", refused.message)
    }
}
