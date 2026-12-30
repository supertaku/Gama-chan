package com.supertaku.gamachan.entry

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.data.GamachanDatabase
import com.supertaku.gamachan.data.NewAccount
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.lowered
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.save
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Cash of 1,000 on Jan 1, counted as 800 on Jan 8: 200 found missing. */
@RunWith(RobolectricTestRunner::class)
class CorrectionOfferTest {

    private lateinit var database: GamachanDatabase
    private lateinit var store: Store

    private val today = date(10)

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, GamachanDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = Store(database)
        store.finishSetup(
            listOf(NewAccount("Cash", AccountKind.CASH, 1_000_00, forSpending = true)),
            PaySchedule.DEFAULT,
            date(1),
        )
        store.count(mapOf(id("Cash") to 800_00L), date(8))
    }

    @After
    fun close() = database.close()

    private fun date(day: Int) = LocalDate.of(2027, 1, day)

    private fun id(name: String) = store.accounts().first { it.name == name }.id

    private fun cash() = store.snapshot().run { balance(accounts.first { it.name == "Cash" }) }

    private fun corrections() =
        store.snapshot().entries.mapNotNull { (it.transaction.event as? Event.BalanceCorrection)?.change }

    private fun expense(amount: String, day: Int = 7) = EntryDraft(
        date = date(day).toEpochDay(),
        amount = amount,
        accountId = id("Cash"),
        categoryId = id("Food"),
    )

    // With the switch turned on, when one is offered.
    private fun EntryDraft.agreed() = copy(lowerCorrectionId = store.snapshot().correctionAfter(this)?.transaction?.id)

    @Test
    fun itIsOfferedForAnExpenseFromBeforeTheCountAndNotForOneAfter() {
        val book = store.snapshot()

        assertEquals(date(8), book.correctionAfter(expense("150"))?.transaction?.date)
        assertEquals(date(8), book.correctionAfter(expense("150", day = 8))?.transaction?.date)
        assertNull(book.correctionAfter(expense("150", day = 9)))
        assertNull(book.correctionAfter(expense("150").copy(type = EntryType.INCOME)))
    }

    @Test
    fun nothingChangesUnlessItIsAgreedTo() {
        expense("150").save(store, today)

        assertEquals(650_00L, cash())
        assertEquals(listOf(-200_00L), corrections())
    }

    @Test
    fun theCorrectionIsLoweredWithTheEntryAndBothAreUndone() {
        val changes = expense("150").agreed().save(store, today)

        assertEquals(800_00L, cash())
        assertEquals(listOf(-50_00L), corrections())

        store.takeBack(changes, today)

        assertEquals(800_00L, cash())
        assertEquals(listOf(-200_00L), corrections())
        assertEquals(2, store.snapshot().entries.size)
    }

    @Test
    fun aCorrectionThatComesToNothingIsRemovedAndUndoBringsItBack() {
        val changes = expense("200").agreed().save(store, today)

        assertEquals(800_00L, cash())
        assertEquals(emptyList<Long>(), corrections())

        store.takeBack(changes, today)

        assertEquals(800_00L, cash())
        assertEquals(listOf(-200_00L), corrections())
    }

    @Test
    fun twoEntriesCountedByOneCorrectionLowerItOnce() {
        val cards = listOf(LogCard(expense("150").agreed()), LogCard(expense("100").agreed()))

        val changes = cards.save(store, today)

        assertEquals(800_00L, cash())
        // 200 was missing and 250 turns out to have been spent, so 50 was extra.
        assertEquals(listOf(50_00L), corrections())

        store.takeBack(changes, today)

        assertEquals(listOf(-200_00L), corrections())
        assertEquals(800_00L, cash())
    }

    @Test
    fun aChoiceMadeForAnotherDateIsNotApplied() {
        val moved = expense("150").agreed().copy(date = date(9).toEpochDay())

        moved.save(store, today)

        assertEquals(listOf(-200_00L), corrections())
    }

    @Test
    fun whatUndoKeepsThroughARotationIsEnough() {
        val changes = expense("200").agreed().save(store, today)
        val kept = changes.mapNotNull { it.lowered() }
        val entries = changes.filter { it.before == null }

        store.takeBack(entries + kept.map { it.toChange() }, today)

        assertEquals(800_00L, cash())
        assertEquals(listOf(-200_00L), corrections())
    }
}
