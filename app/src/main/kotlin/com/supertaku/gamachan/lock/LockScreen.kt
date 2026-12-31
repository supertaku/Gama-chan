package com.supertaku.gamachan.lock

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.playedByPress
import com.supertaku.gamachan.ui.theme.AppFont
import kotlin.math.roundToInt

/** How far up the fingerprint is, as a part of the height, so that it keeps clear of the name on a phone held sideways. */
private const val FINGER_UP = 0.116f

/**
 * What is shown instead of the app until the owner has proved who they are: his name and a fingerprint, and nothing
 * of the records. The phone asks only after a tap on the fingerprint, as its question covers a part of this.
 */
@Composable
fun LockScreen(onUnlock: () -> Unit) {
    // Back leaves the app without closing it, so a half-typed form is still there afterwards.
    val activity = LocalActivity.current as ComponentActivity
    BackHandler { activity.moveTaskToBack(true) }

    Surface(Modifier.fillMaxSize().testTag("screen_Lock")) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Name(Modifier.align(Alignment.Center))
            val unlock = stringResource(R.string.lock_unlock)
            val touch = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = maxHeight * FINGER_UP)
                    .size(80.dp)
                    .clip(CircleShape)
                    .clickable(touch, ripple(), role = Role.Button, onClick = onUnlock)
                    .testTag("unlock"),
                contentAlignment = Alignment.Center,
            ) {
                LiveIcon(
                    LiveIcons.Fingerprint,
                    playedByPress(touch),
                    MaterialTheme.colorScheme.primary,
                    description = unlock,
                    size = 48.dp,
                )
            }
        }
    }
}

/** "Gama-chan", with himself for the first a. It is a picture of his name, so it does not grow with the letters of the phone. */
@Composable
private fun Name(modifier: Modifier) {
    val name = stringResource(R.string.app_name)
    val gama = ImageBitmap.imageResource(R.drawable.gama_idle_normal_still)
    val style = with(LocalDensity.current) {
        MaterialTheme.typography.displaySmall.copy(
            fontFamily = AppFont,
            fontWeight = FontWeight.Bold,
            fontSize = 46.dp.toSp(),
            lineHeight = 51.dp.toSp(),
            letterSpacing = (-1.4f).dp.toSp(),
        )
    }
    Row(modifier.clearAndSetSemantics { contentDescription = name; heading() }) {
        Text("G", Modifier.alignBy(FirstBaseline), style = style, maxLines = 1, softWrap = false)
        Spacer(
            Modifier
                .alignBy { it.measuredHeight }
                .padding(start = 5.dp, end = 3.dp)
                .size(GAMA_WIDE.dp, (GAMA_WIDE * GAMA_AT.height / GAMA_AT.width).dp)
                .drawBehind {
                    // The picture has room around him for his jumps. Only he himself is drawn.
                    val part = gama.width / 512f
                    drawImage(
                        gama,
                        srcOffset = IntOffset((GAMA_LEFT * part).roundToInt(), (GAMA_TOP * part).roundToInt()),
                        srcSize = IntSize((GAMA_AT.width * part).roundToInt(), (GAMA_AT.height * part).roundToInt()),
                        dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()),
                        filterQuality = FilterQuality.High,
                    )
                },
        )
        Text("ma-chan", Modifier.alignBy(FirstBaseline), style = style, maxLines = 1, softWrap = false)
    }
}

/** Where he is in his picture of 512 by 512, from his eyes to his feet. */
private const val GAMA_LEFT = 76
private const val GAMA_TOP = 152
private val GAMA_AT = IntSize(360, 341)

/** How wide he stands among the letters. */
private const val GAMA_WIDE = 50f
