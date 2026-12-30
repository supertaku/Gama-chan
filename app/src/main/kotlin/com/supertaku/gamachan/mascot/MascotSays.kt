package com.supertaku.gamachan.mascot

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.theme.LocalMotion
import kotlinx.coroutines.delay

/** With nothing happening for this long, he falls asleep. */
private const val AWAKE_MILLIS = 60_000L

/** The room he takes, as parts of his square picture. Above his head it is mostly empty. */
private const val WIDE = 0.95f
private const val HIGH = 0.8f

/** Keeps the [stage] of one mascot on one screen. */
class MascotPlayer(size: MascotSize, rest: Clip = Clip.IDLE) {
    var stage by mutableStateOf(Stage(size, rest))
        private set

    fun play(clip: Clip) {
        stage = stage.play(clip)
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
    /** Has a screen reader say the line when it changes, as for an answer to what was just done. */
    aloud: Boolean = false,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    onTap: (() -> Unit)? = null,
) {
    val stage = player.stage
    val motion = LocalMotion.current
    LaunchedEffect(stage.turn, motion) {
        if (motion && stage.playing == Clip.IDLE) {
            delay(AWAKE_MILLIS)
            player.doze()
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
                Modifier.clickable(
                    interactionSource = touch,
                    indication = null,
                    onClickLabel = stringResource(R.string.mascot_why),
                    role = Role.Button,
                    onClick = onTap,
                )
            },
        )
        .semantics { if (aloud) liveRegion = LiveRegionMode.Polite }
        .testTag("mascot")

    if (largeLetters()) {
        // The line gets the whole width, and he stands on it.
        Column(whole, horizontalAlignment = Alignment.CenterHorizontally) {
            Figure(player)
            Bubble(line, color, touch, RoundedCornerShape(20.dp), Modifier.fillMaxWidth())
        }
    } else {
        Row(whole, verticalAlignment = Alignment.Bottom) {
            Figure(player)
            Bubble(
                line,
                color,
                touch,
                RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 20.dp, bottomStart = 6.dp),
                Modifier.weight(1f).padding(bottom = 14.dp),
            )
        }
    }
}

@Composable
private fun Figure(player: MascotPlayer) {
    val screen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val side = if (screen < 340.dp) 116.dp else 152.dp
    Box(Modifier.size(side * WIDE, side * HIGH)) {
        MascotPicture(
            player.stage,
            player::ended,
            // The rest of the picture reaches out above, so that nothing in it is cut off.
            Modifier.wrapContentSize(Alignment.BottomCenter, unbounded = true).size(side),
        )
    }
}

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
            .floating(shape, color)
            .clip(shape)
            .indication(touch, LocalIndication.current)
            .heightIn(min = 52.dp)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(line, style = MaterialTheme.typography.bodyLarge, color = contentColorFor(color))
    }
}
