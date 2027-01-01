package com.supertaku.gamachan.accounts

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.ui.BankMark
import com.supertaku.gamachan.ui.FittedBalance
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.PrintedMark
import com.supertaku.gamachan.ui.PurseLook
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.purseLook
import com.supertaku.gamachan.ui.stackedCard
import com.supertaku.gamachan.ui.stitched
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.SettleEasing
import kotlin.math.exp
import kotlinx.coroutines.launch

/**
 * The [accounts] with the front card first: as they were left, [order] naming them by id, and any that is not in it
 * yet at the back.
 */
fun frontFirst(accounts: List<AccountRow>, order: List<Long>): List<AccountRow> =
    order.mapNotNull { id -> accounts.find { it.id == id } } + accounts.filter { it.id !in order }

/** The width of a bank card for each unit of its height, as every real one has it. */
private const val CARD_SHAPE = 1.586f

private val CardCorners = RoundedCornerShape(18.dp)
private val ChipGold = Color(0xFFE2C779)
private val ChipLine = Color(0xFF8F7430)

/** What shows of each card behind the front one: its name and its balance. */
private val PEEK = 54.dp

/** How far the front card is slid before it goes to the back. */
private val FAR = 84.dp

/** Switches between the grid and the stacked cards. */
@Composable
internal fun LayoutSwitch(stacked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.floating(RoundedCornerShape(26.dp)).padding(4.dp).selectableGroup()) {
        LayoutChoice(LiveIcons.Grid, R.string.accounts_grid, "accounts_grid", !stacked) { onChange(false) }
        LayoutChoice(LiveIcons.Stack, R.string.accounts_stacked, "accounts_stacked", stacked) { onChange(true) }
    }
}

@Composable
private fun LayoutChoice(icon: LiveIcon, name: Int, tag: String, on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(22.dp)
    val said = stringResource(name)
    val change = tween<Color>(if (LocalMotion.current) 220 else 0)
    val back by animateColorAsState(if (on) colors.primary else colors.primary.copy(alpha = 0f), change, label = "back")
    val ink by animateColorAsState(if (on) colors.onPrimary else colors.onSurfaceVariant, change, label = "ink")
    Box(
        Modifier
            .clip(shape)
            .background(back, shape)
            .selectable(selected = on, role = Role.Tab, onClick = heard(Sound.CHOOSE, onClick))
            .size(50.dp, 44.dp)
            .semantics { contentDescription = said }
            .testTag(tag),
        contentAlignment = Alignment.Center,
    ) { LiveIcon(icon, { 1f }, ink) }
}

/**
 * The accounts as bank cards, one on another. The front one is slid away in any direction to go to the back, and a tap
 * on one behind it brings that to the front. A tap on the front one opens it. [cards] has the front one first.
 */
@Composable
internal fun CardStack(
    cards: List<AccountRow>,
    book: Book,
    onOrder: (List<Long>) -> Unit,
    onOpen: (AccountRow) -> Unit,
    modifier: Modifier = Modifier,
    /** Has a card come from its place in the other layout, by the id of its account. */
    moves: @Composable (Long) -> Modifier = { Modifier },
) {
    val peek = PEEK * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val motion = LocalMotion.current
    val ids = cards.map { it.id }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val tall = maxOf(maxWidth / CARD_SHAPE, peek * 3.4f)
        Box(Modifier.fillMaxWidth().height(peek * (cards.size - 1) + tall)) {
            // Always in the same order here, so that each keeps its place in the tree while it moves.
            cards.sortedBy { it.id }.forEach { account ->
                key(account.id) {
                    val place = ids.indexOf(account.id)
                    val down by animateDpAsState(
                        peek * (cards.size - 1 - place),
                        if (motion) spring(0.78f, Spring.StiffnessMediumLow) else snap(),
                        label = "place",
                    )
                    BankCard(
                        account,
                        formatPesos(book.balance(account)),
                        front = place == 0,
                        onTap = { if (place == 0) onOpen(account) else onOrder(listOf(account.id) + (ids - account.id)) },
                        onAway = { onOrder(ids - account.id + account.id) },
                        canLeave = cards.size > 1,
                        modifier = Modifier
                            .zIndex((cards.size - place).toFloat())
                            .offset { IntOffset(0, down.roundToPx()) }
                            .then(moves(account.id))
                            .fillMaxWidth()
                            .height(tall),
                    )
                }
            }
        }
    }
}

@Composable
private fun BankCard(
    account: AccountRow,
    balance: String,
    front: Boolean,
    canLeave: Boolean,
    onTap: () -> Unit,
    onAway: () -> Unit,
    modifier: Modifier,
) {
    val look = remember(account) { purseLook(account) }
    val toFront = stringResource(R.string.card_to_front)
    val toBack = stringResource(R.string.card_to_back)
    val open = stringResource(R.string.card_open)
    val away by rememberUpdatedState(onAway)
    // The balance is at the top while only the top shows.
    val behind by animateFloatAsState(if (front) 0f else 1f, tween(if (LocalMotion.current) 200 else 0), label = "behind")
    Box(
        modifier
            .slidesAway(front && canLeave) { away() }
            .floating(CardCorners, Color.Transparent)
            .clip(CardCorners)
            .then(
                look.art?.let { Modifier.stackedCard(it) }
                    ?: Modifier.background(look.leather).border(1.dp, Color.White.copy(alpha = 0.22f), CardCorners),
            )
            .clickable(
                onClickLabel = if (front) open else toFront,
                role = Role.Button,
                onClick = heard(if (front) Sound.ACCOUNT else Sound.CHOOSE, onTap),
            )
            .semantics {
                if (front && canLeave) customActions = listOf(CustomAccessibilityAction(toBack) { away(); true })
            }
            .testTag("account_row_${account.id}"),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, top = 11.dp, end = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    account.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    stringResource(if (account.forSpending) R.string.for_spending else R.string.savings),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
            if (!front) {
                Text(
                    balance,
                    Modifier.graphicsLayer { alpha = behind },
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
            }
        }
        if (front && look.art != null) {
            PicturedFoot(balance, look, Modifier.align(Alignment.BottomStart))
        } else if (front) {
            Chip(Modifier.align(Alignment.CenterStart).padding(start = 18.dp))
            BankMark(account.name, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 14.dp))
            Spacer(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 18.dp, end = 18.dp, bottom = 66.dp)
                    .fillMaxWidth()
                    .height(2.dp)
                    .stitched(look.thread),
            )
            Text(
                balance,
                Modifier.align(Alignment.BottomStart).padding(start = 18.dp, bottom = 14.dp),
                style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.5).sp),
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}

/** What the app writes at the bottom of a card that is a picture: the balance, and the mark where it has none yet. */
@Composable
private fun PicturedFoot(balance: String, look: PurseLook, modifier: Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FittedBalance(
            balance,
            MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.5).sp),
            Modifier.weight(1f),
        )
        val ink = look.art?.ink
        if (look.bank != null && ink != null) PrintedMark(look.bank, ink, Alignment.Center)
    }
}

/** The gold contacts of a bank card. Only looks. */
@Composable
private fun Chip(modifier: Modifier) {
    val shape = RoundedCornerShape(7.dp)
    Spacer(
        modifier.size(42.dp, 31.dp).background(ChipGold, shape).border(1.dp, ChipLine, shape).drawBehind {
            val wide = 1.dp.toPx()
            val third = size.width / 3
            listOf(third, third * 2).forEach { x -> drawLine(ChipLine, Offset(x, 0f), Offset(x, size.height), wide) }
            listOf(0f, third * 2).forEach { x ->
                drawLine(ChipLine, Offset(x, size.height / 2), Offset(x + third, size.height / 2), wide)
            }
        },
    )
}

/** Follows the finger, and far enough away calls [onAway] and comes back from there. Nearer it only comes back. */
private fun Modifier.slidesAway(on: Boolean, onAway: () -> Unit): Modifier = composed {
    val moved = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    graphicsLayer {
        translationX = moved.value.x
        translationY = moved.value.y
        rotationZ = moved.value.x / size.width * 9f
    }.pointerInput(on, motion) {
        if (!on) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var at = Offset.Zero
            val start = awaitTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                at = over
            } ?: return@awaitEachGesture
            scope.launch { moved.snapTo(at) }
            follow(start) {
                at += it
                scope.launch { moved.snapTo(at) }
            }
            scope.launch {
                if (at.getDistance() > FAR.toPx()) {
                    // Clear of the others first, so that it is not seen to pass through them.
                    val clear = at * (size.height * 0.95f / at.getDistance())
                    if (motion && at.getDistance() < clear.getDistance()) moved.animateTo(clear, tween(150, easing = SettleEasing))
                    onAway()
                }
                if (motion) moved.animateTo(Offset.Zero, spring(0.72f, Spring.StiffnessMediumLow)) else moved.snapTo(Offset.Zero)
            }
        }
    }
}

/**
 * Gives a little to a finger that drags it, less the further it goes, and springs back. It starts with a drag to a
 * side, or in any direction once held: up and down at once is for scrolling the page.
 */
internal fun Modifier.rubberBand(): Modifier = composed {
    val moved = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    val scope = rememberCoroutineScope()
    val motion = LocalMotion.current
    zIndex(if (moved.value == Offset.Zero) 0f else 1f).graphicsLayer {
        translationX = moved.value.x
        translationY = moved.value.y
    }.pointerInput(motion) {
        if (!motion) return@pointerInput
        val most = 44.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var at = Offset.Zero
            val start = try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        change.consume()
                        at = Offset(over, 0f)
                    }
                } ?: return@awaitEachGesture
            } catch (_: PointerEventTimeoutCancellationException) {
                awaitTouchSlopOrCancellation(down.id) { change, over ->
                    change.consume()
                    at = over
                } ?: return@awaitEachGesture
            }
            follow(start) {
                at += it
                val far = at.getDistance()
                if (far > 0f) scope.launch { moved.snapTo(at * (most * (1f - exp(-far / (most * 2.4f))) / far)) }
            }
            scope.launch { moved.animateTo(Offset.Zero, spring(0.42f, Spring.StiffnessMedium)) }
        }
    }
}

/** Every move of the finger from here until it is lifted. */
private suspend fun AwaitPointerEventScope.follow(from: PointerInputChange, onMove: (Offset) -> Unit) {
    drag(from.id) {
        onMove(it.positionChange())
        it.consume()
    }
}
