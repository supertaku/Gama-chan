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

/** What is asked for next while a line is typed, and what is missing when it is sent. */
@RunWith(RobolectricTestRunner::class)
class GuideTest {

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
                NewAccount("BDO", AccountKind.BANK, 5_000_00, forSpending = true),
            ),
            PaySchedule.DEFAULT,
            today,
        )
        store.saveGoal(GoalRow(name = "Laptop", target = 30_000_00, accountId = store.accounts().first { it.name == "BDO" }.id), today)
    }

    @After
    fun close() = database.close()

    private fun guide(text: String) = store.snapshot().guide(Typed(text), today)
    private fun step(text: String) = guide(text).step

    private fun asked(text: String): Asking? {
        val book = store.snapshot()
        val goals = book.goalsToAdd()
        return book.asking(
            readLines(text, book.accounts, today, goals = goals),
            readLog(text, book.accounts, book.entries, today, goals = goals).cards,
        )
    }

    @Test
    fun spendingIsAskedForInFourSteps() {
        assertEquals(Step.START, step(""))
        assertEquals(Step.AMOUNT, step("-"))
        assertEquals(Step.AMOUNT, step("- 20"))
        assertEquals(Step.WHAT, step("- 200 "))
        assertEquals(Step.WHAT, step("- 200 Jolli"))
        assertEquals(Step.USE, step("- 200 Jollibee "))
        assertEquals(Step.ACCOUNT, step("- 200 Jollibee Food "))
        assertEquals(Step.ACCOUNT, step("- 200 Jollibee Random "))
        assertEquals(Step.READY, step("- 200 Jollibee Food Cash"))
        assertEquals(listOf(1 to 4, 2 to 4, 3 to 4, 4 to 4, null), listOf("- ", "- 200 ", "- 200 Jollibee ", "- 200 Jollibee Food ", "- 200 a Cash ").map { guide(it).place })
    }

    @Test
    fun moneyInAndTransfersHaveTheirOwnSteps() {
        assertEquals(Step.USE, step("+ 500 Raffle "))
        assertEquals(Step.ACCOUNT, step("+ 500 Raffle Laptop "))
        assertEquals("BDO", guide("+ 500 Raffle Laptop ").usual?.name)
        assertEquals(Step.ACCOUNT, step("+ 500 Salary "))
        assertEquals(1 to 3, guide("Transfer ").place)
        assertEquals(Step.FROM, step("Transfer 1000 "))
        assertEquals(Step.TO, step("Transfer 1000 BDO "))
        assertEquals(Step.READY, step("Transfer 1000 BDO Cash "))
    }

    @Test
    fun anythingElseIsNoStart() {
        assertFalse(guide("").wrong)
        assertFalse(guide("Tran").wrong)
        assertTrue(guide("200 Jollibee ").wrong)
        // Each entry has its own start.
        assertEquals(Step.START, step("- 200 Jollibee Food Cash; "))
    }

    @Test
    fun theUsualAccountIsSaid() {
        assertNull(guide("- 80 coffee Food ").usual)
        listOf(readLog("- 80 coffee Food Cash", store.accounts(), emptyList(), today).cards.single()).save(store, today)
        assertEquals("Cash", guide("- 80 coffee Food ").usual?.name)
    }

    @Test
    fun whatIsMissingIsAskedFor() {
        for ((line, ask) in listOf(
            "200 Jollibee" to Ask.START,
            "lent Ben 500" to Ask.LOAN,
            "- Jollibee" to Ask.AMOUNT,
            "- 0 Jollibee Cash" to Ask.AMOUNT,
            "- Jollibee 200 3" to Ask.WHICH_AMOUNT,
            "- 200" to Ask.WHAT,
            "- 200 Cash" to Ask.WHAT,
            "- 200 Jollibee" to Ask.ACCOUNT,
            "Transfer" to Ask.AMOUNT,
            "Transfer 500" to Ask.FROM,
            "Transfer 500 BDO Cash" to null,
            "- 200 Jollibee Cash" to null,
            "+ 500 Raffle Laptop" to null,
        )) assertEquals(line, ask, asked(line)?.ask)
        assertEquals(2, asked("- 200 Jollibee Cash; - Jollibee")?.line)
    }
}
