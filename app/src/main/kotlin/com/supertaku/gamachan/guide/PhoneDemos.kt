package com.supertaku.gamachan.guide

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.rimmed
import com.supertaku.gamachan.ui.theme.PopEasing
import com.supertaku.gamachan.ui.theme.Silver
import kotlin.math.sin

// The demos of what is on the phone itself: the widget, a reminder, and shaking it.

private val Wallpaper = Brush.linearGradient(listOf(Color(0xFF2F7F63), Color(0xFF0E3B34)))

/** The phone's home screen, the same in light and dark. */
@Composable
private fun PhoneScreen(high: Dp, content: @Composable BoxScope.() -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(high)
            .clip(Stage)
            .background(Wallpaper)
            .clearAndSetSemantics {},
        content = content,
    )
}

/** The widget as it looks on the home screen. */
@Composable
private fun WidgetPicture(modifier: Modifier = Modifier) {
    val card = Color(0xFFFBFAF5)
    Box(modifier.fillMaxWidth().height(64.dp).background(card, RoundedCornerShape(24.dp))) {
        Image(
            painterResource(R.drawable.gama_idle_normal_still),
            contentDescription = null,
            Modifier.align(Alignment.BottomStart).padding(start = 6.dp).size(66.dp),
        )
        Text(
            stringResource(R.string.widget_label),
            Modifier.align(Alignment.CenterStart).padding(start = 78.dp, end = 60.dp),
            style = MaterialTheme.typography.titleMedium,
            color = Color(0xFF16302A),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 11.dp)
                .size(42.dp)
                .background(Color(0xFF14614A), RoundedCornerShape(15.dp)),
            Alignment.Center,
        ) { LiveIcon(LiveIcons.Plus, { 1f }, Color.White, size = 22.dp) }
    }
}

/** How the widget is put on the home screen, and what a tap on it does. The steps under it light up in time. */
@Composable
internal fun WidgetDemo(playing: Boolean) {
    val clock = rememberClock(playing, 9f, 6.2f)
    PhoneScreen(212.dp) {
        // Other apps, for scale.
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).fillMaxWidth(),
            Arrangement.SpaceEvenly,
        ) {
            repeat(4) { Spacer(Modifier.size(42.dp).background(Color.White.copy(alpha = 0.22f), RoundedCornerShape(13.dp))) }
        }
        // 1: an empty spot is held.
        Finger(
            { clock.part(0.4f, 0.6f) * (1f - clock.part(1.6f, 1.8f)) },
            Modifier.align(Alignment.Center).offset(y = (-24).dp),
        )
        // 2: the list of widgets comes up.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .graphicsLayer {
                    val up = clock.settled(1.8f, 2.3f) * (1f - clock.settled(4f, 4.4f))
                    translationY = size.height * (1f - up)
                }
                .background(Color(0xFFE9F0EA), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 16.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "Gama-chan",
                style = MaterialTheme.typography.titleSmall,
                color = Color(0xFF16302A),
            )
            WidgetPicture(Modifier.alpha(0.55f))
        }
        // 3: it is dragged to its place.
        WidgetPicture(
            Modifier.padding(horizontal = 20.dp).align(Alignment.BottomCenter).graphicsLayer {
                val move = clock.settled(3.5f, 4.6f)
                alpha = clock.part(3.1f, 3.2f)
                translationY = -16.dp.toPx() - 102.dp.toPx() * move
                val lift = clock.part(3.1f, 3.3f) * (1f - clock.part(4.5f, 4.8f))
                scaleX = 1f + 0.05f * lift - 0.04f * clock.tap(6f)
                scaleY = scaleX
                rotationZ = -2f * lift
            },
        )
        Finger(
            { clock.part(2.9f, 3.1f) * (1f - clock.part(4.6f, 4.8f)) + clock.tap(6f) },
            Modifier.align(Alignment.BottomCenter).graphicsLayer {
                translationY = -26.dp.toPx() - 102.dp.toPx() * clock.settled(3.5f, 4.6f)
                translationX = 40.dp.toPx()
            },
        )
        // 4: a tap brings up the bar to type in, right over the home screen.
        val typing = { clock.settled(6.3f, 6.8f) * (1f - clock.part(8.7f, 9f)) }
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Color.Black.copy(alpha = 0.45f * typing())) }) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        alpha = typing()
                        translationY = 40.dp.toPx() * (1f - typing())
                    }
                    .padding(16.dp)
                    .fillMaxWidth()
                    .height(56.dp)
                    .floating(RoundedCornerShape(20.dp))
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.log_example),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
    val steps = listOf(
        R.string.guide_widget_hold,
        R.string.guide_widget_find,
        R.string.guide_widget_drag,
        R.string.guide_widget_tap,
    )
    StepsOf(clock, steps, listOf(0f, 1.8f, 3f, 5.4f))
}

/** A reminder coming down on the phone. No amount is on it. */
@Composable
internal fun ReminderDemo(playing: Boolean) {
    val clock = rememberClock(playing, 6f, 3f)
    PhoneScreen(168.dp) {
        Text(
            "9:00",
            Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            style = MaterialTheme.typography.displayMedium,
            color = Color.White.copy(alpha = 0.9f),
        )
        Row(
            Modifier
                .padding(12.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    val down = PopEasing.transform(clock.part(0.7f, 1.2f)) * (1f - clock.settled(5.3f, 5.7f))
                    translationY = -(size.height + 20.dp.toPx()) * (1f - down)
                }
                .background(Color(0xFFFBFAF5), RoundedCornerShape(22.dp))
                .padding(start = 16.dp, top = 12.dp, end = 10.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val ink = Color(0xFF16302A)
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.reminder_tomorrow, stringResource(R.string.guide_plan_bill)),
                    style = MaterialTheme.typography.titleSmall,
                    color = ink,
                )
                Text(
                    stringResource(R.string.reminder_kept, "BDO"),
                    style = MaterialTheme.typography.bodySmall,
                    color = ink,
                )
            }
            Image(
                painterResource(R.drawable.gama_bill_due_normal_still),
                contentDescription = null,
                Modifier.size(54.dp).graphicsLayer {
                    // A small nod when it lands.
                    val nod = clock.part(1.2f, 1.7f)
                    rotationZ = 10f * sin(nod * 2f * Math.PI.toFloat()) * (1f - nod)
                },
            )
        }
    }
}

/** A phone that is shaken, and goes from light to dark and back. */
@Composable
internal fun ShakeDemo(playing: Boolean) {
    val clock = rememberClock(playing, 6f, 2.4f)
    Box(
        Modifier.fillMaxWidth().height(220.dp).floating(Stage).clip(Stage).clearAndSetSemantics {},
        Alignment.Center,
    ) {
        Box(
            Modifier
                .size(112.dp, 182.dp)
                .graphicsLayer {
                    val swing = listOf(0.8f, 3.8f).sumOf { at ->
                        val part = clock.part(at, at + 0.7f)
                        sin(part * 6f * Math.PI) * (1f - part)
                    }.toFloat()
                    rotationZ = 11f * swing
                    translationX = 12.dp.toPx() * swing
                }
                .background(Color(0xFF10201B), RoundedCornerShape(24.dp))
                .padding(6.dp)
                .clip(RoundedCornerShape(18.dp))
                .drawBehind {
                    // Dark spreads from the upper right, as in the app, and light after it.
                    val far = size.height * 1.25f
                    drawRect(Color(0xFFF3F1E8))
                    drawCircle(Color(0xFF0C1512), far * clock.settled(1.4f, 2.2f), Offset(size.width, 0f))
                    drawCircle(Color(0xFFF3F1E8), far * clock.settled(4.4f, 5.2f), Offset(size.width, 0f))
                }
                .padding(12.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Spacer(Modifier.width(44.dp).height(8.dp).background(Color(0xFF8FA39A), CircleShape))
                Spacer(
                    Modifier.fillMaxWidth().height(50.dp).rimmed(Color(0xFF14614A), 12.dp, Silver, 4.dp),
                )
                repeat(3) {
                    Spacer(
                        Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .background(Color(0xFF8FA39A).copy(alpha = 0.4f), RoundedCornerShape(6.dp)),
                    )
                }
            }
        }
    }
}
