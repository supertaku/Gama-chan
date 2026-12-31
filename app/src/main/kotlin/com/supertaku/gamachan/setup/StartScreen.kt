package com.supertaku.gamachan.setup

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import com.supertaku.gamachan.AppViewModel
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.GamachanApplication
import com.supertaku.gamachan.HearSaves
import com.supertaku.gamachan.OpenForm
import com.supertaku.gamachan.OpenReceipts
import com.supertaku.gamachan.R
import com.supertaku.gamachan.Tab
import com.supertaku.gamachan.TabBar
import com.supertaku.gamachan.budgets.newBudget
import com.supertaku.gamachan.guide.AccountsDemo
import com.supertaku.gamachan.guide.AddDemo
import com.supertaku.gamachan.guide.BillDemo
import com.supertaku.gamachan.guide.BudgetDemo
import com.supertaku.gamachan.guide.PaydayDemo
import com.supertaku.gamachan.guide.SafeDemo
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.MascotPlayer
import com.supertaku.gamachan.mascot.MascotSays
import com.supertaku.gamachan.mascot.MascotSize
import com.supertaku.gamachan.settings.toPayDraft
import com.supertaku.gamachan.ui.Button
import com.supertaku.gamachan.ui.CloseButton
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.LocalStep
import com.supertaku.gamachan.ui.RoundIcon
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.StepFrame
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.rememberRubberBand
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.LocalMotion
import java.io.Serializable
import java.time.LocalDate
import kotlinx.coroutines.delay

/** On his own at first Gama-chan is this much bigger, and takes this long to go to his place. */
private const val GREETING_SCALE = 1.5f
private const val TO_PLACE_MILLIS = 850

/** Turns the arrow that points down to the left. */
private const val TO_LEFT = 90f

/** The tab where a step lives lights up this long after its demo has begun. */
private const val LIGHT_MILLIS = 900L

/**
 * Setting up the app, one thing at a time. A step starts with a demo and what Gama-chan [said], and then its real form
 * takes the place of the demo. [tab] is where the thing lives from then on.
 */
enum class SetupStep(
    @StringRes val title: Int,
    @StringRes val said: Int,
    val clip: Clip,
    val tab: Tab?,
    /** Whether it starts with a demo. The extras have theirs beside what they are about. */
    val demo: Boolean = true,
) {
    PAYDAY(R.string.start_payday, R.string.start_payday_said, Clip.PAYDAY, Tab.Calendar),
    ACCOUNTS(R.string.start_accounts, R.string.start_accounts_said, Clip.LOOK_AROUND, Tab.Accounts),

    /** Bills, installments and goals: all that pay is for before anything is safe to spend. */
    BILLS(R.string.start_bills, R.string.start_bills_said, Clip.BILL_DUE, Tab.Plan),

    /** Nothing to fill in: what the money just typed in comes to, and why. */
    SAFE(R.string.start_safe, R.string.start_safe_said, Clip.COIN_COUNT, Tab.Home),
    BUDGET(R.string.start_budget, R.string.start_budget_said, Clip.COIN_COUNT, Tab.Plan),
    ENTRY(R.string.start_entry, R.string.start_entry_said, Clip.ENTRY_LOGGED, Tab.Home),
    EXTRAS(R.string.start_extras, R.string.start_extras_said, Clip.IDLE, null, demo = false),
}

/**
 * How the setup was opened, once the first account is saved. [ahead] is the first step that was never passed, or null
 * when there is none. Those begin with their demo. Closing one that was opened [fromSettings] goes back there.
 */
data class Setup(val at: SetupStep, val ahead: Int?, val fromSettings: Boolean = false) : Serializable

/**
 * The first run, and the same again from Settings at any time. With [finished] there is an account to work with, and
 * every step shows what is there already. Before that only payday and the accounts can be typed in, from [draft].
 */
@Composable
fun StartScreen(
    app: GamachanApplication,
    model: AppViewModel,
    finished: Boolean,
    draft: SetupDraft,
    onDraft: (SetupDraft) -> Unit,
    onRestore: () -> Unit,
    onTakePhoto: () -> Unit,
    onChoosePicture: () -> Unit,
) {
    val book by model.book.collectAsState()
    val sounds = LocalSounds.current
    val motion = LocalMotion.current
    val opened = rememberSaveable { app.setup ?: Setup(SetupStep.PAYDAY, ahead = 0) }
    var first by rememberSaveable { mutableStateOf(!finished) }
    var greeting by rememberSaveable { mutableStateOf(!finished) }
    var ahead by rememberSaveable { mutableStateOf(opened.ahead) }
    var step by rememberSaveable { mutableStateOf(opened.at) }
    fun isNew(one: SetupStep) = one.demo && ahead.let { it != null && one.ordinal >= it }
    var demo by rememberSaveable { mutableStateOf(isNew(step)) }
    // Whether the form of this step has been opened by itself. That happens once.
    var formOpened by rememberSaveable { mutableStateOf(false) }

    val saved = book.takeIf { finished }
    val form = model.form
    fun has(one: SetupStep) = when (one) {
        SetupStep.BUDGET -> saved != null && saved.hasBudgets()
        SetupStep.PAYDAY -> false
        else -> true
    }

    fun turnTo(next: SetupStep) {
        demo = isNew(next)
        formOpened = false
        step = next
        val before = ahead
        if (before != null && next.ordinal > before) {
            ahead = next.ordinal
            if (finished) model.setupReached(next.ordinal)
        }
    }
    fun leave() {
        model.snack?.let { model.dismiss(it.number) }
        app.setup = null
        if (opened.fromSettings) model.open(Form.Settings)
    }
    fun goOn() {
        val next = SetupStep.entries.getOrNull(step.ordinal + 1)
        if (next != null) return turnTo(next)
        if (ahead != null) model.setupReached(null)
        sounds.play(Sound.SAVED)
        leave()
    }
    fun goBack() {
        when {
            // Only shown again, over what was there.
            demo && (formOpened || !isNew(step)) -> demo = false
            step.ordinal == 0 -> if (finished) leave() else demo = true
            else -> {
                step = SetupStep.entries[step.ordinal - 1]
                demo = false
                formOpened = false
            }
        }
    }
    val frame = remember { StepFrame() }
    SideEffect {
        frame.onClosed = { if (!has(step)) goBack() }
        frame.onSkip = {
            model.close()
            goOn()
        }.takeIf { step != SetupStep.BILLS }
    }

    // The first account is saved, so everything else can be done with the app's own forms.
    LaunchedEffect(finished) {
        if (first && finished) {
            first = false
            turnTo(SetupStep.BILLS)
        }
    }
    LaunchedEffect(step, demo, saved != null, form == null) {
        if (saved == null || demo || form != null) return@LaunchedEffect
        if (formOpened) {
            // There is one payday to a person, so with that saved the step is done.
            if (step == SetupStep.PAYDAY) goOn()
            return@LaunchedEffect
        }
        when (step) {
            SetupStep.PAYDAY -> model.open(Form.PaySetting(saved.toPayDraft(), fromPlan = true))
            SetupStep.BUDGET -> if (!has(step)) model.open(Form.Budget(saved.newBudget(LocalDate.now())))
            else -> Unit
        }
        formOpened = true
    }
    // What was typed in the widget's bar goes before the rest of the setup, but not before a form being filled in.
    LaunchedEffect(app.asked, finished) {
        if (app.asked != null && finished) {
            frame.leave {
                model.close()
                app.setup = null
            }
        }
    }
    if (saved != null) OpenReceipts(app, model, saved)
    HearSaves(model, waiting = false)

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
    LaunchedEffect(step, greeting) { if (!greeting && step.clip != Clip.IDLE) player.play(step.clip) }

    // Before anything is saved there is nothing behind the first demo.
    val canGoBack = !greeting && (finished || !demo || step.ordinal > 0)
    BackHandler(enabled = canGoBack, onBack = ::goBack)
    // The same as the phone's own Back, so that a form being filled in asks first.
    val phoneBack = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    Surface(Modifier.fillMaxSize().testTag("screen_Start"), color = MaterialTheme.colorScheme.background) {
        Box {
            // Nothing of the page is there yet for a screen reader either.
            Column(
                (if (greeting) Modifier.clearAndSetSemantics {} else Modifier)
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            ) {
                // Not the first one for someone who set up long ago. It stays as it was while one is added here.
                val again = remember(step, saved == null) { saved?.done?.isNotEmpty() == true }
                Head(
                    step,
                    if (step == SetupStep.ENTRY && again) R.string.start_entry_again else step.title,
                    demo,
                    onBack = { phoneBack?.onBackPressed(); Unit }.takeIf { canGoBack && (step.ordinal > 0 || !finished) },
                    onLater = { frame.leave { model.close(); leave() } }
                        .takeIf { finished && !(demo && formOpened) },
                    fromSettings = opened.fromSettings,
                    onShow = { demo = true },
                    modifier = Modifier.coming(coming, (-24).dp),
                )
                Box(Modifier.weight(1f)) {
                    when {
                        demo -> Demo(
                            step = step,
                            playing = !greeting,
                            coming = coming,
                            player = player,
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
                            onSkip = ::goOn.takeIf { finished && !formOpened && step != SetupStep.BILLS },
                            onDone = { demo = false },
                        )
                        !finished && step == SetupStep.PAYDAY -> FirstPay(draft, onDraft, ::goOn)
                        !finished -> FirstAccounts(draft, onDraft) {
                            app.setup = Setup(SetupStep.BILLS, ahead = SetupStep.BILLS.ordinal)
                            sounds.play(Sound.SAVED)
                            model.finishSetup(draft)
                        }
                        saved == null -> Unit
                        // The app's own form, in the frame of this step.
                        form != null && !form.sheet -> CompositionLocalProvider(LocalStep provides frame) {
                            OpenForm(form, saved, model, app, onLock = {})
                        }
                        step == SetupStep.EXTRAS -> Extras(app.preferences, player, onDone = ::goOn)
                        step == SetupStep.ENTRY -> FirstEntry(saved, model, player, onTakePhoto, onChoosePicture, ::goOn)
                        else -> There(step, saved, model, onNext = ::goOn)
                    }
                }
            }
            // On top, so that a tap is not for the page that is still to come.
            if (arrived.value < 1f) {
                Greeting({ arrived.value }, place.size, onStart = { greeting = false }, onRestore) { middle = it }
            }
            // An entry to check slides up over the step it was typed on.
            if (saved != null && form?.sheet == true) OpenForm(form, saved, model, app, onLock = {})
        }
    }
}

/** Fades in from [far] below, or above for less than nothing, as [into] goes to 1. */
private fun Modifier.coming(into: () -> Float, far: Dp) = graphicsLayer {
    alpha = into()
    translationY = far.toPx() * (1f - alpha)
}

/** Which step this is, what it is about, and the ways out of it. */
@Composable
private fun Head(
    step: SetupStep,
    @StringRes title: Int,
    demo: Boolean,
    onBack: (() -> Unit)?,
    onLater: (() -> Unit)?,
    fromSettings: Boolean,
    onShow: () -> Unit,
    modifier: Modifier,
) {
    val density = LocalDensity.current
    // The keyboard leaves room for little else than the field that is typed in.
    val typing = WindowInsets.ime.getBottom(density) > 0
    Column(modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, bottom = 8.dp)) {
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
            Dots(step, Modifier.padding(start = 4.dp).weight(1f))
            if (onLater != null && fromSettings) {
                CloseButton(stringResource(R.string.close), onLater, Modifier.testTag("start_later"))
            } else if (onLater != null) {
                TextButton(onLater, Modifier.heightIn(min = 48.dp).testTag("start_later"), sound = Sound.CLOSE) {
                    Text(stringResource(R.string.start_later), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        // As tall as it is with the button, so that the title stays where it is when the demo makes way.
        Row(Modifier.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(title),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
            )
            if (!demo && step.demo) {
                TextButton(onShow, Modifier.heightIn(min = 48.dp).testTag("start_show")) {
                    Text(stringResource(R.string.start_show), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        // While the demo plays, Gama-chan says it.
        if (!demo && !typing && step != SetupStep.EXTRAS) {
            Text(
                stringResource(step.said),
                Modifier.padding(top = 2.dp, end = 8.dp).testTag("start_said"),
                style = MaterialTheme.typography.bodyMedium,
                color = softer(),
            )
        }
    }
}

/** Which step this is: the dot of it is longer. */
@Composable
private fun Dots(step: SetupStep, modifier: Modifier) {
    val said = stringResource(R.string.start_step, step.ordinal + 1, SetupStep.entries.size)
    Row(
        modifier.clearAndSetSemantics { contentDescription = said },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        SetupStep.entries.forEach { one ->
            val wide by animateDpAsState(if (one == step) 24.dp else 8.dp, label = "dot")
            val colors = MaterialTheme.colorScheme
            Spacer(
                Modifier
                    .width(wide)
                    .height(8.dp)
                    .background(if (one <= step) colors.primary else colors.onSurface.copy(alpha = 0.16f), CircleShape),
            )
        }
    }
}

/**
 * The demo of a step, with the tab where the thing lives and what Gama-chan says to it. It plays over and over until
 * the owner goes on, so that there is time to follow it.
 */
@Composable
private fun Demo(
    step: SetupStep,
    playing: Boolean,
    coming: () -> Float,
    player: MascotPlayer,
    figure: Modifier,
    onSkip: (() -> Unit)?,
    onDone: () -> Unit,
) {
    val sounds = LocalSounds.current
    Column(Modifier.fillMaxSize()) {
        StepPage(Modifier.weight(1f).coming(coming, 36.dp).testTag("start_demo")) {
            when (step) {
                SetupStep.ACCOUNTS -> AccountsDemo(playing)
                SetupStep.PAYDAY -> PaydayDemo(playing)
                SetupStep.BILLS -> BillDemo(playing)
                SetupStep.SAFE -> SafeDemo(playing)
                SetupStep.BUDGET -> BudgetDemo(playing)
                SetupStep.ENTRY -> AddDemo(playing)
                SetupStep.EXTRAS -> Unit
            }
            if (step.tab != null) Lives(step.tab, playing)
        }
        Foot {
            MascotSays(
                player = player,
                line = stringResource(step.said),
                aloud = true,
                figure = figure,
                bubble = Modifier.coming(coming, 0.dp),
                onTap = {
                    sounds.play(Sound.MASCOT)
                    player.play(Clip.POKED)
                },
            )
            Actions(R.string.start_go, "start_go", onDone, Modifier.coming(coming, 36.dp), playing, onSkip)
        }
    }
}

/** The tabs with the one where this is found lit up. Only a picture: nothing in it can be pressed. */
@Composable
private fun Lives(tab: Tab, playing: Boolean) {
    var lit by remember(tab) { mutableStateOf(false) }
    LaunchedEffect(tab, playing) {
        if (playing) {
            delay(LIGHT_MILLIS)
            lit = true
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(R.string.start_lives, stringResource(tab.label)),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyMedium,
            color = softer(),
            textAlign = TextAlign.Center,
        )
        TabBar(if (lit) tab else Tab.Home, onSelect = null, band = rememberRubberBand())
    }
}

/** What a step shows between its title and its buttons. */
@Composable
internal fun StepPage(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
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
internal fun Foot(content: @Composable ColumnScope.() -> Unit) {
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
internal fun Actions(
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
internal fun SkipButton(onSkip: () -> Unit, enabled: Boolean = true) {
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
            Actions(R.string.start_set_up, "start_set_up", onStart)
            // On a new phone, a backup takes the place of all of this.
            TextButton(onRestore, Modifier.heightIn(min = 48.dp).testTag("setup_restore"), sound = Sound.OPEN) {
                Text(stringResource(R.string.settings_restore), style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}
