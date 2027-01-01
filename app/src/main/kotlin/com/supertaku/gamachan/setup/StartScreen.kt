package com.supertaku.gamachan.setup

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.guide.HelpWay
import com.supertaku.gamachan.guide.MoneyMap
import com.supertaku.gamachan.guide.ReminderDemo
import com.supertaku.gamachan.guide.Way
import com.supertaku.gamachan.guide.WidgetDemo
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.MascotPlayer
import com.supertaku.gamachan.mascot.MascotSays
import com.supertaku.gamachan.mascot.MascotSize
import com.supertaku.gamachan.plan.RemindersCard
import com.supertaku.gamachan.ui.Button
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LiveTile
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.RoundIcon
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.widget.QuickAddWidget

/** On his own at first Gama-chan is this much bigger, and takes this long to go to his place. */
private const val GREETING_SCALE = 1.5f
private const val TO_PLACE_MILLIS = 850

/** Turns the arrow that points down to the left. */
private const val TO_LEFT = 90f

/** What is shown after the greeting, one page at a time. Nothing has to be filled in. */
private enum class Welcome(@StringRes val title: Int) {
    MONEY(R.string.start_money),
    WIDGET(R.string.start_widget),
    REMINDERS(R.string.start_reminders),
    HELP(R.string.start_help),
}

/** What he says to the picture of the money, and how many of its parts are there by then. */
private enum class Told(val reached: Int, @StringRes val said: Int, val clip: Clip) {
    PAY(2, R.string.start_money_pay, Clip.PAYDAY),
    FIRST(3, R.string.start_money_first, Clip.BILL_DUE),
    SAFE(4, R.string.start_money_safe, Clip.COIN_COUNT),
    BOUGHT(5, R.string.start_money_bought, Clip.ENTRY_LOGGED),
    NEXT(6, R.string.start_money_next, Clip.COMFORTABLE),
}

/**
 * The first run. Gama-chan says who he is, tells how the app handles money with the picture of it, shows the widget and
 * the reminders, and points to Help, where setting up is explained. [onDone] is told whether to open the steps there.
 */
@Composable
fun StartScreen(onRestore: () -> Unit, onDone: (steps: Boolean) -> Unit) {
    val sounds = LocalSounds.current
    val motion = LocalMotion.current
    var greeting by rememberSaveable { mutableStateOf(true) }
    var page by rememberSaveable { mutableStateOf(Welcome.MONEY) }
    var told by rememberSaveable { mutableStateOf(Told.PAY) }
    var done by remember { mutableStateOf(false) }

    fun goOn() {
        val next = Told.entries.getOrNull(told.ordinal + 1)
        if (page == Welcome.MONEY && next != null) told = next else page = Welcome.entries[page.ordinal + 1]
    }
    fun goBack() {
        if (page == Welcome.MONEY) told = Told.entries[told.ordinal - 1] else page = Welcome.entries[page.ordinal - 1]
    }
    fun finish(steps: Boolean) {
        // Saving takes a moment, in which a second tap does nothing.
        if (done) return
        done = true
        sounds.play(Sound.SAVED)
        onDone(steps)
    }

    // How far he is from the middle to his place, and the page from nothing to all there.
    val player = remember { MascotPlayer(MascotSize.NORMAL) }
    val arrived = remember { Animatable(if (greeting) 0f else 1f) }
    val coming = { ((arrived.value - 0.4f) / 0.6f).coerceIn(0f, 1f) }
    var middle by remember { mutableStateOf(Rect.Zero) }
    var place by remember { mutableStateOf(Rect.Zero) }
    LaunchedEffect(greeting) {
        if (greeting) {
            player.play(Clip.WELCOME_BACK)
        } else if (motion) {
            arrived.animateTo(1f, tween(TO_PLACE_MILLIS, easing = FastOutSlowInEasing))
        } else {
            arrived.snapTo(1f)
        }
    }
    LaunchedEffect(page, told, greeting) {
        if (greeting) return@LaunchedEffect
        player.play(
            when (page) {
                Welcome.MONEY -> told.clip
                Welcome.WIDGET -> Clip.LOOK_AROUND
                Welcome.REMINDERS -> Clip.BILL_DUE
                Welcome.HELP -> Clip.WELCOME_BACK
            },
        )
    }

    val canGoBack = !greeting && (page != Welcome.MONEY || told != Told.PAY)
    BackHandler(enabled = canGoBack, onBack = ::goBack)

    Surface(Modifier.fillMaxSize().testTag("screen_Start"), color = MaterialTheme.colorScheme.background) {
        Box {
            // Nothing of the page is there yet for a screen reader either.
            Column(
                (if (greeting) Modifier.clearAndSetSemantics {} else Modifier)
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ) {
                // What he tells of the money counts as steps of its own, so that every tap is seen to get further.
                val at = if (page == Welcome.MONEY) told.ordinal else Told.entries.size - 1 + page.ordinal
                Head(page, at, ::goBack.takeIf { canGoBack }, Modifier.coming(coming, (-24).dp))
                key(page) {
                    StepPage(Modifier.weight(1f).coming(coming, 36.dp).testTag("start_${page.name}")) {
                        when (page) {
                            Welcome.MONEY -> MoneyMap(reached = told.reached)
                            Welcome.WIDGET -> {
                                WidgetDemo(!greeting)
                                AddWidget()
                            }
                            Welcome.REMINDERS -> {
                                ReminderDemo(!greeting)
                                RemindersCard()
                            }
                            Welcome.HELP -> WhereHelpIs()
                        }
                    }
                }
                Foot {
                    MascotSays(
                        player = player,
                        line = stringResource(
                            when (page) {
                                Welcome.MONEY -> told.said
                                Welcome.WIDGET -> R.string.start_widget_said
                                Welcome.REMINDERS -> R.string.start_reminders_said
                                Welcome.HELP -> R.string.start_help_said
                            },
                        ),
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
                        },
                    )
                    val rising = Modifier.coming(coming, 36.dp)
                    when (page) {
                        Welcome.MONEY ->
                            Actions(R.string.start_next, "start_next", ::goOn, rising, !greeting, onSkip = { page = Welcome.WIDGET })
                        Welcome.HELP -> Column(rising, Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
                            Actions(R.string.start_steps, "start_steps", { finish(steps = true) }, sound = null)
                            TextButton({ finish(steps = false) }, Modifier.heightIn(min = 48.dp).testTag("start_home")) {
                                Text(stringResource(R.string.start_home), style = MaterialTheme.typography.titleSmall)
                            }
                        }
                        else -> Actions(R.string.start_next, "start_next", ::goOn, rising)
                    }
                }
            }
            // On top, so that a tap is not for the page that is still to come.
            if (arrived.value < 1f) {
                Greeting({ arrived.value }, place.size, onStart = { greeting = false }, onRestore) { middle = it }
            }
        }
    }
}

/** Fades in from [far] below, or above for less than nothing, as [into] goes to 1. */
private fun Modifier.coming(into: () -> Float, far: Dp) = graphicsLayer {
    alpha = into()
    translationY = far.toPx() * (1f - alpha)
}

/** Which page this is, what it is about, and the way back. */
@Composable
private fun Head(page: Welcome, at: Int, onBack: (() -> Unit)?, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                RoundIcon(
                    LiveIcons.Chevron,
                    stringResource(R.string.start_back),
                    Sound.CLOSE,
                    onBack,
                    Modifier.offset(x = (-12).dp).testTag("start_back"),
                    turned = TO_LEFT,
                )
            }
            Dots(at, Modifier.padding(start = 4.dp).weight(1f))
        }
        Text(
            stringResource(page.title),
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

/** How far this is: the dot of it is longer. */
@Composable
private fun Dots(at: Int, modifier: Modifier) {
    val all = Told.entries.size - 1 + Welcome.entries.size
    val said = stringResource(R.string.start_step, at + 1, all)
    Row(
        modifier.clearAndSetSemantics { contentDescription = said },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        repeat(all) { one ->
            val wide by animateDpAsState(if (one == at) 24.dp else 8.dp, label = "dot")
            val colors = MaterialTheme.colorScheme
            Spacer(
                Modifier
                    .width(wide)
                    .height(8.dp)
                    .background(if (one <= at) colors.primary else colors.onSurface.copy(alpha = 0.16f), CircleShape),
            )
        }
    }
}

/** The way to Help, and the two things in it. */
@Composable
private fun WhereHelpIs() {
    FloatingCard(Modifier.rise(0), padding = PaddingValues(20.dp), spacing = 14.dp) {
        CardHeading(stringResource(R.string.guide_go_to))
        Way(HelpWay)
    }
    FloatingCard(Modifier.rise(1), padding = PaddingValues(20.dp), spacing = 18.dp) {
        CardHeading(stringResource(R.string.start_help_inside))
        InHelp(LiveIcons.Plan, R.string.guide_title, R.string.start_help_steps)
        InHelp(LiveIcons.Transfer, R.string.map_title, R.string.start_help_map)
    }
}

@Composable
private fun InHelp(icon: LiveIcon, @StringRes name: Int, @StringRes note: Int) {
    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        LiveTile(icon, CategoryLook.HEALTH)
        Column(Modifier.weight(1f)) {
            Text(stringResource(name), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(note), style = MaterialTheme.typography.bodyMedium, color = softer())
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
            { manager.requestPinAppWidget(ComponentName(context, QuickAddWidget::class.java), null, null) },
            Modifier.testTag("guide_widget_add"),
        )
    } else {
        Text(
            stringResource(R.string.guide_widget_by_hand),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
            textAlign = TextAlign.Center,
        )
    }
}

/** What a step shows between its title and its buttons. */
@Composable
private fun StepPage(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

/** What stays at the bottom of a step, over the phone's own bar and the keyboard. */
@Composable
private fun Foot(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

/** The way on, with Skip beside it where there is something to skip. */
@Composable
private fun Actions(
    @StringRes name: Int,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSkip: (() -> Unit)? = null,
    sound: Sound? = Sound.OPEN,
) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        if (onSkip != null) SkipButton(onSkip, enabled)
        Button(onClick, Modifier.weight(1f).heightIn(min = 56.dp).testTag(tag), enabled = enabled, sound = sound) {
            Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SkipButton(onSkip: () -> Unit, enabled: Boolean = true) {
    TextButton(onSkip, Modifier.heightIn(min = 56.dp).testTag("start_skip"), enabled = enabled) {
        Text(stringResource(R.string.skip), style = MaterialTheme.typography.titleMedium)
    }
}

/** What he says while he is alone, over the room for him at [GREETING_SCALE], and the two ways to begin. */
@Composable
private fun Greeting(
    arrived: () -> Float,
    his: Size,
    onStart: () -> Unit,
    onRestore: () -> Unit,
    onRoom: (Rect) -> Unit,
) {
    val fading = Modifier.graphicsLayer { alpha = (1f - arrived() * 3f).coerceAtLeast(0f) }
    Column(
        Modifier
            .fillMaxSize()
            // Nothing under it can be touched.
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .testTag("start_greeting"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState(), reverseScrolling = true),
            Arrangement.spacedBy(22.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.start_hello),
                fading
                    .padding(horizontal = 12.dp)
                    .rise(0)
                    .floating(RoundedCornerShape(24.dp))
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
            )
            val room = with(LocalDensity.current) { DpSize(his.width.toDp(), his.height.toDp()) * GREETING_SCALE }
            Spacer(Modifier.size(room).onGloballyPositioned { onRoom(it.boundsInRoot()) })
        }
        Column(fading.rise(1), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Actions(R.string.start_go, "start_set_up", onStart)
            // On a new phone, a backup takes the place of all of this.
            TextButton(onRestore, Modifier.heightIn(min = 48.dp).testTag("setup_restore"), sound = Sound.OPEN) {
                Text(stringResource(R.string.settings_restore), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
