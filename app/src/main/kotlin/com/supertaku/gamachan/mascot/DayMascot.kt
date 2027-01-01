package com.supertaku.gamachan.mascot

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalResources
import com.supertaku.gamachan.Answer
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.home.Home
import com.supertaku.gamachan.ui.LocalEntrance
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.amountsHidden
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.delay

/** How long an answer or a reason stays before his line is about the day again. */
private const val ASIDE_MILLIS = 8_000L

/** Counts taps on him that come one soon after the other. */
internal class Pokes {
    private var last = 0L
    private var count = 0

    /** Whether the one at [now] is one too many. Then the count starts again. */
    fun add(now: Long): Boolean {
        count = if (now - last > POKE_MILLIS) 1 else count + 1
        last = now
        return (count == TOO_MANY).also { if (it) count = 0 }
    }

    private companion object {
        const val POKE_MILLIS = 1_500L
        const val TOO_MANY = 5
    }
}

/**
 * Gama-chan on Home. He talks about the day and what he noticed, one thing for each tap on his bubble, answers what was just saved, and says why he is this size when
 * tapped. One line at a time: the last thing asked of him wins. With [back] the owner has been away, and that
 * is what he says about the day.
 */
@Composable
fun DayMascot(
    book: Book,
    home: Home,
    today: LocalDate,
    answer: Answer?,
    onAnswered: (Int) -> Unit,
    back: Boolean = false,
    /** Something is being typed below. He watches it. */
    typing: Boolean = false,
    /** The day each thing he noticed was said last, and where that is kept. */
    noticed: () -> Map<String, Long> = { emptyMap() },
    onNoticed: (String, LocalDate) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val sounds = LocalSounds.current
    val mood = remember(home, today) { book.mood(home, today) }
    val quiet = remember(book, today) { book.isQuiet(today) }
    val jokes = remember(book, today) { book.mayJoke(today) }
    val size = book.settings.mascot.size
    val rest = if (quiet) Clip.QUIET else Clip.IDLE
    val player = remember { MascotPlayer(size, rest) }
    player.jokes = jokes
    LaunchedEffect(size, rest) {
        player.resize(size)
        player.restIn(rest)
    }

    val lines = remember(resources, today, jokes) { Lines(resources, today, jokes) }
    // A line with an amount in it is written again when amounts are hidden or shown.
    val day = remember(lines, mood, back, amountsHidden) { if (back) lines.say(Reaction.BackAfterGap) else lines.say(mood) }
    val notices = remember(book, today) { book.notices(today, noticed()) }
    // Pay and bills that need the owner come before what he noticed, and a calm day after it.
    val first = if (back || mood.needsYou) 0 else notices.size
    var turn by remember(today, notices.map { it.key }, first) { mutableIntStateOf(0) }
    val all = notices.size + 2
    val notice = when {
        turn == all - 1 || turn == first -> null
        else -> notices[if (turn > first) turn - 1 else turn]
    }
    val now = remember(lines, notice, day, turn, all) {
        when {
            notice != null -> lines.say(notice)
            turn == all - 1 -> lines.end()
            else -> day.line
        }
    }
    LaunchedEffect(notice?.key) { notice?.let { onNoticed(it.key, today) } }
    val fresh = answer?.takeIf { it.day == today }
    // The clip of the day plays when the tab is opened, and when he has something else to say about the day.
    // It does not play again when Home is seen again after a form, and an answer comes with a clip of its own.
    val entering = LocalEntrance.current
    var played by remember { mutableStateOf(if (entering) null else mood.kind to back) }
    LaunchedEffect(mood.kind, back) {
        if (played != mood.kind to back && fresh == null) greeting(day.clip, LocalTime.now().hour)?.let(player::play)
        played = mood.kind to back
    }

    LaunchedEffect(typing) { if (typing) player.play(Clip.WATCH) }

    var why by remember(amountsHidden) { mutableStateOf<Speech?>(null) }
    var asked by remember { mutableIntStateOf(0) }
    var taps by remember { mutableIntStateOf(0) }
    val pokes = remember { Pokes() }
    val accessibility = LocalAccessibilityManager.current
    // Someone who needs more time to read gets it.
    fun time() = accessibility?.calculateRecommendedTimeoutMillis(ASIDE_MILLIS, containsText = true) ?: ASIDE_MILLIS

    val said = remember(resources, fresh, jokes, amountsHidden) {
        fresh?.let { Lines(resources, today, jokes, turn = it.number).say(it.reaction) }
    }
    LaunchedEffect(fresh?.number) {
        val number = fresh?.number ?: return@LaunchedEffect
        why = null
        said?.clip?.let(player::play)
        try {
            delay(time())
        } finally {
            // Leaving Home counts as heard, so that it is not said a second time.
            onAnswered(number)
        }
    }
    LaunchedEffect(taps) {
        if (why != null) {
            delay(time())
            why = null
        }
    }

    val aside = why ?: said
    MascotSays(
        player = player,
        line = aside?.line ?: now,
        dots = Dots(turn, all - 1).takeIf { aside == null && notices.isNotEmpty() },
        onNext = {
            sounds.play(Sound.MASCOT)
            // After an answer comes what he was saying.
            if (why == null) turn = (turn + 1) % all
            why = null
            asked++
        },
        modifier = modifier,
        seated = true,
        aloud = aside != null || asked > 0,
        onTap = {
            sounds.play(Sound.MASCOT)
            val many = pokes.add(SystemClock.uptimeMillis())
            why = if (many) lines.dizzy() else lines.why(book.reach(today), player.stage.size)
            taps++
            why?.clip?.let(player::play)
        },
        onHold = {
            sounds.play(Sound.MASCOT)
            lines.squeezed()?.let {
                why = it
                taps++
            }
            player.play(Clip.SQUISH)
        },
    )
}
