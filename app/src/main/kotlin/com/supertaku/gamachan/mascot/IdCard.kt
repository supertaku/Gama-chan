package com.supertaku.gamachan.mascot

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.ui.CloseButton
import com.supertaku.gamachan.ui.FittedBalance
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.formatCount
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.idCard
import com.supertaku.gamachan.ui.sewn
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * His ID card, and on it all that he and the owner have done so far. It hangs from a strap: it can be pulled, swung and
 * thrown, and a tap turns it over. The page holds nothing else.
 */
@Composable
fun IdScreen(book: Book, onClose: () -> Unit) {
    val today = currentDay()
    val together = remember(book, today) { book.together(today) }
    val title = stringResource(R.string.id_title)
    BackHandler(onBack = onClose)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("screen_Id")
            .semantics { paneTitle = title },
    ) {
        HangingCard(
            width = maxWidth,
            height = maxHeight,
            front = { playing, dizzy -> Front(together, book.settings.mascot.size, playing, dizzy) },
            back = { Back(together) },
        )
        CloseButton(
            stringResource(R.string.close),
            onClose,
            Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(top = 12.dp, end = 12.dp)
                .testTag("close"),
        )
    }
}

// Where the window for his picture is on the card, in pixels of it. See art/cards/gama.py.
private const val WIDE = 1320f
private const val WINDOW_LEFT = 64f
private const val WINDOW_TOP = 210f
private const val WINDOW_WIDE = 408f
private const val WINDOW_HIGH = 470f

private val Faint = Color.White.copy(alpha = 0.9f)

/** [dizzy] goes up each time he was shaken too much. */
@Composable
private fun Front(together: Together, size: MascotSize, playing: Boolean, dizzy: Int) {
    BoxWithConstraints(Modifier.fillMaxWidth().idCard()) {
        val pixel = maxWidth / WIDE
        Portrait(
            size,
            playing,
            dizzy,
            Modifier
                .padding(start = pixel * WINDOW_LEFT, top = pixel * WINDOW_TOP)
                .size(pixel * WINDOW_WIDE, pixel * WINDOW_HIGH),
        )
        Column(Modifier.padding(horizontal = pixel * WINDOW_LEFT)) {
            Box(Modifier.heightIn(min = pixel * WINDOW_TOP), Alignment.CenterStart) {
                // Beside the slot there is room for this size only, also with large letters. His name is below again.
                val letters = with(LocalDensity.current) { (pixel * 56).toSp() }
                Text(
                    stringResource(R.string.id_heading),
                    Modifier.width(pixel * 450),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = letters,
                        lineHeight = letters * 1.25f,
                        letterSpacing = letters * 0.08f,
                    ),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            Column(
                Modifier
                    .padding(start = pixel * (WINDOW_WIDE + 52))
                    .heightIn(min = pixel * WINDOW_HIGH),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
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

/** His picture in the window. */
@Composable
private fun Portrait(size: MascotSize, playing: Boolean, dizzy: Int, modifier: Modifier) {
    val player = remember { MascotPlayer(size) }
    LaunchedEffect(player) { player.play(Clip.WELCOME_BACK) }
    LaunchedEffect(dizzy) { if (dizzy > 0) player.play(Clip.POKED) }
    BoxWithConstraints(modifier.clip(RoundedCornerShape(12.dp)), Alignment.BottomCenter) {
        MascotPicture(
            player.stage,
            player::ended,
            Modifier.size(minOf(118.dp, maxWidth * 1.1f)).clearAndSetSemantics {},
            playing,
        )
    }
}

/** The other side: him, where he belongs, and since when. */
@Composable
private fun Back(together: Together) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF117052), Color(0xFF0A543D), Color(0xFF07402E))))
            .drawBehind {
                val inset = 9.dp.toPx()
                val dash = 5.dp.toPx()
                drawRoundRect(
                    Thread.copy(alpha = 0.7f),
                    Offset(inset, inset),
                    Size(size.width - 2 * inset, size.height - 2 * inset),
                    CornerRadius(size.width * 78 / 1320 - inset / 2),
                    Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
                )
            }
            .padding(start = 24.dp, top = 52.dp, end = 24.dp, bottom = 28.dp),
        Arrangement.spacedBy(18.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .weight(1f, fill = false)
                .sizeIn(maxWidth = 176.dp, maxHeight = 176.dp)
                .aspectRatio(1f)
                .background(Brush.radialGradient(listOf(Color(0xFFE2F3E8), Color(0xFF8CC7A8))), CircleShape)
                .border(3.dp, Color(0xFFDCE5E1), CircleShape),
            Alignment.Center,
        ) {
            Image(painterResource(R.drawable.gama_idle_normal_still), null, Modifier.fillMaxSize(0.82f))
        }
        Text(
            stringResource(R.string.id_found),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = Color.White,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.id_together, together.since.format(DATE)),
            style = MaterialTheme.typography.bodyMedium,
            color = Faint,
            textAlign = TextAlign.Center,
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

private val DATE = DateTimeFormatter.ofPattern("MMMM d, yyyy", Locale.ENGLISH)
