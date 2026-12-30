package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.entry.EntryType
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which entries are offered as usual ones. */
class UsualTest {

    private var lastId = 0L

    private fun AccountRow.account() = Account(id, kind)

    private fun entry(note: String, event: Event, date: LocalDate = TODAY) =
        Entry(Transaction(++lastId, date, event), note)

    private fun coffee(
        date: LocalDate = TODAY,
        from: AccountRow = CASH,
        amount: Long = 80_00,
        note: String = "coffee",
        category: AccountRow = FOOD,
    ) = entry(note, Event.Expense(from.account(), category.account(), amount), date)

    private fun usual(entries: List<Entry>) = usualEntries(entries, TODAY)

    @Test
    fun threeTimesMakesAUsualEntryDatedToday() {
        val entries = List(3) { coffee(TODAY.minusDays(it + 1L)) }

        val draft = usual(entries).single()

        assertNull(draft.id)
        assertEquals(TODAY.toEpochDay(), draft.date)
        assertEquals(EntryType.EXPENSE, draft.type)
        assertEquals("80.00", draft.amount)
        assertEquals(CASH.id, draft.accountId)
        assertEquals(FOOD.id, draft.categoryId)
        assertEquals("coffee", draft.note)
    }

    @Test
    fun twiceIsNotEnoughAndEveryPartHasToMatch() {
        val entries = listOf(
            coffee(),
            coffee(),
            coffee(from = GCASH),
            coffee(amount = 90_00),
            coffee(note = "latte"),
            entry("coffee", Event.Income(CASH.account(), SALARY.account(), 80_00)),
        )

        assertEquals(emptyList<Any>(), usual(entries))
    }

    @Test
    fun theNoteCountsWhateverItsCapitals() {
        val entries = listOf(coffee(note = "Coffee"), coffee(note = "coffee "), coffee())

        assertEquals(1, usual(entries).size)
    }

    @Test
    fun onlyTheLast60DaysCount() {
        val old = listOf(coffee(), coffee(), coffee(TODAY.minusDays(60)))
        assertEquals(emptyList<Any>(), usual(old))

        assertEquals(1, usual(listOf(coffee(), coffee(), coffee(TODAY.minusDays(59)))).size)
    }

    @Test
    fun atMostFourTheMostOftenFirst() {
        val entries = listOf("a" to 3, "b" to 5, "c" to 4, "d" to 6, "e" to 3).flatMap { (note, times) ->
            List(times) { coffee(TODAY.minusDays(if (note == "a") 2 else 1), note = note) }
        }

        // "a" and "e" are as many, and "e" is the later.
        assertEquals(listOf("d", "b", "c", "e"), usual(entries).map { it.note })
    }

    @Test
    fun theCategoryUsedMostIsKept() {
        val entries = listOf(
            coffee(TODAY.minusDays(3)),
            coffee(TODAY.minusDays(2)),
            coffee(TODAY.minusDays(1), category = SHOPPING),
        )

        assertEquals(FOOD.id, usual(entries).single().categoryId)
    }

    @Test
    fun aCardPaymentCanBeUsualAndKeepsWhereItGoes() {
        val entries = List(3) { entry("", Event.CardPayment(BDO.account(), VISA.account(), 500_00)) } +
            List(2) { entry("", Event.CardPayment(BDO.account(), MARIBANK_CREDIT.account(), 500_00)) }

        val draft = usual(entries).single()

        assertEquals(EntryType.TRANSFER, draft.type)
        assertEquals(BDO.id to VISA.id, draft.accountId to draft.toId)
    }

    @Test
    fun openingBalancesAreNeverUsual() {
        val entries = List(3) { entry("", Event.OpeningBalance(CASH.account(), 100_00)) }

        assertEquals(emptyList<Any>(), usual(entries))
    }
}
