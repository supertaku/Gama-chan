package com.supertaku.gamachan

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.tappableElement
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.log.said
import com.supertaku.gamachan.ui.DiscardDialog
import com.supertaku.gamachan.ui.FlyingCoin
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.floatingBar
import com.supertaku.gamachan.ui.popIn
import com.supertaku.gamachan.ui.rememberRubberBand
import com.supertaku.gamachan.ui.theme.SettleEasing
import com.supertaku.gamachan.ui.theme.SlideEasing
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long "Saved" and its Undo stay. */
private const val SNACK_MILLIS = 6_000L

// Heights above the bottom edge, or above the phone's own buttons where it has them.
private val TABS_AT = 16.dp
private val PLUS_AT = 44.dp
private val LOG_BAR_AT = 96.dp
private val SNACK_AT = 118.dp

/** The least room at the top, for the phone's own bar. */
private val TOP_ROOM = 40.dp

/** Left free under the last row of a tab. */
private val BOTTOM_ROOM = 150.dp

/** Where Gama-chan's mouth is on Home, under the room at the top and from the left. */
private val MOUTH_DOWN = 137.dp
private val MOUTH_SIDE = 82.dp

/** The half of the + when it is in the log bar, and the space around it there. */
internal val PLUS_INSET = 46.dp

/**
 * The four tabs, with the + in the middle that opens the log bar on all of them. [adding] is whether it is open.
 */
@Composable
internal fun Tabs(
    selected: Tab,
    onSelect: (Tab) -> Unit,
    adding: Boolean,
    onAdding: (Boolean) -> Unit,
    /** Something is typed in the log bar, so leaving the app asks first. */
    unsaved: Boolean,
    onDiscard: () -> Unit,
    /** What to say for a few seconds, above the tabs. */
    snack: Snack?,
    onUndo: () -> Unit,
    onDismiss: (Int) -> Unit,
    /** Set to throw a coin to Gama-chan. Each number throws one. */
    coin: Int?,
    onCaught: () -> Unit,
    modifier: Modifier = Modifier,
    /** Is given how far it has unfolded, from 0 to 1. */
    logBar: @Composable (unfolded: () -> Float) -> Unit,
    /** Is told how much of its top and bottom to leave free around its rows. */
    content: @Composable (modifier: Modifier, top: Dp, bottom: Dp) -> Unit,
) {
    var asking by rememberSaveable { mutableStateOf(false) }
    // Back from another tab returns to Home; back on Home leaves the app.
    BackHandler(enabled = selected != Tab.Home) { onSelect(Tab.Home) }
    BackHandler(enabled = selected == Tab.Home && unsaved) { asking = true }
    BackHandler(enabled = adding) { onAdding(false) }
    if (asking) {
        DiscardDialog(
            onDiscard = {
                asking = false
                onDiscard()
            },
            onKeep = { asking = false },
        )
    }

    if (snack != null) SnackTime(snack, onDismiss)

    val density = LocalDensity.current
    // Nothing where the phone is worked by gestures: its thin line fits under the tabs.
    val buttons = with(density) { WindowInsets.tappableElement.getBottom(density).toDp() }
    val status = with(density) { WindowInsets.statusBars.getTop(density).toDp() }
    val keyboard = WindowInsets.ime
    // How far the keyboard pushes the log bar up from its place over the tabs. Read while placing.
    val pushed = {
        with(density) { max(0, keyboard.getBottom(this) + 8.dp.roundToPx() - (LOG_BAR_AT + buttons).roundToPx()) }
    }
    val band = rememberRubberBand()
    val page = MaterialTheme.colorScheme.background

    val room = moving(!adding, 460, SlideEasing, "room")
    val fog = moving(adding, 460, SettleEasing, "fog")
    val veil = moving(adding, 250, SettleEasing, "veil")
    val unfolded = moving(adding, 500, SettleEasing, "unfolded")
    // The bar is there while any of it shows.
    val barShown by remember(adding, unfolded) { derivedStateOf { adding || unfolded() > 0.01f } }

    Surface(modifier.fillMaxSize(), color = page) {
        Box {
            val sides = Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
            content(sides, maxOf(status, TOP_ROOM), BOTTOM_ROOM + buttons)

            // What scrolls behind the phone's own bar and behind the tabs fades into the page.
            Box(
                Modifier.fillMaxWidth().height(status + 8.dp).drawBehind {
                    drawRect(Brush.verticalGradient(0f to page, 0.7f to page.copy(alpha = 0.86f), 1f to page.copy(alpha = 0f)))
                },
            )
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(200.dp + buttons).drawBehind {
                    val tall = (134f + 66f * fog()).dp.toPx()
                    val from = size.height - buttons.toPx() + 24.dp.toPx() - tall
                    val solid = 0.78f - 0.26f * fog()
                    drawRect(
                        Brush.verticalGradient(
                            listOf(page.copy(alpha = 0f), page),
                            startY = from,
                            endY = from + tall * solid,
                        ),
                    )
                },
            )
            if (barShown) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = veil() }
                        .drawBehind { drawRect(page.copy(alpha = 0.55f)) }
                        .then(
                            if (adding) {
                                Modifier.clickable(remember { MutableInteractionSource() }, null) { onAdding(false) }
                            } else {
                                Modifier
                            },
                        )
                        // The × says the same to a screen reader.
                        .clearAndSetSemantics {},
                )
            }
            if (snack != null && !adding) {
                key(snack.number) {
                    SnackLine(snack, onUndo, { onDismiss(snack.number) }, sides.align(Alignment.BottomCenter).padding(bottom = SNACK_AT + buttons))
                }
            }
            TabBar(
                selected,
                {
                    onAdding(false)
                    onSelect(it)
                },
                band,
                sides.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = TABS_AT + buttons),
                room = room,
            )
            Box(sides.align(Alignment.BottomCenter).fillMaxWidth()) {
                if (barShown) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .offset { IntOffset(0, -(LOG_BAR_AT + buttons).roundToPx() - pushed()) }
                            // It follows the tab bar a little.
                            .graphicsLayer {
                                translationX = band.offset.x * 0.3f
                                translationY = band.offset.y * 0.3f
                            },
                    ) { logBar(unfolded) }
                }
                AddButton(
                    adding,
                    onClick = { onAdding(!adding) },
                    // From the middle of the tabs to the left end of the log bar, wherever that is just now.
                    moved = { wide, across, up ->
                        val give = 1f - 0.7f * across
                        Offset(
                            x = (PLUS_INSET.toPx() - wide / 2f) * across + band.offset.x * give,
                            y = -(52.dp.toPx() + pushed()) * up + band.offset.y * give,
                        )
                    },
                    Modifier.align(Alignment.BottomCenter).padding(bottom = PLUS_AT + buttons),
                )
            }
            if (coin != null) {
                key(coin) {
                    Box(sides) {
                        FlyingCoin(
                            from = PLUS_AT + 30.dp + buttons,
                            mouth = maxOf(status, TOP_ROOM) + MOUTH_DOWN,
                            side = MOUTH_SIDE,
                            onCaught = onCaught,
                        )
                    }
                }
            }
        }
    }
}

/** Takes [snack] away after a few seconds. */
@Composable
private fun SnackTime(snack: Snack, onDismiss: (Int) -> Unit) {
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(snack.number) {
        // Longer for someone who has asked the phone for more time.
        val wait = accessibility?.calculateRecommendedTimeoutMillis(
            SNACK_MILLIS,
            containsText = true,
            containsControls = true,
        ) ?: SNACK_MILLIS
        delay(wait)
        onDismiss(snack.number)
    }
}

/** The same line on a page over the tabs. */
@Composable
internal fun SnackFor(
    snack: Snack,
    onUndo: () -> Unit,
    onDismiss: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Over a locked phone: nothing of what the records say is shown. */
    quiet: Boolean = false,
) {
    SnackTime(snack, onDismiss)
    key(snack.number) { SnackLine(snack, onUndo, { onDismiss(snack.number) }, modifier, quiet) }
}

/** "Saved" with "Undo", or why Undo was refused. A swipe to either side puts it away, and what was saved stays saved. */
@Composable
private fun SnackLine(snack: Snack, onUndo: () -> Unit, onDismiss: () -> Unit, modifier: Modifier, quiet: Boolean = false) {
    val resources = LocalResources.current
    Row(
        modifier
            .swipedAway(onDismiss)
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .popIn()
            .floatingBar(RoundedCornerShape(26.dp), MaterialTheme.colorScheme.inverseSurface)
            .heightIn(min = 52.dp)
            .padding(start = 22.dp, end = 8.dp)
            .testTag("snack")
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            when (snack) {
                is Snack.Saved -> snack.logged?.said(resources, quiet) ?: stringResource(snack.said)
                is Snack.NotUndone -> snack.why
            },
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.inverseOnSurface,
            modifier = Modifier.weight(1f).padding(vertical = 10.dp),
        )
        if (snack is Snack.Saved) {
            TextButton(
                onUndo,
                Modifier.heightIn(min = 48.dp).testTag("undo"),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary),
            ) { Text(stringResource(R.string.undo), fontWeight = FontWeight.Bold) }
        }
    }
}

/** How far to the side, as a part of its width, something has to be moved to be put away. */
private const val AWAY = 0.35f

/** Follows a finger to either side. Far or fast enough it goes, and otherwise it comes back. */
@Composable
private fun Modifier.swipedAway(onGone: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val moved = remember { Animatable(0f) }
    var width by remember { mutableIntStateOf(1) }
    val fast = with(LocalDensity.current) { 600.dp.toPx() }
    val gone = rememberUpdatedState(onGone)
    val hide = stringResource(R.string.snack_hide)
    return onSizeChanged { width = it.width.coerceAtLeast(1) }
        .draggable(
            rememberDraggableState { by -> scope.launch { moved.snapTo(moved.value + by) } },
            Orientation.Horizontal,
            onDragStopped = { speed ->
                if (abs(moved.value) > width * AWAY || abs(speed) > fast) {
                    val side = if (abs(speed) > fast) speed else moved.value
                    moved.animateTo(if (side < 0) -width * 1.1f else width * 1.1f, tween(180))
                    gone.value()
                } else {
                    moved.animateTo(0f)
                }
            },
        )
        .semantics {
            dismiss(hide) {
                gone.value()
                true
            }
        }
        .graphicsLayer {
            translationX = moved.value
            alpha = 1f - (abs(moved.value) / width).coerceIn(0f, 1f)
        }
}
