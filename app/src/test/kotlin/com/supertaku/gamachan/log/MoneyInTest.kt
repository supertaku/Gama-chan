package com.supertaku.gamachan.log

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.budgets.BudgetDraft
import com.supertaku.gamachan.budgets.RANDOM
import com.supertaku.gamachan.budgets.budgetCategories
import com.supertaku.gamachan.budgets.budgets
import com.supertaku.gamachan.budgets.isNone
import com.supertaku.gamachan.budgets.safeNow
import com.supertaku.gamachan.budgets.toDraft
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NO_BUDGET
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.changeCategory
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.randomCategory
import com.supertaku.gamachan.data.removeBudget
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.goalsToAdd
import com.supertaku.gamachan.goals.savingsGoal
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A plus is money in: to the goal or the account that is named, or else to safe to spend. */
@RunWith(RobolectricTestRunner::class)
class MoneyInTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val today = LocalDate.of(2027, 1, 7)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java).allowMainThreadQueries().build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true),
                NewAccount("GCash", AccountKind.EWALLET, 300_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 5_000_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            today,
        )
        store.setBudget(id("Food"), 1_000_00)
        store.snapshot().savingsGoal()?.let { store.saveGoal(it.goal.copy(accountId = id("BDO")), today) }
            ?: store.saveGoal(GoalRow(name = "Savings", target = 0, accountId = id("BDO")), today)
        store.saveGoal(GoalRow(name = "iPhone 17", target = 30_000_00, accountId = id("GCash")), today)
    }

    @After
    fun close() = database.close()

    private fun id(name: String) = store.accounts().first { it.name == name }.id

    private fun card(text: String): LogCard {
        val book = store.snapshot()
        return readLog(text, book.accounts, book.entries, today, budgets = book.plans.budgets, goals = book.goalsToAdd()).cards.single()
    }

    /** Saves it and says what the app says. */
    private fun log(text: String): String {
        assertTrue(text, card(text).isClear(store.snapshot(), today))
        val changes = listOf(card(text)).save(store, today)
        return checkNotNull(store.snapshot().logged(changes, today)).said(context.resources)
    }

    private fun saved(goal: String) = store.snapshot().goals().first { it.goal.name == goal }.saved
    private fun food() = store.snapshot().budgets(today).rows.single().left
    private fun balance(name: String) = store.snapshot().let { it.balance(it.accounts.first { row -> row.name == name }) }

    @Test
    fun aBudgetIsNeverAddedTo() {
        assertEquals("Saved \u20B1200, Jollibee Food, to Cash. Added to safe to spend.", log("+ 200 Jollibee Food Cash"))
        assertEquals(1_000_00L to 1_200_00L, food() to balance("Cash"))
        assertNull(store.snapshot().entries.maxBy { it.transaction.id }.budgetId)
        assertEquals(0L, none().spent)
        assertNull(card("+ 500 Food iPhone 17").draft.budgetId)
        assertTrue(card("+ 500 iPhone 17 Food Cash").draft.goalId != null)
    }

    @Test
    fun aGoalThatIsNamedGetsItWhereItIsKept() {
        assertEquals("Saved \u20B1500, Raffle, to GCash. Added to iPhone 17.", log("+ 500 Raffle iPhone 17"))
        assertEquals(500_00L to 800_00L, saved("iPhone 17") to balance("GCash"))
        // An account that is typed is where it is.
        assertEquals("Saved \u20B1500, IPhone 17, to Cash. Added to iPhone 17.", log("+ 500 iPhone 17 Cash"))
    }

    @Test
    fun anAccountThatIsNamedGetsItAndNothingElseDoes() {
        assertEquals("Saved \u20B1500, Raffle, to GCash. Added to safe to spend.", log("+ 500 Raffle GCash"))
        assertEquals(listOf(0L, 0L, 1_000_00L), listOf(saved("Savings"), saved("iPhone 17"), food()))
    }

    @Test
    fun withNothingNamedItIsSafeToSpend() {
        // Two accounts are for spending, and nothing says which.
        assertEquals(listOf(Missing.ACCOUNT), card("+ 500 Raffle").missing(store.accounts()))
        fun safe() = checkNotNull(store.snapshot().safeNow(today))
        val before = safe()
        log("+ 500 Raffle Cash")
        assertEquals(before + 500_00, safe())
        // Where it went before is where it goes now, but never where money is not for spending.
        assertEquals(id("Cash"), card("+ 500 Raffle").draft.accountId)
        log("+ 500 Prize BDO")
        assertFalse(card("+ 500 Prize").draft.accountId == id("BDO"))
        assertNull(card("+ 500 Raffle").draft.goalId)
    }

    @Test
    fun savingsGetsItWhenItIsNamed() {
        assertEquals("Saved \u20B1500, Raffle, to BDO. Added to Savings.", log("+ 500 Raffle Savings"))
        assertEquals(5_500_00L, balance("BDO"))

        // The goal follows the entry.
        val entry = store.snapshot().entries.maxBy { it.transaction.id }
        checkNotNull(entry.toDraft()).copy(amount = "200").save(store, today)
        assertEquals(200_00L, saved("Savings"))
        store.delete(entry.transaction.id)
        assertEquals(0L, saved("Savings"))
    }

    @Test
    fun moneyOutIsForNoGoal() {
        assertNull(card("- 500 iPhone 17").draft.goalId)
    }

    private fun none() = store.snapshot().budgets(today).let { all -> all.none ?: all.rows.first { it.budget.isNone } }

    @Test
    fun whatIsInNoOtherBudgetIsInRandom() {
        // There before anything is set, with what was spent and no limit.
        assertEquals(0L to 0L, none().spent to none().amount)
        assertEquals("Saved \u20B1500, Genshin, from Cash. Budget: Random.", log("- Genshin 500 Cash"))
        assertEquals(500_00L, none().spent)
        assertEquals(1_000_00L, food())

        none().toDraft().copy(amount = "800").save(store, today)
        assertNull(store.snapshot().budgets(today).none)
        assertEquals(300_00L, none().left)
        // What was bought is only a word, also when it was in Food before.
        log("- 10 Jollibee Food Cash")
        assertEquals(990_00L, store.snapshot().budgets(today).rows.first { !it.budget.isNone }.left)
        assertEquals("Saved \u20B1100, Genshin, from Cash. Budget: Random. \u20B1200 left.", log("- Genshin 100 Random Cash"))
        // Random is there once.
        assertThrows(IllegalArgumentException::class.java) { BudgetDraft(categoryId = NO_BUDGET, amount = "5").save(store, today) }

        // Said for something that has a budget, it stays out of that one.
        assertEquals("Saved \u20B150, Jollibee, from Cash. Budget: Random. \u20B1150 left.", log("- 50 Jollibee Cash"))
        val left = store.snapshot().budgets(today).rows.first { !it.budget.isNone }.left
        assertEquals(990_00L, left)

        store.removeBudget(none().budget.id)
        assertEquals(650_00L to 0L, none().spent to none().amount)
    }

    @Test
    fun theCategoryOfRandomIsCalledThatToo() {
        // Made by an earlier version, which called it None.
        val old = store.randomCategory(AccountKind.EXPENSE)
        store.changeCategory(old.id, "None", fixed = false)
        log("- 20 Genshin Cash")
        assertEquals("Random", store.accounts().first { it.id == old.id }.name)
        // It is offered once, and is no category to make a budget for.
        assertEquals(1, store.snapshot().suggestions(Typed("- 20 Genshin "), today).count { it.name == RANDOM })
        assertFalse(store.snapshot().budgetCategories().any { it.name == RANDOM })
    }

    @Test
    fun randomBeforeWhatWasBoughtIsOnlyAWord() {
        assertEquals("Saved \u20B150, Random snacks, from Cash. Budget: Random.", log("- 50 random snacks Cash"))
    }

    @Test
    fun aBalanceSetRightIsNotSpentInRandom() {
        store.add(today, Event.BalanceCorrection(store.accounts().first { it.name == "Cash" }.account(), -100_00), today = today)
        assertEquals(0L, none().spent)
    }

    private fun AccountRow.account() = Account(id, kind)

    @Test
    fun theUsualAccountIsSaidBackAsUsual() {
        log("- 50 coffee Cash")
        val card = card("- 60 coffee")
        assertTrue(card.accountSuggested)
        val changes = listOf(card).save(store, today)
        val said = checkNotNull(store.snapshot().logged(changes, today, usual = true)).said(context.resources)
        assertEquals("Saved \u20B160, Coffee, from Cash, as usual. Budget: Random.", said)
    }
}
