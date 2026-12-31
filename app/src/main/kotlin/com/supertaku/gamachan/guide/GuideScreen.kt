package com.supertaku.gamachan.guide

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.MascotPlayer
import com.supertaku.gamachan.mascot.MascotSays
import com.supertaku.gamachan.mascot.MascotSize
import com.supertaku.gamachan.plan.RemindersCard
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.widget.QuickAddWidget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long he waits before the next thing he has to say on one page. */
private const val TALK_MILLIS = 4_200L

/** On his own at first he is this much bigger, and takes this long to go to his place. */
private const val GREETING_SCALE = 1.5f
private const val TO_PLACE_MILLIS = 850

/** The pages, in order: what each is called, what Gama-chan says on it, and what he does. */
private enum class Lesson(@StringRes val title: Int, @ArrayRes val said: Int, val clip: Clip) {
    SIZE(R.string.guide_size_title, R.array.gama_guide_size, Clip.IDLE),
    ADD(R.string.guide_add_title, R.array.gama_guide_add, Clip.ENTRY_LOGGED),
    SAFE(R.string.guide_safe_title, R.array.gama_guide_safe, Clip.COMFORTABLE),
    PLAN(R.string.guide_plan_title, R.array.gama_guide_plan, Clip.GOAL_REACHED),
    WIDGET(R.string.guide_widget_title, R.array.gama_guide_widget, Clip.LOOK_AROUND),
    REMIND(R.string.guide_remind_title, R.array.gama_guide_remind, Clip.BILL_DUE),
    SHAKE(R.string.guide_shake_title, R.array.gama_guide_shake, Clip.PAYDAY),
}

/**
 * Gama-chan shows how the app is used: a page for each thing, with a small demo that plays over and over. It opens
 * by itself once, and from Settings at any time. Everything in the demos is made up.
 *
 * At first there is only him, in the middle and somewhat bigger, with a greeting. Then he shrinks into his place
 * at the bottom while the first page comes in around him.
 */
@Composable
fun GuideScreen(onDone: () -> Unit) {
    val pages = rememberPagerState { Lesson.entries.size }
    val scope = rememberCoroutineScope()
    val sounds = LocalSounds.current
    val motion = LocalMotion.current
    val player = remember { MascotPlayer(MascotSize.NORMAL) }
    val lesson = Lesson.entries[pages.settledPage]
    val lines = stringArrayResource(lesson.said)
    var greeting by rememberSaveable { mutableStateOf(true) }
    val greetings = stringArrayResource(R.array.gama_guide_hello)
    var greeted by rememberSaveable { mutableIntStateOf(0) }
    var line by rememberSaveable(lesson) { mutableIntStateOf(0) }
    // How far he is from the middle to his place, and the page from nothing to all there.
    val arrived = remember { Animatable(if (greeting) 0f else 1f) }
    val coming = { ((arrived.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }
    var middle by remember { mutableStateOf(Rect.Zero) }
    var place by remember { mutableStateOf(Rect.Zero) }

    fun greet() {
        if (greeted < greetings.lastIndex) greeted++ else greeting = false
    }
    LaunchedEffect(greeting, greeted) {
        if (greeting) {
            if (greeted == 0) player.play(Clip.WELCOME_BACK)
            delay(TALK_MILLIS)
            greet()
        }
    }
    LaunchedEffect(greeting) {
        if (!greeting) {
            if (motion) arrived.animateTo(1f, tween(TO_PLACE_MILLIS, easing = FastOutSlowInEasing)) else arrived.snapTo(1f)
        }
    }

    fun turnTo(page: Int) {
        scope.launch { if (motion) pages.animateScrollToPage(page) else pages.scrollToPage(page) }
    }

    LaunchedEffect(lesson) {
        if (lesson != Lesson.SIZE) {
            player.resize(MascotSize.NORMAL)
            if (lesson.clip != Clip.IDLE) player.play(lesson.clip)
        }
    }
    LaunchedEffect(lesson, line, greeting) {
        if (!greeting && line < lines.lastIndex) {
            delay(TALK_MILLIS)
            line++
        }
    }
    BackHandler { if (pages.currentPage > 0) turnTo(pages.currentPage - 1) else onDone() }

    Surface(Modifier.fillMaxSize().testTag("screen_Guide"), color = MaterialTheme.colorScheme.background) {
        // Nothing of the page is there yet for a screen reader either.
        Column((if (greeting) Modifier.clearAndSetSemantics {} else Modifier).fillMaxSize().safeDrawingPadding()) {
            Row(
                Modifier.coming(coming, (-24).dp).fillMaxWidth().heightIn(min = 56.dp).padding(start = 24.dp, end = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dots(pages.currentPage, Modifier.weight(1f))
                TextButton(onDone, Modifier.heightIn(min = 48.dp).testTag("guide_skip")) {
                    Text(stringResource(R.string.guide_skip), style = MaterialTheme.typography.titleSmall)
                }
            }
            HorizontalPager(
                pages,
                Modifier.weight(1f).fillMaxWidth().coming(coming, 36.dp),
                verticalAlignment = Alignment.Top,
                userScrollEnabled = !greeting,
            ) { page ->
                val shown = Lesson.entries[page]
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        stringResource(shown.title),
                        Modifier.semantics { heading() },
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    val playing = pages.settledPage == page && !greeting
                    when (shown) {
                        Lesson.SIZE -> SizeDemo(playing, player::resize)
                        Lesson.ADD -> AddDemo(playing)
                        Lesson.SAFE -> SafeDemo(playing)
                        Lesson.PLAN -> PlanDemo(playing)
                        Lesson.WIDGET -> {
                            WidgetDemo(playing)
                            AddWidget()
                        }
                        Lesson.REMIND -> {
                            ReminderDemo(playing)
                            RemindersCard()
                        }
                        Lesson.SHAKE -> ShakeDemo(playing)
                    }
                }
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp), Arrangement.spacedBy(14.dp)) {
                MascotSays(
                    player = player,
                    line = lines[line.coerceAtMost(lines.lastIndex)],
                    aloud = true,
                    figure = Modifier
                        .onGloballyPositioned { place = it.boundsInRoot() }
                        .graphicsLayer {
                            val left = 1f - arrived.value
                            if (left > 0f && middle != Rect.Zero) {
                                val way = middle.center - place.center
                                translationX = way.x * left
                                translationY = way.y * left
                            }
                            scaleX = 1f + (GREETING_SCALE - 1f) * left
                            scaleY = scaleX
                        },
                    bubble = Modifier.coming(coming, 0.dp),
                    onTap = {
                        sounds.play(Sound.MASCOT)
                        player.play(Clip.POKED)
                        if (line < lines.lastIndex) line++
                    },
                )
                val last = pages.currentPage == Lesson.entries.lastIndex
                Button(
                    {
                        sounds.play(if (last) Sound.SAVED else Sound.HISTORY)
                        if (last) onDone() else turnTo(pages.currentPage + 1)
                    },
                    Modifier.coming(coming, 36.dp).fillMaxWidth().heightIn(min = 56.dp).testTag("guide_next"),
                    enabled = !greeting,
                ) {
                    Text(
                        stringResource(if (last) R.string.guide_start else R.string.guide_next),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
        }
        // On top, so that a tap is not for the page that is still to come.
        if (arrived.value < 1f) {
            Greeting(greetings[greeted], { arrived.value }, place.size, ::greet) { middle = it }
        }
    }
}

/** Fades in from [far] below, or above for less than nothing, as [into] goes to 1. */
private fun Modifier.coming(into: () -> Float, far: Dp) = graphicsLayer {
    alpha = into()
    translationY = far.toPx() * (1f - alpha)
}

/** What he says while he is alone, over the room for him at [GREETING_SCALE]. A tap anywhere goes on. */
@Composable
private fun Greeting(line: String, arrived: () -> Float, his: Size, onTap: () -> Unit, onRoom: (Rect) -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Column(
        Modifier
            .fillMaxSize()
            .clickable(touch, indication = null, onClick = onTap)
            .testTag("guide_greeting")
            .safeDrawingPadding()
            .padding(horizontal = 32.dp),
        Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        AnimatedContent(
            line,
            // Room for three lines, so that he stays where he is.
            Modifier.heightIn(min = 132.dp).graphicsLayer { alpha = (1f - arrived() * 3f).coerceAtLeast(0f) },
            transitionSpec = { fadeIn(tween(260, delayMillis = 120)) togetherWith fadeOut(tween(140)) },
            contentAlignment = Alignment.BottomCenter,
            label = "greeting",
        ) {
            Text(
                it,
                Modifier
                    .rise(0)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .floating(RoundedCornerShape(24.dp))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
        }
        val room = with(LocalDensity.current) { DpSize(his.width.toDp(), his.height.toDp()) * GREETING_SCALE }
        Spacer(Modifier.size(room).onGloballyPositioned { onRoom(it.boundsInRoot()) })
    }
}

/** Which page this is: the dot of it is longer. */
@Composable
private fun Dots(page: Int, modifier: Modifier) {
    val said = stringResource(R.string.guide_page, page + 1, Lesson.entries.size)
    Row(
        modifier.clearAndSetSemantics { contentDescription = said },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Lesson.entries.indices.forEach { index ->
            val wide by animateDpAsState(if (index == page) 24.dp else 8.dp, label = "dot")
            val colors = MaterialTheme.colorScheme
            Spacer(
                Modifier
                    .width(wide)
                    .height(8.dp)
                    .background(if (index <= page) colors.primary else colors.onSurface.copy(alpha = 0.16f), CircleShape),
            )
        }
    }
}

/** Has the phone put the widget on its home screen, where it can. */
@Composable
private fun AddWidget() {
    val context = LocalContext.current
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    if (manager?.isRequestPinAppWidgetSupported == true) {
        WideButton(
            stringResource(R.string.guide_widget_add),
            { pinWidget(context, manager) },
            Modifier.testTag("guide_widget_add"),
        )
    } else {
        Text(
            stringResource(R.string.guide_widget_by_hand),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.Center,
        )
    }
}

private fun pinWidget(context: Context, manager: AppWidgetManager) {
    manager.requestPinAppWidget(ComponentName(context, QuickAddWidget::class.java), null, null)
}
