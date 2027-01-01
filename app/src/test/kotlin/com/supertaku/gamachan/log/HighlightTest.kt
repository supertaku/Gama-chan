package com.supertaku.gamachan.log

import com.supertaku.gamachan.entry.EntryType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Which words are highlighted, and what happens to one made plain text. */
class HighlightTest {

    private fun marks(text: String, plain: List<Span> = emptyList()) =
        highlights(text, plain, ACCOUNTS, TODAY).map { text.substring(it.span.start, it.span.end) to it.meaning }

    /** The place of the first [word] in [text]. */
    private fun place(text: String, word: String) = text.indexOf(word).let { Span(it, it + word.length) }

    private fun card(text: String, vararg plain: String) =
        readLog(text, ACCOUNTS, emptyList(), TODAY, plain.map { place(text, it) }).cards.single()

    @Test
    fun eachKindOfWordIsMarkedWhereItIs() {
        assertEquals(
            listOf(
                "-" to Meaning.ACTION,
                "P 250" to Meaning.AMOUNT,
                "food" to Meaning.CATEGORY,
                "kahapon" to Meaning.DATE,
                "MariBank Credit" to Meaning.ACCOUNT,
            ),
            marks("- P 250 food kahapon gamit MariBank Credit"),
        )
        assertEquals(listOf("Sep 5" to Meaning.DATE, "80 pesos" to Meaning.AMOUNT), marks("Sep 5 kape 80 pesos"))
    }

    @Test
    fun theSecondAndLaterEntriesAreMarkedWhereTheyAre() {
        val text = "  coffee 80 ;bread 50\n jeep 15"

        assertEquals(
            listOf(place(text, "80"), place(text, "50"), place(text, "15")),
            highlights(text, emptyList(), ACCOUNTS, TODAY).map { it.span },
        )
    }

    @Test
    fun aWordThatIsTheActionAndACategoryIsMarkedOnce() {
        assertEquals(listOf("+" to Meaning.ACTION, "15000" to Meaning.AMOUNT, "salary" to Meaning.ACTION), marks("+ 15000 salary"))
    }

    @Test
    fun aCategoryTheEntryCannotUseIsNotMarked() {
        assertEquals(listOf("transfer" to Meaning.ACTION, "500" to Meaning.AMOUNT), marks("transfer 500 food"))
    }

    @Test
    fun aPlainWordMeansNothingAndStaysInTheNote() {
        val text = "transfer lunch 150 visa"
        assertEquals(EntryType.TRANSFER, card(text).draft.type)

        val plain = card(text, "transfer")

        assertEquals(EntryType.EXPENSE, plain.draft.type)
        assertEquals(VISA.id, plain.draft.accountId)
        assertEquals("transfer lunch", plain.draft.note)
        assertEquals(listOf("150" to Meaning.AMOUNT, "visa" to Meaning.ACCOUNT), marks(text, listOf(place(text, "transfer"))))
    }

    @Test
    fun aPlainAccountIsNotReadAsAShorterName() {
        val text = "coffee 80 MariBank Credit"

        val card = card(text, "MariBank Credit")

        assertNull(card.draft.accountId)
        assertEquals("coffee MariBank Credit", card.draft.note)
    }

    @Test
    fun aPlainDateMeansToday() {
        val card = card("lunch 80 on Monday", "Monday")

        assertEquals(TODAY.toEpochDay(), card.draft.date)
        assertEquals("lunch on Monday", card.draft.note)
    }

    @Test
    fun aPlainNumberIsKeptInTheNote() {
        val card = card("2 coffee 160", "2")

        assertEquals("160", card.draft.amount)
        assertEquals("2 coffee", card.draft.note)
        assertEquals(emptyList<AmountChoice>(), card.amounts)
        // The only number made plain leaves the amount to be typed.
        assertEquals("", card("coffee 80", "80").draft.amount)
    }

    @Test
    fun aPlainWordAtAnEndOfTheNoteIsNotTrimmed() {
        assertEquals("kape sa", card("80 kape sa", "sa").draft.note)
    }

    @Test
    fun aPlainCategoryIsNotGuessedFrom() {
        val card = card("food 250", "food")

        assertNull(card.draft.categoryId)
        assertEquals("food", card.draft.note)
        // Nor again when the card is changed.
        val changed = card.changed(card.draft.withType(EntryType.REFUND, ACCOUNTS), ACCOUNTS, emptyList())
        assertNull(changed.draft.categoryId)
    }

    @Test
    fun typingElsewhereKeepsAWordPlain() {
        val typed = Typed("bayad 150").toggle(Span(0, 5))

        assertEquals(listOf(Span(0, 5)), typed.edit("bayad 150 visa").plain)
        assertEquals(listOf(Span(4, 9)), typed.edit("ang bayad 150").plain)
        assertEquals(listOf(Span(0, 5)), typed.edit("bayad 15").plain)
    }

    @Test
    fun changingThePlainWordHasItReadAgain() {
        val typed = Typed("bayad 150").toggle(Span(0, 5))

        assertEquals(emptyList<Span>(), typed.edit("bayads 150").plain)
        assertEquals(emptyList<Span>(), typed.edit("baya 150").plain)
        assertEquals(emptyList<Span>(), typed.edit("150").plain)
        assertEquals(emptyList<Span>(), Typed("coffee 8").toggle(Span(7, 8)).edit("coffee 80").plain)
    }

    @Test
    fun aSecondTapHasItReadAgain() {
        val typed = Typed("bayad 150").toggle(Span(6, 9)).toggle(Span(0, 5))

        assertEquals(listOf(Span(0, 5), Span(6, 9)), typed.plain)
        assertEquals(listOf(Span(6, 9)), typed.toggle(Span(0, 5)).plain)
    }
}
