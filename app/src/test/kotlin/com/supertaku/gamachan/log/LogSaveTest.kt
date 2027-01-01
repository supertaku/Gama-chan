package com.supertaku.gamachan.log

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.addAccount
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.entry.toDraft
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
        cards("food 80 Cash; transfer 200 Visa from BDO\ntransfer 500 BDO sa Cash").save(store, TODAY)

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
    fun undoRemovesEverythingJustSaved() {
        val before = store.ledger().transactions
        val saved = cards("food 80 Cash; transfer 200 Visa from BDO\ntransfer 500 BDO sa Cash").save(store, TODAY)
        assertEquals(3, saved.size)

        store.takeBack(saved, TODAY)

        assertEquals(before, store.ledger().transactions)
    }

    @Test
    fun undoPutsAChangedEntryBackAsItWas() {
        val id = cards("yesterday kape 80 Cash").save(store, TODAY).single().id
        val old = store.entry(id)
        val draft = old.toDraft()!!.copy(
            amount = "95",
            date = TODAY.toEpochDay(),
            note = "latte",
            accountId = store.accounts().first { it.name == "Visa" }.id,
        )

        val change = draft.save(store, TODAY).single()
        assertEquals(old, change.before)
        store.takeBack(listOf(change), TODAY)

        assertEquals(old, store.entry(id))
    }

    @Test
    fun undoIsAllOrNothingWhenTheEngineRefuses() {
        val ben = store.addAccount(AccountKind.OWES_ME, "Ben")
        val cash = store.accounts().first { it.name == "Cash" }.let { Account(it.id, it.kind) }
        val lent = store.add(TODAY, Event.Lend(cash, ben, 500_00), today = TODAY)
        val coffee = cards("food 80 Cash").save(store, TODAY)
        store.add(TODAY, Event.Collect(cash, ben, 500_00), today = TODAY)
        val before = store.ledger().transactions

        // Removing the loan now would leave its collection with nothing to collect.
        val refusal = assertThrows(IllegalArgumentException::class.java) {
            store.takeBack(listOf(Change(lent.id)) + coffee, TODAY)
        }

        assertEquals("That would take a loan below zero. Fix the later payment first.", refusal.message)
        // The coffee, which came off first, is back.
        assertEquals(before, store.ledger().transactions)
    }

    @Test
    fun oneEntryIsRefusedInTheEnginesOwnWords() {
        val refusal = assertThrows(IllegalArgumentException::class.java) {
            cards("food 0 Cash").save(store, TODAY)
        }

        assertEquals("The amount must be more than zero", refusal.message)
    }
}
