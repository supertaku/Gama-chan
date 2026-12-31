package com.supertaku.gamachan.mascot

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.supertaku.gamachan.ui.rise
import java.time.LocalDate
import kotlinx.coroutines.delay

/** How long an answer or a reason stays before his line is about the day again. */
private const val ASIDE_MILLIS = 8_000L

/**
 * Gama-chan on Home. He talks about the day, answers what was just saved, and says why he is this size when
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
    LaunchedEffect(size, rest) {
        player.resize(size)
        player.restIn(rest)
    }

    val lines = remember(resources, today, jokes) { Lines(resources, today, jokes) }
    // A line with an amount in it is written again when amounts are hidden or shown.
    val day = remember(lines, mood, back, amountsHidden) { if (back) lines.say(Reaction.BackAfterGap) else lines.say(mood) }
    val fresh = answer?.takeIf { it.day == today }
    // The clip of the day plays when the tab is opened, and when he has something else to say about the day.
    // It does not play again when Home is seen again after a form, and an answer comes with a clip of its own.
    val entering = LocalEntrance.current
    var played by remember { mutableStateOf(if (entering) null else mood.kind to back) }
    LaunchedEffect(mood.kind, back) {
        if (played != mood.kind to back && fresh == null) day.clip?.let(player::play)
        played = mood.kind to back
    }

    var why by remember(amountsHidden) { mutableStateOf<Speech?>(null) }
    var taps by remember { mutableIntStateOf(0) }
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
        line = (aside ?: day).line,
        modifier = modifier,
        seated = true,
        aloud = aside != null,
        onTap = {
            sounds.play(Sound.MASCOT)
            why = lines.why(book.reach(today), player.stage.size)
            taps++
            player.play(Clip.POKED)
        },
    )
}

/** Gama-chan on the screen where pay that has arrived is split. */
@Composable
fun PaydayMascot(book: Book) {
    val resources = LocalResources.current
    val today = LocalDate.now()
    val speech = remember(resources, today, amountsHidden) {
        Lines(resources, today, book.mayJoke(today)).say(Reaction.PayArrived)
    }
    val player = remember { MascotPlayer(book.settings.mascot.size) }
    var played by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(player) {
        if (!played) speech.clip?.let(player::play)
        played = true
    }
    MascotSays(player, speech.line, color = MaterialTheme.colorScheme.primaryContainer)
}
