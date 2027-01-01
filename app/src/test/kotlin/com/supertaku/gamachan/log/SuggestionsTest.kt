package com.supertaku.gamachan.log

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.budgets.RANDOM
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.GoalRow
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.setBudget
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.shortage
import com.supertaku.gamachan.goals.goalsToAdd
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What is offered while a line is typed, and which lines are saved as they are. */
@RunWith(RobolectricTestRunner::class)
class SuggestionsTest {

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
                NewAccount("GCash", AccountKind.EWALLET, 300_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 5_000_00, forSpending = true),
            ),
            PaySchedule.DEFAULT,
            today,
        )
        store.setBudget(id("Food"), 3_000_00)
        store.setBudget(id("Food"), 900_00, name = "Food delivery")
    }

    @After
    fun close() = database.close()

    private fun id(name: String) = store.accounts().first { it.name == name }.id

    private fun offered(text: String) = store.snapshot().suggestions(Typed(text), today).map { it.name }

    private fun tapped(text: String, name: String) =
        text.with(store.snapshot().suggestions(Typed(text), today).first { it.name == name })

    private fun cards(text: String): List<LogCard> {
        val book = store.snapshot()
        return readLog(text, book.accounts, book.entries, today, budgets = book.plans.budgets, goals = book.goalsToAdd()).cards
    }

    private fun clear(text: String) = cards(text).areClear(store.snapshot(), today)

    @Test
    fun aBudgetIsFoundByWhatIsTypedOfItsName() {
        assertEquals(listOf("Food", "Food delivery"), offered("- 200 Jollibee Fo"))
        assertEquals(listOf("Food delivery"), offered("- 200 Jollibee Food del"))
        assertEquals("- 200 Jollibee Food delivery ", tapped("- 200 Jollibee Food del", "Food delivery"))
        assertEquals("- 200 Jollibee Food ", tapped("- 200 Jollibee f", "Food"))
    }

    @Test
    fun whatComesNextIsOfferedAfterAWholeWord() {
        assertEquals("Food", offered("- 200 Jollibee ").first())
        assertTrue(RANDOM in offered("- 200 Jollibee "))
        assertEquals("- 500 Genshin Random ", tapped("- 500 Genshin ra", RANDOM))
        assertEquals(setOf("Cash", "GCash", "BDO"), offered("- 500 Genshin Random ").toSet())
        assertEquals(listOf("Cash", "BDO", "GCash").sorted(), offered("- 200 Jollibee Food ").filter { it != "Food delivery" }.sorted())
        assertEquals(emptyList<String>(), offered("- 200 Jollibee Food Cash "))
        assertEquals(emptyList<String>(), offered("- 200 "))
        assertEquals(emptyList<String>(), offered(""))
    }

    @Test
    fun moneyInOffersGoalsThenAccounts() {
        store.saveGoal(GoalRow(name = "Laptop", target = 30_000_00, accountId = id("BDO")), today)
        val goals = store.snapshot().goalsToAdd().map { it.name }
        assertTrue("Laptop" in goals)
        val all = offered("+ 500 raffle ")
        assertEquals(goals, all.take(goals.size))
        assertEquals(setOf("Cash", "GCash", "BDO"), all.drop(goals.size).toSet())
        // First it is said what it was.
        assertEquals(emptyList<String>(), offered("+ 500 "))
        assertEquals("+ 500 raffle Laptop ", tapped("+ 500 raffle la", "Laptop"))
        // The account the goal is kept in comes first.
        assertEquals("BDO", offered("+ 500 raffle Laptop ").first())
        assertEquals(3, offered("+ 500 raffle Laptop ").size)
        // Food is only a word here.
        assertEquals(all.toSet(), offered("+ 500 raffle Food ").toSet())
        assertEquals(listOf("GCash"), offered("+ 500 raffle GC"))
        // A budget is for spending, so it is not offered.
        assertEquals(emptyList<String>(), offered("+ 500 raffle Foo"))
        // Money that goes out is not for a goal.
        assertFalse("Laptop" in offered("- 200 Jollibee "))
        assertEquals("+ 500 raffle Cash ", tapped("+ 500 raffle Ca", "Cash"))
        assertEquals(emptyList<String>(), offered("+ 500 raffle Cash "))
        val food = cards("+ 500 Food Cash").single().draft
        assertEquals(EntryType.INCOME, food.type)
        assertNull(food.budgetId)
    }

    @Test
    fun aTransferOffersWhereItLeavesAndThenWhereItGoes() {
        assertEquals(setOf("Cash", "GCash", "BDO"), offered("transfer 500 ").toSet())
        assertEquals("transfer 500 BDO ", tapped("transfer 500 B", "BDO"))
        assertEquals(setOf("Cash", "GCash"), offered("transfer 500 BDO ").toSet())
        assertEquals("transfer 500 BDO GCash ", tapped("transfer 500 BDO g", "GCash"))
        assertEquals(emptyList<String>(), offered("transfer 500 BDO GCash "))

        val draft = cards("transfer 500 BDO GCash").single().draft
        assertEquals(id("BDO") to id("GCash"), draft.accountId to draft.toId)
        assertTrue(clear("transfer 500 BDO GCash"))
    }

    @Test
    fun aLineIsClearWhenNothingHasToBeAsked() {
        assertTrue(clear("- 200 Jollibee Food Cash"))
        // In no category, so in no budget.
        assertTrue(clear("- 150 zzz Cash"))
        assertTrue(clear("+ 500 raffle Cash"))
        assertFalse(clear("- Jollibee Food Cash"))
        // The number after the sign is the amount, so the other is only a word.
        assertTrue(clear("- 200 3 Jollibee Food Cash"))
        assertFalse(clear("- Jollibee 200 3 Food Cash"))
        assertFalse(clear("- 200 Jollibee Food"))
        // No budget is named, so it is in Random and nothing is asked.
        assertTrue(clear("- 200 Jollibee Cash"))
    }

    @Test
    fun theCategoryByItsNameIsTheBudgetForAllOfIt() {
        val budgets = store.snapshot().plans.budgets
        assertEquals(budgets.first { it.name.isEmpty() }.id, cards("- 200 Jollibee Food Cash").single().draft.budgetId)
        assertEquals(
            budgets.first { it.name == "Food delivery" }.id,
            cards("- 200 Jollibee Food delivery Cash").single().draft.budgetId,
        )
    }

    @Test
    fun takingOutMoreThanThereIsIsAskedAbout() {
        val book = store.snapshot()
        val short = checkNotNull(book.shortage(cards("- 500 Jollibee Food GCash").map { it.draft }))
        assertEquals(Triple("GCash", 300_00L, 200_00L), Triple(short.account.name, short.has, short.short))
        assertFalse(clear("- 500 Jollibee Food GCash"))
        assertFalse(clear("transfer 6000 BDO Cash"))

        // Each fits, but not both.
        assertNull(book.shortage(cards("- 200 Jollibee Food GCash").map { it.draft }))
        assertFalse(clear("- 200 Jollibee Food GCash\n- 200 Jollibee Food GCash"))
        // Money that comes in takes nothing out.
        assertNull(book.shortage(cards("+ 9000 raffle GCash").map { it.draft }))
    }
}
