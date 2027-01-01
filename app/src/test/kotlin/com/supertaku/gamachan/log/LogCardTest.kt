package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Account
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.engine.Transaction
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the confirm card starts with, with and without past entries. */
class LogCardTest {

    private var lastId = 0L

    private fun AccountRow.account() = Account(id, kind)

    private fun entry(note: String, event: Event) = Entry(Transaction(++lastId, TODAY, event), note)

    private fun spent(note: String, from: AccountRow, category: AccountRow) =
        entry(note, Event.Expense(from.account(), category.account(), 100_00))

    private fun card(line: String, past: List<Entry> = emptyList()) =
        readLog(line, ACCOUNTS, past, TODAY).cards.single()

    /** The category that is offered first for something bought. */
    private fun usual(note: String, past: List<Entry> = emptyList()) =
        guessCategory(EntryType.EXPENSE, note, EntryDraft(date = 0).categoryChoices(ACCOUNTS), past)

    @Test
    fun withoutPastEntriesTheStarterListSaysWhatIsOfferedFirst() {
        for ((note, category) in listOf(
            "kape" to FOOD,
            "7-eleven" to FOOD,
            "jollibee" to FOOD,
            "milk tea" to FOOD,
            "pamasahe" to TRANSPORT,
            "meralco" to BILLS,
            "shopee" to SHOPPING,
        )) {
            assertEquals(note, category.id, usual(note))
        }
        assertNull(usual("grab jollibee"))
    }

    @Test
    fun whatWasBoughtIsOnlyAWord() {
        val past = listOf(spent("genshin", CASH, SHOPPING))
        for (line in listOf("jollibee 150", "- 500 Genshin", "meralco 2,000", "milk tea 120")) {
            val card = card(line, past)
            assertNull(line, card.draft.categoryId)
            assertFalse(line, card.categorySuggested)
        }
        // The account it is usually paid from is still offered.
        assertEquals(CASH.id, card("- 500 Genshin", past).draft.accountId)
    }

    @Test
    fun aCategoryNamedIsTakenAsTyped() {
        val card = card("food 250")

        assertEquals(FOOD.id, card.draft.categoryId)
        assertFalse(card.categorySuggested)
    }

    @Test
    fun aNamedCategoryBeatsThePast() {
        val past = listOf(spent("dog food", CASH, SHOPPING), spent("dog food", CASH, SHOPPING))

        assertEquals(FOOD.id, card("dog food 250", past).draft.categoryId)
    }

    @Test
    fun noMatchAndNoHistoryAsks() {
        val card = card("zzz 80")

        assertNull(card.draft.categoryId)
        assertNull(card.draft.accountId)
        assertEquals(listOf(Missing.ACCOUNT), card.missing(ACCOUNTS))
    }

    @Test
    fun theLastCategoryNamedIsTheOneMeant() {
        assertEquals(TRANSPORT.id, card("food transport 300").draft.categoryId)
        assertEquals(FOOD.id, card("jollibee transport food 300").draft.categoryId)
    }

    @Test
    fun pastNotesBeatTheStarterList() {
        val past = listOf(spent("coffee beans", BDO, SHOPPING))

        assertEquals(SHOPPING.id, usual("coffee", past))
    }

    @Test
    fun theWordsOfPastNotesAreCounted() {
        val past = listOf(
            spent("milk for baby", CASH, SHOPPING),
            spent("milk tea", CASH, FOOD),
            spent("milk tea with friends", CASH, FOOD),
        )

        assertEquals(FOOD.id, usual("milk tea", past))
    }

    @Test
    fun aTieInThePastAsks() {
        val past = listOf(spent("coffee", CASH, FOOD), spent("coffee", CASH, SHOPPING))

        assertNull(usual("coffee", past))
    }

    @Test
    fun theAccountUsuallyUsedForTheItemIsSuggested() {
        val past = listOf(
            spent("coffee", GCASH, FOOD),
            spent("coffee", GCASH, FOOD),
            spent("coffee", CASH, FOOD),
            // Later than the others, and for something else.
            spent("jeep", BDO, TRANSPORT),
        )
        val card = card("coffee 80", past)

        assertEquals(GCASH.id, card.draft.accountId)
        assertTrue(card.accountSuggested)
    }

    @Test
    fun theLastAccountIsNeverUsedQuietly() {
        val past = listOf(spent("coffee", GCASH, FOOD))

        // No past entry for this item.
        assertNull(card("bread 50", past).draft.accountId)
        // Nothing to say what the item is.
        assertNull(card("250", past).draft.accountId)
        // As many of each.
        assertNull(card("coffee 80", past + spent("coffee", CASH, FOOD)).draft.accountId)
    }

    @Test
    fun aTypedAccountIsNotASuggestion() {
        val card = card("coffee 80 Cash", listOf(spent("coffee", GCASH, FOOD)))

        assertEquals(CASH.id, card.draft.accountId)
        assertFalse(card.accountSuggested)
    }

    @Test
    fun ofTwoAccountsTheLastOneIsMeant() {
        val card = card("coffee 80 Cash BDO", listOf(spent("coffee", GCASH, FOOD)))

        assertEquals(BDO.id, card.draft.accountId)
    }

    @Test
    fun aCardPaymentSuggestsWhereItUsuallyComesFrom() {
        val past = listOf(entry("", Event.CardPayment(BDO.account(), VISA.account(), 100_00)))
        val card = card("transfer 500 Visa", past)

        assertEquals(BDO.id, card.draft.accountId)
        assertTrue(card.accountSuggested)
        assertNull(card("transfer 500 MariBank Credit", past).draft.accountId)
    }

    @Test
    fun aTransferGoesFromTheFirstToTheSecondUnlessTheWordsSay() {
        fun sides(line: String) = card(line).draft.let { it.accountId to it.toId }

        assertEquals(BDO.id to GCASH.id, sides("transfer 500 BDO GCash"))
        assertEquals(BDO.id to GCASH.id, sides("transfer 500 sa GCash galing BDO"))
        assertEquals(null to GCASH.id, sides("transfer 500 sa GCash"))
        assertEquals(BDO.id to null, sides("transfer 500 BDO"))
        assertEquals(null to VISA.id, sides("transfer 500 to Visa"))
    }

    @Test
    fun aTransferOutOfACardIsNeverTurnedRound() {
        val past = listOf(entry("", Event.Transfer(BDO.account(), CASH.account(), 100_00)))
        for ((line, to) in listOf(
            "transfer 500 from Visa to Cash" to CASH,
            "transfer 500 galing Visa sa GCash" to GCASH,
            "transfer 500 from Visa Cash" to CASH,
            "transfer 500 Visa to Cash" to CASH,
            "transfer 500 Visa Cash" to CASH,
        )) {
            val card = card(line, past)
            assertNull(line, card.draft.accountId)
            assertEquals(line, to.id, card.draft.toId)
            assertEquals(line, listOf(Missing.ACCOUNT), card.missing(ACCOUNTS))
        }
    }

    @Test
    fun aTransferIntoACardIsStillACardPayment() {
        for (line in listOf(
            "transfer 500 BDO to Visa",
            "transfer 500 to Visa from BDO",
            "transfer Visa 500 from BDO",
            "transfer 500 BDO Visa",
        )) {
            val draft = card(line).draft
            assertEquals(line, BDO.id, draft.accountId)
            assertEquals(line, VISA.id, draft.toId)
        }
    }

    @Test
    fun sweldoIsSalaryAndSuggestsTheUsualAccount() {
        val past = listOf(entry("", Event.Income(BDO.account(), SALARY.account(), 100_00)))
        val card = card("+ 15k salary", past)

        assertEquals(EntryType.INCOME, card.draft.type)
        assertEquals("15,000", card.draft.amount)
        assertEquals(SALARY.id, card.draft.categoryId)
        assertEquals(BDO.id, card.draft.accountId)
        assertTrue(card.accountSuggested)
    }

    @Test
    fun pickingOneOfSeveralNumbersTakesItOutOfTheNote() {
        val card = card("2 coffee 160")
        assertEquals("", card.draft.amount)

        val picked = card.pick(card.amounts[1])
        assertEquals("160", picked.draft.amount)
        assertEquals("2 coffee", picked.draft.note)

        // Changing the mind gives the other note.
        assertEquals("coffee 160", picked.pick(picked.amounts[0]).draft.note)

        // A note the owner wrote is left alone.
        val written = card.copy(draft = card.draft.copy(note = "latte"))
        assertEquals("latte", written.pick(written.amounts[1]).draft.note)
    }

    @Test
    fun aGuessIsMadeAgainWhenTheTypeChanges() {
        val past = listOf(spent("shirt", GCASH, SHOPPING))
        val card = card("shirt 300", past)
        assertEquals(GCASH.id, card.draft.accountId)

        val income = card.changed(card.draft.withType(EntryType.INCOME, ACCOUNTS), ACCOUNTS, past)
        assertNull(income.draft.accountId)
        assertNull(income.draft.categoryId)
        assertFalse(income.accountSuggested)

        val back = income.changed(income.draft.withType(EntryType.REFUND, ACCOUNTS), ACCOUNTS, past)
        assertEquals(GCASH.id, back.draft.accountId)
        assertNull(back.draft.categoryId)
    }

    @Test
    fun choosingWhereItGoesSuggestsWhereItComesFrom() {
        val past = listOf(entry("", Event.Transfer(BDO.account(), GCASH.account(), 100_00)))
        val card = card("transfer 500")
        assertNull(card.draft.accountId)

        val chosen = card.changed(card.draft.copy(toId = GCASH.id), ACCOUNTS, past)

        assertEquals(BDO.id, chosen.draft.accountId)
        assertTrue(chosen.accountSuggested)
    }

    @Test
    fun whatTheOwnerChoosesIsNoLongerASuggestion() {
        val past = listOf(spent("coffee", GCASH, FOOD))
        val card = card("coffee 80", past)

        val chosen = card.changed(card.draft.copy(accountId = CASH.id), ACCOUNTS, past)

        assertEquals(CASH.id, chosen.draft.accountId)
        assertFalse(chosen.accountSuggested)
    }
}
