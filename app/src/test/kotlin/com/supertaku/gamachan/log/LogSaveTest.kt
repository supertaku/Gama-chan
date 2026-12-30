package com.supertaku.gamachan.log

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Several entries are saved together, all of them or none. */
@RunWith(RobolectricTestRunner::class)
class LogSaveTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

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
                NewAccount("Visa", AccountKind.CREDIT_CARD, 300_00, forSpending = false),
            ),
            PaySchedule.DEFAULT,
            TODAY,
        )
    }

    @After
    fun close() = database.close()

    private fun cards(text: String) = readLog(text, store.accounts(), emptyList(), TODAY).cards

    /** Entries after the three opening balances of setup. */
    private fun added() = store.ledger().transactions.drop(3)

    @Test
    fun severalEntriesAreSavedInTheOrderTyped() {
        cards("food 80 Cash; paid Visa 200 from BDO\nlipat 500 BDO sa Cash").save(store, TODAY)

        val events = added().map { it.event }
        assertEquals(3, events.size)
        assertEquals(80_00L, (events[0] as Event.Expense).amount)
        assertEquals(200_00L, (events[1] as Event.CardPayment).amount)
        assertEquals(500_00L, (events[2] as Event.Transfer).amount)
    }

    @Test
    fun oneRefusedEntryStopsThemAllAndSaysWhichOne() {
        val cards = cards("food 80 Cash; food 0 Cash")

        val refusal = assertThrows(IllegalArgumentException::class.java) { cards.save(store, TODAY) }

        assertEquals("Entry 2: The amount must be more than zero", refusal.message)
        assertEquals(emptyList<Any>(), added())
        // The id given to the first entry is taken back too.
        cards("food 50 Cash").save(store, TODAY)
        assertEquals(4L, added().single().id)
    }

    @Test
    fun aDateAheadIsRefused() {
        val card = cards("food 80 Cash").single()
        val ahead = card.copy(draft = card.draft.copy(date = TODAY.plusDays(1).toEpochDay()))

        val refusal = assertThrows(IllegalArgumentException::class.java) { listOf(card, ahead).save(store, TODAY) }

        assertEquals("Entry 2: The date cannot be in the future", refusal.message)
        assertEquals(emptyList<Any>(), added())
    }

    @Test
    fun oneEntryIsRefusedInTheEnginesOwnWords() {
        val refusal = assertThrows(IllegalArgumentException::class.java) {
            cards("food 0 Cash").save(store, TODAY)
        }

        assertEquals("The amount must be more than zero", refusal.message)
    }
}
