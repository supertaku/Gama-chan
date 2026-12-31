package com.supertaku.gamachan.count

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.Marked
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.count
import com.supertaku.gamachan.data.countAsked
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.skipGap
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.mascot.Reaction
import com.supertaku.gamachan.mascot.reaction
import java.time.LocalDate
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
class CountTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val today = date(8)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(
                NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true),
                NewAccount("BDO", AccountKind.BANK, 5_000_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            date(1),
        )
    }

    @After
    fun close() = database.close()

    private fun date(day: Int) = LocalDate.of(2027, 1, day)

    private fun id(name: String) = store.accounts().first { it.name == name }.id

    private fun account(name: String) = store.accounts().first { it.name == name }.let { Account(it.id, it.kind) }

    private fun balance(name: String) = store.snapshot().run { balance(accounts.first { it.name == name }) }

    private fun count(typed: String) =
        CountDraft(listOf(CashCount(id("Cash"), typed))).save(store, today)

    private fun entries() = store.snapshot().entries.size

    @Test
    fun countingIsOfferedAWeekAfterRecordsStartAndAWeekAfterNotNow() {
        assertFalse(store.snapshot().coinCountOffered(date(7)))
        assertTrue(store.snapshot().coinCountOffered(date(8)))

        store.countAsked(date(8))

        assertFalse(store.snapshot().coinCountOffered(date(14)))
        assertTrue(store.snapshot().coinCountOffered(date(15)))
    }

    @Test
    fun aDifferenceIsOneCorrectionAndUndoTakesItAllBack() {
        val before = entries()

        val changes = count("800")

        assertEquals(800_00L, balance("Cash"))
        assertEquals(before + 1, entries())
        assertEquals(1, changes.filterIsInstance<Change>().size)
        val correction = store.snapshot().entries.map { it.transaction }.maxBy { it.id }.event
        assertEquals(-200_00L, (correction as Event.BalanceCorrection).change)
        assertEquals(today, store.settings().coinsAskedOn)
        assertEquals(Reaction.CoinsCounted, store.snapshot().reaction(changes, today))

        store.takeBack(changes, today)

        assertEquals(1_000_00L, balance("Cash"))
        assertEquals(before, entries())
        assertEquals(null, store.settings().coinsAskedOn)
    }

    @Test
    fun noDifferenceSavesNoCorrection() {
        val before = entries()

        val changes = count("1,000.00")

        assertEquals(before, entries())
        assertEquals(listOf(Marked(null, null, coins = true)), changes)
        assertEquals(today, store.settings().coinsAskedOn)
        assertEquals(Reaction.CoinsCounted, store.snapshot().reaction(changes, today))
    }

    @Test
    fun zeroSaysItIsEmptyAndABlankBoxIsNotCounted() {
        assertThrows(IllegalArgumentException::class.java) { count("") }
        assertEquals(1_000_00L, balance("Cash"))
        assertEquals(null, store.settings().coinsAskedOn)

        count("0")

        assertEquals(0L, balance("Cash"))
    }

    @Test
    fun daysAwayAreAskedAboutOnce() {
        assertFalse(store.snapshot().backAfterGap(date(4)))
        assertTrue(store.snapshot().backAfterGap(date(5)))

        store.skipGap(date(5))

        assertFalse(store.snapshot().backAfterGap(date(5)))
        assertFalse(store.snapshot().backAfterGap(date(25)))
        // An old expense typed in afterwards is part of the same days.
        store.add(date(3), Event.Expense(account("Cash"), account("Food"), 1_00), today = date(25))
        assertFalse(store.snapshot().backAfterGap(date(25)))

        // New days away, after an entry.
        store.add(date(25), Event.Expense(account("Cash"), account("Food"), 1_00), today = date(25))
        assertFalse(store.snapshot().backAfterGap(date(28)))
        assertTrue(store.snapshot().backAfterGap(date(29)))
    }

    @Test
    fun balancesTypedAgainBecomeUntrackedSpendingAndUndoAsksAgain() {
        val draft = CountDraft(
            listOf(CashCount(id("Cash"), ""), CashCount(id("BDO"), "4,500")),
            afterGap = true,
        )

        val changes = draft.save(store, today)

        assertEquals(1_000_00L, balance("Cash"))
        assertEquals(4_500_00L, balance("BDO"))
        assertEquals(1, changes.filterIsInstance<Change>().size)
        assertEquals(today, store.settings().gapAnsweredOn)
        // No cash was typed, so counting it is still open.
        assertEquals(null, store.settings().coinsAskedOn)
        assertEquals(null, store.snapshot().reaction(changes, today))

        store.takeBack(changes, today)

        assertEquals(5_000_00L, balance("BDO"))
        assertTrue(store.snapshot().backAfterGap(today))
    }

    @Test
    fun nothingIsSavedWhenOneAccountIsRefused() {
        val before = entries()

        assertThrows(IllegalArgumentException::class.java) {
            store.count(mapOf(id("Cash") to 500_00L, 999L to 1_00L), today)
        }

        assertEquals(before, entries())
        assertEquals(null, store.settings().coinsAskedOn)
    }
}
