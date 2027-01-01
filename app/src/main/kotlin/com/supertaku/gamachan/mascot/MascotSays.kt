package com.supertaku.gamachan.mascot

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.theme.LocalMotion
import java.time.LocalTime
import kotlinx.coroutines.delay

/** He rests this long, then does something by himself, and rests again. */
private val REST_MILLIS = 7_000L..13_000L

/** After this many of them in a row, he falls asleep. Late in the evening sooner. */
private const val FIDGETS = 5
private const val LATE_FIDGETS = 2

/** The side of his square picture, and of one on a very narrow screen. */
private val SIDE = 152.dp
private val SMALL_SIDE = 116.dp

/** The room he takes, as parts of that picture. Above his head it is mostly empty. */
private const val WIDE = 148f / 152f
private const val HIGH = 128f / 152f

/** How far the picture reaches below its room when he is seated, so that his feet are on what is under him. */
private const val SEAT = 14f / 152f

/** Keeps the [stage] of one mascot on one screen. */
class MascotPlayer(size: MascotSize, rest: Clip = Clip.IDLE) {
    var stage by mutableStateOf(Stage(size, rest))
        private set

    /** Whether he may do something silly by himself. */
    var jokes: Boolean = true

    private var fidgets = 0
    private var last: Clip? = null

    fun play(clip: Clip) {
        fidgets = 0
        stage = stage.play(clip)
    }

    /** With nobody asking for anything, he does one of the things of his size, or falls asleep at last. */
    fun linger(late: Boolean) {
        if (fidgets >= if (late) LATE_FIDGETS else FIDGETS) {
            doze()
            return
        }
        val all = stage.size.fidgets(jokes)
        val next = all.filter { it != last }.ifEmpty { all }.randomOrNull() ?: return
        last = next
        fidgets++
        stage = stage.fidget(next)
    }

    fun resize(size: MascotSize) {
        stage = stage.resize(size)
    }

    fun restIn(clip: Clip) {
        stage = stage.restIn(clip)
    }

    fun doze() {
        stage = stage.doze()
    }

    fun ended(turn: Int) {
        stage = stage.ended(turn)
    }
}

/** Which of [all] the things he has to say this is, from 0. Past the last one he has said them all. */
data class Dots(val at: Int, val all: Int)

/**
 * Gama-chan with [line] in a bubble beside him. A screen has at most one of these. With [onNext] the bubble is a button
 * of its own, for the next thing he has to say, and [dots] under the line show how many there are.
 */
@Composable
fun MascotSays(
    player: MascotPlayer,
    line: String,
    modifier: Modifier = Modifier,
    /** He sits on what comes right after this, with his feet on its rim. */
    seated: Boolean = false,
    /** Has a screen reader say the line when it changes, as for an answer to what was just done. */
    aloud: Boolean = false,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    /** For moving him, or his bubble, from somewhere else to their places here. */
    figure: Modifier = Modifier,
    bubble: Modifier = Modifier,
    dots: Dots? = null,
    onNext: (() -> Unit)? = null,
    onTap: (() -> Unit)? = null,
    onHold: (() -> Unit)? = null,
) {
    val stage = player.stage
    val motion = LocalMotion.current
    LaunchedEffect(stage.turn, motion) {
        if (motion && stage.turning == null && stage.playing == Clip.IDLE) {
            delay(REST_MILLIS.random())
            player.linger(late = LocalTime.now().hour.let { it >= 22 || it < 5 })
        }
    }

    val touch = remember { MutableInteractionSource() }
    val tap = if (onTap == null) {
        Modifier
    } else {
        Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClickLabel = stringResource(R.string.mascot_why),
            role = Role.Button,
            onLongClickLabel = onHold?.let { stringResource(R.string.mascot_squeeze) },
            onLongClick = onHold,
            onClick = heard(Sound.OPEN, onTap),
        )
    }
    val heardAloud = Modifier.semantics { if (aloud) liveRegion = LiveRegionMode.Polite }
    // Read as one thing, unless there are two to tap: him, and his bubble.
    val whole = if (onNext == null) {
        modifier.fillMaxWidth().then(tap).semantics(mergeDescendants = true) {}.then(heardAloud).testTag("mascot")
    } else {
        modifier.fillMaxWidth()
    }
    val name = stringResource(R.string.app_name)
    val him = if (onNext == null) figure else figure.then(tap).semantics { contentDescription = name }.testTag("mascot")
    val next = if (onNext == null) {
        Modifier
    } else {
        Modifier.clickable(touch, null, onClickLabel = stringResource(R.string.mascot_next), role = Role.Button, onClick = onNext)
            .then(heardAloud)
            .testTag("mascot_bubble")
    }

    if (largeLetters()) {
        // The line gets the whole width, over his head.
        Column(whole) {
            Bubble(line, dots, color, touch, BubbleShape, bubble.fillMaxWidth().then(next))
            Figure(player, seated, him)
        }
    } else {
        Row(
            whole,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Figure(player, seated, Modifier.align(Alignment.Bottom).then(him))
            Bubble(line, dots, color, touch, BubbleShape, Modifier.weight(1f).padding(bottom = 12.dp).then(bubble).then(next))
        }
    }
}

@Composable
private fun Figure(player: MascotPlayer, seated: Boolean, modifier: Modifier = Modifier) {
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val side = if (screen < 340.dp) SMALL_SIDE else SIDE
    Box(modifier.size(side * WIDE, side * HIGH)) {
        MascotPicture(
            player.stage,
            player::ended,
            // The rest of the picture reaches out above, so that nothing in it is cut off.
            Modifier
                .wrapContentSize(Alignment.BottomEnd, unbounded = true)
                .offset(y = if (seated) side * SEAT else 0.dp)
                .size(side),
        )
    }
}

private val BubbleShape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp)

@Composable
private fun Bubble(
    line: String,
    dots: Dots?,
    color: Color,
    touch: MutableInteractionSource,
    shape: RoundedCornerShape,
    modifier: Modifier,
) {
    Box(
        modifier
            .rise(0)
            .floating(shape, color)
            .clip(shape)
            .indication(touch, LocalIndication.current)
            .heightIn(min = 48.dp)
            .padding(start = 16.dp, top = 13.dp, end = 16.dp, bottom = if (dots == null) 13.dp else 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column {
            Text(line, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 21.6.sp), color = contentColorFor(color))
            if (dots != null) DotRow(dots)
        }
    }
}

/** One for each thing he has to say, the one he is saying longer than the others. */
@Composable
private fun DotRow(dots: Dots) {
    val place = if (dots.at < dots.all) stringResource(R.string.mascot_place, dots.at + 1, dots.all) else ""
    Row(
        Modifier.padding(top = 8.dp).clearAndSetSemantics { if (place.isNotEmpty()) contentDescription = place },
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        repeat(dots.all) { at ->
            val on = at == dots.at
            val wide by animateDpAsState(if (on) 16.dp else 6.dp, label = "dot")
            val color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
            Box(Modifier.size(wide, 6.dp).background(color, CircleShape))
        }
    }
}
