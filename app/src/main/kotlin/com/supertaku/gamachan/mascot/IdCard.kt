package com.supertaku.gamachan.mascot

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.ui.FittedBalance
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.formatCount
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.idCard
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.sewn
import java.time.format.DateTimeFormatter
import java.util.Locale

/** His ID card, and on it all that he and the owner have done so far. */
@Composable
fun IdScreen(book: Book, onClose: () -> Unit) {
    val today = currentDay()
    val together = remember(book, today) { book.together(today) }
    FormScreen(
        title = stringResource(R.string.id_title),
        tag = "screen_Id",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        IdCard(together, book.settings.mascot.size, Modifier.rise(0))
        Text(
            stringResource(R.string.id_note),
            Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private val Corners = RoundedCornerShape(22.dp)

// Where the window for his picture is on the card, in pixels of it. See art/cards/gama.py.
private const val WIDE = 1320f
private const val WINDOW_LEFT = 64f
private const val WINDOW_TOP = 210f
private const val WINDOW_WIDE = 408f
private const val WINDOW_HIGH = 470f

private val Faint = Color.White.copy(alpha = 0.9f)

@Composable
internal fun IdCard(together: Together, size: MascotSize, modifier: Modifier = Modifier) {
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .floating(Corners, Color.Transparent)
            .clip(Corners)
            .idCard()
            .testTag("id_card"),
    ) {
        val pixel = maxWidth / WIDE
        Portrait(
            size,
            Modifier
                .padding(start = pixel * WINDOW_LEFT, top = pixel * WINDOW_TOP)
                .size(pixel * WINDOW_WIDE, pixel * WINDOW_HIGH),
        )
        Column(Modifier.padding(horizontal = pixel * WINDOW_LEFT)) {
            Box(Modifier.heightIn(min = pixel * WINDOW_TOP), Alignment.CenterStart) {
                Text(
                    stringResource(R.string.id_heading),
                    Modifier.padding(end = 64.dp),
                    style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 1.6.sp),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Column(
                Modifier
                    .padding(start = pixel * (WINDOW_WIDE + 52))
                    .heightIn(min = pixel * WINDOW_HIGH),
                verticalArrangement = Arrangement.SpaceEvenly,
            ) {
                Fact(R.string.id_name, stringResource(R.string.app_name))
                Fact(R.string.id_job, stringResource(R.string.id_job_his))
                Fact(
                    R.string.id_since,
                    together.since.format(DATE),
                    pluralStringResource(R.plurals.id_days, together.days.toInt(), formatCount(together.days)),
                    Modifier.testTag("id_since"),
                )
            }
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(4.dp).sewn(Thread))
            Spacer(Modifier.height(16.dp))
            Totals(together)
            Spacer(Modifier.height(20.dp))
        }
    }
}

/** His picture in the window. A tap pokes him, as anywhere else. */
@Composable
private fun Portrait(size: MascotSize, modifier: Modifier) {
    val player = remember { MascotPlayer(size) }
    val sounds = LocalSounds.current
    LaunchedEffect(player) { player.play(Clip.WELCOME_BACK) }
    Box(modifier.clip(RoundedCornerShape(12.dp)), Alignment.BottomCenter) {
        MascotPicture(
            player.stage,
            player::ended,
            Modifier
                .size(118.dp)
                .clearAndSetSemantics {}
                .clickable(remember { MutableInteractionSource() }, null) {
                    sounds.play(Sound.MASCOT)
                    player.play(Clip.POKED)
                },
        )
    }
}

@Composable
private fun Fact(@StringRes label: Int, value: String, more: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) {}) {
        Text(stringResource(label), style = small(), color = Faint)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = Color.White)
        if (more != null) Text(more, style = small(), color = Faint)
    }
}

@Composable
private fun Totals(together: Together) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        // The amount may be long, and so is the last label: each has a row of its own.
        Total(formatPesos(together.moneyIn), R.string.id_money_in, "id_money_in", MaterialTheme.typography.headlineMedium)
        Pair(
            { Total(formatCount(together.billsPaid.toLong()), R.string.id_bills, "id_bills") },
            { Total(formatCount(together.paydays.toLong()), R.string.id_paydays, "id_paydays") },
        )
        Pair(
            { Total(formatCount(together.goals.toLong()), R.string.id_goals, "id_goals") },
            { Total(formatCount(together.entries.toLong()), R.string.id_entries, "id_entries") },
        )
        Total(formatCount(together.paidOff.toLong()), R.string.id_paid_off, "id_paid_off")
    }
}

@Composable
private fun Pair(first: @Composable () -> Unit, second: @Composable () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.weight(1f)) { first() }
        Box(Modifier.weight(1f)) { second() }
    }
}

@Composable
private fun Total(value: String, @StringRes label: Int, tag: String, style: TextStyle = MaterialTheme.typography.titleLarge) {
    Column(Modifier.testTag(tag).semantics(mergeDescendants = true) {}) {
        FittedBalance(value, style.copy(fontWeight = FontWeight.Bold))
        Text(stringResource(label), style = small(), color = Faint)
    }
}

@Composable
private fun small() = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp)

private val Thread = Color(0xFFBFE3CF)
private val DATE = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
