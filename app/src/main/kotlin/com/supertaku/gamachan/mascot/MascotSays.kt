package com.supertaku.gamachan.mascot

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

/** Gama-chan with [line] in a bubble beside him. A screen has at most one of these. */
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
    // Read as one thing: his line, and what a tap does. The picture says nothing by itself.
    val whole = modifier
        .fillMaxWidth()
        .then(
            if (onTap == null) {
                Modifier.semantics(mergeDescendants = true) {}
            } else {
                Modifier.combinedClickable(
                    interactionSource = touch,
                    indication = null,
                    onClickLabel = stringResource(R.string.mascot_why),
                    role = Role.Button,
                    onLongClickLabel = onHold?.let { stringResource(R.string.mascot_squeeze) },
                    onLongClick = onHold,
                    onClick = heard(Sound.OPEN, onTap),
                )
            },
        )
        .semantics { if (aloud) liveRegion = LiveRegionMode.Polite }
        .testTag("mascot")

    if (largeLetters()) {
        // The line gets the whole width, over his head.
        Column(whole) {
            Bubble(line, color, touch, BubbleShape, bubble.fillMaxWidth())
            Figure(player, seated, figure)
        }
    } else {
        Row(
            whole,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Figure(player, seated, Modifier.align(Alignment.Bottom).then(figure))
            Bubble(line, color, touch, BubbleShape, Modifier.weight(1f).padding(bottom = 12.dp).then(bubble))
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
            .padding(horizontal = 16.dp, vertical = 13.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(line, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 21.6.sp), color = contentColorFor(color))
    }
}
