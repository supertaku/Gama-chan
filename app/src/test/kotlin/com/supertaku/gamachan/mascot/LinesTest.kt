package com.supertaku.gamachan.mascot

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.mascot.MascotBook.Companion.PAYDAY
import com.supertaku.gamachan.mascot.MascotBook.Companion.TODAY
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** His words: the right ones, with every value filled in, and no joke where there may be none. */
@RunWith(RobolectricTestRunner::class)
class LinesTest {

    private val resources: Resources = ApplicationProvider.getApplicationContext<GamachanApplication>().resources

    private fun lines(jokes: Boolean = true, turn: Int = 0) = Lines(resources, TODAY, jokes, turn)

    private val kuryente = NextDue("Kuryente", 1, TODAY.plusDays(1))
    private val comfortable = Mood.Day(Feel.COMFORTABLE, 226_00, little = true, next = kuryente, serious = false)

    private val moods = listOf(
        Mood.PayExpected(true), Mood.PayExpected(false), Mood.Quiet, Mood.GetReady(PAYDAY),
        Mood.Overdue(1, "Kuryente"), Mood.Overdue(2, null),
        Mood.BillsSoon(3, TODAY), Mood.BillsSoon(3, TODAY.plusDays(1)), Mood.BillsSoon(3, TODAY.plusDays(2)),
        comfortable, comfortable.copy(serious = true), comfortable.copy(spent = 0, next = null),
        comfortable.copy(feel = Feel.FAIR, little = false),
        comfortable.copy(feel = Feel.TIGHT, next = NextDue("Kuryente", 0, TODAY)),
        comfortable.copy(feel = Feel.UNKNOWN, next = NextDue("Kuryente", 3, TODAY.plusDays(3))),
    )

    private val reactions = listOf(
        Reaction.BigPurchase(2_400_00, "Shopping", 310_00, PAYDAY),
        Reaction.MoneyBack(1_000_00, mayJoke = true), Reaction.MoneyBack(1_000_00, mayJoke = false),
        Reaction.GoalReached("Laptop", 1_000_00),
        Reaction.Logged(1), Reaction.Logged(3), Reaction.Logged(1, 80_00, "Food"),
        Reaction.Logged(1, 80_00, "Food", left = 180_00), Reaction.Logged(1, 80_00, "Food", left = -50_00),
        Reaction.PayArrived, Reaction.BackAfterGap, Reaction.CoinsCounted,
        Reaction.BillPaid("Internet", mayJoke = true), Reaction.BillPaid("Visa", mayJoke = false), Reaction.LoanDone("Ben"),
    )

    private val reaches = listOf(
        Reach.Learning(5), Reach.NoPayday, Reach.Short(PAYDAY),
        Reach.Share(125, PAYDAY), Reach.Share(70, PAYDAY), Reach.Share(20, PAYDAY),
    )

    /** Everything he can say, in every variation. */
    private fun all(jokes: Boolean): List<String> = (0 until 6).flatMap { turn ->
        val his = lines(jokes, turn)
        moods.map { his.say(it).line } + reactions.map { his.say(it).line } +
            reaches.flatMap { reach -> MascotSize.entries.map { his.why(reach, it).line } }
    }

    @Test
    fun theLinesOfTheSpec() {
        assertEquals("I'm full! Only ₱226 today. Kuryente is due tomorrow.", lines().say(comfortable).line)
        assertEquals(
            "Slowly for now. ₱226 so far today. Kuryente is due tomorrow.",
            lines().say(comfortable.copy(feel = Feel.TIGHT)).line,
        )
        assertEquals("Bills come first for now. Payday is Jan 15.", lines().say(Mood.GetReady(PAYDAY)).line)
        assertEquals(
            "Bills due by Saturday: 3. Shall we take a look?",
            lines().say(Mood.BillsSoon(3, TODAY.plusDays(2))).line,
        )
        assertEquals(
            "Aray ko po! ₱2,400 on Shopping. We still have ₱310 a day until Jan 15.",
            lines().say(reactions[0]).line,
        )
        assertEquals("Yay! ₱1,000 came back.", lines().say(reactions[1]).line)
        assertEquals("Noted. ₱180 left in the Food budget.", lines().say(reactions[7]).line)
        assertEquals("Payday! Well earned.", lines().say(Reaction.PayArrived).line)
        assertEquals("Welcome back! Just type the balances and we carry on.", lines().say(Reaction.BackAfterGap).line)
    }

    @Test
    fun arayIsSaidOnlyForABigPurchase() {
        val big = reactions[0]
        for (turn in 0 until 6) {
            assertTrue(lines(turn = turn).say(big).line.startsWith("Aray ko po!"))
            assertFalse(lines(jokes = false, turn = turn).say(big).line.contains("Aray"))
        }
        val others = reactions.drop(1).map { lines().say(it).line } + moods.map { lines().say(it).line } +
            reaches.flatMap { reach -> MascotSize.entries.map { lines().why(reach, it).line } }
        assertEquals(emptyList<String>(), others.filter { "Aray" in it })
    }

    @Test
    fun mutedHeStillSaysTheUsefulPart() {
        val muted = lines(jokes = false)
        assertEquals("Only ₱226 today. Kuryente is due tomorrow.", muted.say(comfortable).line)
        assertEquals(
            "₱2,400 on Shopping. We still have ₱310 a day until Jan 15.",
            muted.say(reactions[0]).line,
        )
        assertEquals(Clip.ENTRY_LOGGED, muted.say(reactions[0]).clip)
        assertEquals("Noted. ₱1,000 came back.", muted.say(reactions[1]).line)
        val jokes = listOf("Aray", "Yay", "Hop!", "full!", "pocket", "at ease")
        assertEquals(emptyList<String>(), all(jokes = false).filter { line -> jokes.any { it in line } })
    }

    @Test
    fun aSeriousDayAndASeriousRefundAreNotJokedAbout() {
        assertEquals(
            "Only ₱226 today. Kuryente is due tomorrow.",
            lines().say(comfortable.copy(serious = true)).line,
        )
        assertEquals("Noted. ₱1,000 came back.", lines().say(reactions[2]).line)
    }

    @Test
    fun everyLineIsFilledInAndShort() {
        (all(jokes = true) + all(jokes = false)).forEach { line ->
            assertFalse(line, "$" in line || line.isBlank() || "  " in line || "null" in line)
            assertTrue(line, line.length <= 120)
        }
    }

    @Test
    fun theLineOnHomeNeverSaysWhatIsLeftPerDay() {
        (0 until 6).forEach { turn ->
            moods.forEach { assertFalse("a day" in lines(turn = turn).say(it).line) }
        }
    }

    @Test
    fun theReasonForHisSizeFitsTheSizeHeHas() {
        fun why(reach: Reach, now: MascotSize) = lines().why(reach, now).line

        assertTrue(why(Reach.Share(125, PAYDAY), MascotSize.ROUND).startsWith("I'm round"))
        assertTrue("70%" in why(Reach.Share(70, PAYDAY), MascotSize.NORMAL))
        assertTrue(why(Reach.Share(20, PAYDAY), MascotSize.SLIM).startsWith("I'm slim for now"))
        assertTrue("day 5 of 14" in why(Reach.Learning(5), MascotSize.NORMAL))
        // Still on his way.
        assertTrue("rounder" in why(Reach.Share(125, PAYDAY), MascotSize.NORMAL))
        assertTrue("slimmer" in why(Reach.Short(PAYDAY), MascotSize.ROUND))
        assertEquals(Clip.POKED, lines().why(Reach.NoPayday, MascotSize.SLIM).clip)
    }

    @Test
    fun theSameTurnGivesTheSameWords() {
        assertEquals(lines(turn = 4).say(comfortable), lines(turn = 4).say(comfortable))
        assertTrue((0 until 3).map { lines(turn = it).say(comfortable).line }.distinct().size > 1)
    }
}
