package com.supertaku.gamachan.guide

import androidx.annotation.StringRes
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.Purse
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.purseLook
import com.supertaku.gamachan.ui.rimmed
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.PopEasing
import com.supertaku.gamachan.ui.theme.SettleEasing
import com.supertaku.gamachan.ui.theme.Silver
import kotlin.math.sin

private val Stage = RoundedCornerShape(22.dp)

/**
 * The seconds of a demo that plays over and over while [playing], from 0 up to [length]. On a phone that shows no
 * animations it stands at [still], where the most can be seen.
 */
@Composable
private fun rememberClock(playing: Boolean, length: Float, still: Float): FloatState {
    val motion = LocalMotion.current
    val clock = remember { mutableFloatStateOf(if (motion) 0f else still) }
    LaunchedEffect(playing, motion) {
        clock.floatValue = if (motion) 0f else still
        if (!motion || !playing) return@LaunchedEffect
        val began = withInfiniteAnimationFrameNanos { it }
        while (true) withInfiniteAnimationFrameNanos { clock.floatValue = (it - began) / 1e9f % length }
    }
    return clock
}

/** How much of the time between two moments is over, from 0 to 1. */
private fun FloatState.part(from: Float, to: Float): Float = ((floatValue - from) / (to - from)).coerceIn(0f, 1f)

private fun FloatState.settled(from: Float, to: Float): Float = SettleEasing.transform(part(from, to))

/** 1 while the finger is down at [at], for as long as a tap takes. */
private fun FloatState.tap(at: Float): Float = part(at - 0.14f, at) * (1f - part(at + 0.12f, at + 0.34f))

/** Where a finger is. It says nothing to a screen reader, like all of a demo. */
@Composable
private fun Finger(down: () -> Float, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    Spacer(
        modifier.size(44.dp).graphicsLayer {
            val by = down()
            alpha = by
            scaleX = 1.35f - 0.35f * by
            scaleY = scaleX
        }.background(ink.copy(alpha = 0.22f), CircleShape).border(2.dp, Color.White.copy(alpha = 0.8f), CircleShape),
    )
}

/** Two accounts coming in, with their balances counting up. */
@Composable
internal fun AccountsDemo(playing: Boolean) {
    val clock = rememberClock(playing, 5f, 4.5f)
    val made = listOf(
        AccountRow(kind = AccountKind.CASH, name = stringResource(R.string.type_cash)) to 1_250_00L,
        AccountRow(kind = AccountKind.EWALLET, name = "GCash") to 3_400_00L,
    )
    Row(Modifier.clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        made.forEachIndexed { index, (account, balance) ->
            val at = 0.3f + 1.4f * index
            // In whole tens, so that the figure does not flicker.
            val counted by remember(balance) {
                derivedStateOf { (balance * clock.settled(at + 0.3f, at + 1.5f)).toLong() / 10_00 * 10_00 }
            }
            Purse(
                name = account.name,
                note = stringResource(R.string.for_spending),
                balance = formatTypedPesos(if (counted + 10_00 > balance) balance else counted),
                look = purseLook(account),
                onClick = null,
                modifier = Modifier.weight(1f).graphicsLayer {
                    val into = PopEasing.transform(clock.part(at, at + 0.4f))
                    alpha = clock.part(at, at + 0.15f)
                    scaleX = 0.85f + 0.15f * into
                    scaleY = scaleX
                },
            )
        }
    }
}

/** A budget that is used up a little by each thing that is bought. */
@Composable
internal fun BudgetDemo(playing: Boolean) {
    val clock = rememberClock(playing, 6f, 5f)
    val budget = 3_000_00L
    val spent by remember { derivedStateOf { BUDGET_BUYS.sumOf { (at, much) -> if (clock.floatValue > at) much else 0L } } }
    val bar = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    FloatingCard {
        Column(Modifier.padding(vertical = 4.dp).clearAndSetSemantics {}) {
            ItemRow(
                name = stringResource(R.string.start_budget_food),
                note = stringResource(R.string.budget_spent, formatTypedPesos(spent), formatTypedPesos(budget)),
                amount = stringResource(R.string.budget_left, formatTypedPesos(budget - spent)),
                onClick = null,
                bar = {
                    Spacer(
                        Modifier.fillMaxWidth().height(9.dp).drawBehind {
                            val round = CornerRadius(size.height / 2)
                            drawRoundRect(track, cornerRadius = round)
                            var used = 0f
                            BUDGET_BUYS.forEach { (at, much) -> used += clock.settled(at, at + 0.6f) * much / budget }
                            if (used > 0f) drawRoundRect(bar, size = Size(size.width * used, size.height), cornerRadius = round)
                        },
                    )
                },
            ) { CategoryTile(CategoryLook.FOOD) }
        }
    }
}

/** When something is bought in [BudgetDemo], and for how much. */
private val BUDGET_BUYS = listOf(1f to 450_00L, 2.3f to 800_00L, 3.6f to 350_00L)

/** One word that was typed, and what it was understood as. */
@Composable
private fun Meaning(word: String, @StringRes meaning: Int, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .background(colors.primaryContainer, RoundedCornerShape(14.dp))
            .padding(horizontal = 11.dp, vertical = 5.dp),
    ) {
        Text(word, style = MaterialTheme.typography.titleSmall, color = colors.onPrimaryContainer, maxLines = 1)
        Text(
            stringResource(meaning),
            style = MaterialTheme.typography.labelSmall,
            color = colors.onPrimaryContainer,
            maxLines = 1,
        )
    }
}

/** The same without moving: what is typed, and what it becomes. */
@Composable
internal fun EntryExample() {
    val line = stringResource(R.string.log_example)
    val (amount, text, category) = remember(line) { (line.split(' ') + listOf("", "")).take(3) }
    FloatingCard {
        CardHeading(stringResource(R.string.start_entry_example))
        FlowRow(
            Modifier.padding(vertical = 4.dp).clearAndSetSemantics { contentDescription = line },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Meaning(amount, R.string.meaning_amount)
            Meaning(text, R.string.meaning_text)
            Meaning(category, R.string.meaning_category)
        }
        ItemRow(name = text, note = category, amount = formatTypedPesos(-200_00), onClick = null) {
            CategoryTile(CategoryLook.FOOD)
        }
    }
}

/** An entry typed in one line: the + opens the bar, the words are understood, and it is saved. */
@Composable
internal fun AddDemo(playing: Boolean) {
    val clock = rememberClock(playing, 8f, 4.6f)
    val line = stringResource(R.string.log_example)
    val parts = line.split(' ')
    val typed by remember(line) { derivedStateOf { line.take((line.length * clock.part(1.2f, 3.6f)).toInt()) } }
    val colors = MaterialTheme.colorScheme

    Box(
        Modifier.fillMaxWidth().height(238.dp).floating(Stage).clip(Stage).clearAndSetSemantics {},
    ) {
        // What was saved, at the top.
        Box(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp).graphicsLayer {
                val into = clock.settled(5.3f, 5.8f)
                alpha = into
                translationY = 26.dp.toPx() * (1f - into)
            },
        ) {
            ItemRow(
                name = parts.getOrElse(1) { "" },
                note = parts.getOrElse(2) { "" },
                amount = formatTypedPesos(-200_00),
                onClick = null,
            ) { CategoryTile(CategoryLook.FOOD) }
        }
        // The words as they are understood.
        Row(
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val words = listOf(
                Triple(parts.first(), R.string.meaning_amount, 2.0f),
                Triple(parts.getOrElse(1) { "" }, R.string.meaning_text, 2.9f),
                Triple(parts.getOrElse(2) { "" }, R.string.meaning_category, 3.6f),
            )
            words.forEach { (word, meaning, at) ->
                Meaning(
                    word,
                    meaning,
                    Modifier.graphicsLayer {
                        val into = PopEasing.transform(clock.part(at, at + 0.3f))
                        alpha = clock.part(at, at + 0.15f) * (1f - clock.part(5f, 5.2f))
                        scaleX = 0.7f + 0.3f * into
                        scaleY = scaleX
                    },
                )
            }
        }
        // The + in its place, which moves aside for the bar.
        val room = 16.dp
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(room)
                .fillMaxWidth()
                .height(56.dp)
                .graphicsLayer { alpha = clock.settled(0.75f, 1.1f) * (1f - clock.part(5f, 5.3f)) }
                .background(colors.background, RoundedCornerShape(20.dp))
                .padding(start = 66.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                typed,
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.size(42.dp).background(colors.primary, RoundedCornerShape(14.dp)), Alignment.Center) {
                LiveIcon(LiveIcons.Send, { 1f }, colors.onPrimary, size = 22.dp)
                Finger({ clock.tap(4.7f) })
            }
        }
        val aside by remember {
            derivedStateOf { clock.settled(0.55f, 1.05f) * (1f - clock.settled(5f, 5.5f)) }
        }
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = room).fillMaxWidth()) {
            Box(
                Modifier
                    .align(sideways(aside))
                    .padding(horizontal = lerp(0.dp, room + 5.dp, aside))
                    .size(lerp(56.dp, 46.dp, aside))
                    .background(colors.primary, RoundedCornerShape(18.dp)),
                Alignment.Center,
            ) {
                LiveIcon(
                    LiveIcons.Plus,
                    { 1f },
                    colors.onPrimary,
                    Modifier.graphicsLayer { rotationZ = 135f * aside },
                    size = 28.dp,
                )
                Finger({ clock.tap(0.5f) })
            }
        }
    }
    Format(parts)
}

private fun sideways(aside: Float) = BiasAlignment(-aside, 0f)

/** What each word of the example is for. */
@Composable
private fun Format(parts: List<String>) {
    FloatingCard {
        Column(Modifier.padding(vertical = 6.dp), Arrangement.spacedBy(9.dp)) {
            val meanings = listOf(
                parts.first() to R.string.guide_add_amount,
                parts.getOrElse(1) { "" } to R.string.guide_add_where,
                parts.getOrElse(2) { "" } to R.string.guide_add_to,
                "+" to R.string.guide_add_sign,
            )
            meanings.forEach { (word, meaning) ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        word,
                        Modifier.width(84.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(stringResource(meaning), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** The purse on Home, tapped to see how its amount came about. */
@Composable
internal fun SafeDemo(playing: Boolean) {
    val clock = rememberClock(playing, 7f, 4f)
    val open by remember { derivedStateOf { clock.settled(1.5f, 2.1f) * (1f - clock.settled(6.3f, 6.8f)) } }
    Box(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
        Column(
            Modifier
                .fillMaxWidth()
                .rimmed(LocalLook.current.hero, 22.dp, Silver, 7.dp)
                .padding(start = 22.dp, top = 24.dp, end = 22.dp, bottom = 20.dp),
        ) {
            Text(
                stringResource(R.string.safe_to_spend),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = Color.White.copy(alpha = 0.85f),
            )
            Text(formatTypedPesos(4_250_00), style = MaterialTheme.typography.displayMedium, color = Color.White)
            val rows = listOf(
                R.string.guide_safe_money to formatTypedPesos(9_000_00),
                R.string.guide_safe_bills to "−" + formatTypedPesos(3_000_00),
                R.string.guide_safe_goals to "−" + formatTypedPesos(1_750_00),
            )
            rows.forEachIndexed { index, (name, amount) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = if (index == 0) 14.dp else 8.dp)
                        .graphicsLayer {
                            // One after another, as far as the purse is open.
                            val into = ((open * 1.8f) - index * 0.4f).coerceIn(0f, 1f)
                            alpha = into
                            translationY = -10.dp.toPx() * (1f - into)
                        },
                    Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(name), Modifier.weight(1f), color = Color.White)
                    Text(amount, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        Finger({ clock.tap(1.4f) }, Modifier.align(Alignment.TopEnd).padding(top = 40.dp, end = 34.dp))
    }
}

/** A bill, a payday and a goal, each done in its turn. */
@Composable
internal fun PlanDemo(playing: Boolean) {
    val clock = rememberClock(playing, 7f, 5f)
    FloatingCard {
        Column(Modifier.padding(vertical = 4.dp).clearAndSetSemantics {}) {
            Planned(clock, 0.9f, R.string.guide_plan_bill, R.string.due_tomorrow, formatTypedPesos(1_250_00)) {
                CategoryTile(CategoryLook.BILLS)
            }
            Planned(clock, 2.5f, R.string.sweldo, R.string.due_today, "+" + formatTypedPesos(15_000_00)) {
                CategoryTile(CategoryLook.HEALTH)
            }
            ItemRow(
                name = stringResource(R.string.guide_plan_goal),
                note = stringResource(R.string.goal_to_go, formatTypedPesos(3_000_00), formatTypedPesos(10_000_00)),
                amount = "",
                onClick = null,
                bar = {
                    val track = MaterialTheme.colorScheme.outlineVariant
                    val color = MaterialTheme.colorScheme.primary
                    Spacer(
                        Modifier.fillMaxWidth().height(9.dp).drawBehind {
                            val round = CornerRadius(size.height / 2)
                            drawRoundRect(track, cornerRadius = round)
                            val full = 0.35f + 0.35f * clock.settled(4f, 5f)
                            drawRoundRect(color, size = Size(size.width * full, size.height), cornerRadius = round)
                        },
                    )
                },
            ) { CategoryTile(CategoryLook.SHOPPING) }
        }
    }
}

/** A row that is ticked at [at]. */
@Composable
private fun Planned(
    clock: FloatState,
    at: Float,
    @StringRes name: Int,
    @StringRes note: Int,
    amount: String,
    tile: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ItemRow(name = stringResource(name), note = stringResource(note), amount = amount, onClick = null) {
        Box(contentAlignment = Alignment.Center) {
            tile()
            Box(
                Modifier
                    .size(46.dp)
                    .graphicsLayer {
                        val into = PopEasing.transform(clock.part(at, at + 0.35f))
                        alpha = clock.part(at, at + 0.1f)
                        scaleX = into
                        scaleY = into
                    }
                    .background(colors.primary, RoundedCornerShape(15.dp)),
                Alignment.Center,
            ) {
                Text("✓", color = colors.onPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            }
            Finger({ clock.tap(at) })
        }
    }
}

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
    val step by remember {
        derivedStateOf {
            when {
                clock.floatValue < 1.8f -> 0
                clock.floatValue < 3f -> 1
                clock.floatValue < 5.4f -> 2
                else -> 3
            }
        }
    }
    val steps = listOf(
        R.string.guide_widget_hold,
        R.string.guide_widget_find,
        R.string.guide_widget_drag,
        R.string.guide_widget_tap,
    )
    Steps(steps, if (LocalMotion.current) step else null)
}

/** What to do, in order. The one being shown stands out. */
@Composable
private fun Steps(steps: List<Int>, now: Int?) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 4.dp), Arrangement.spacedBy(8.dp)) {
        steps.forEachIndexed { index, step ->
            val on = now == index
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(26.dp).background(if (on) colors.primary else colors.primaryContainer, CircleShape),
                    Alignment.Center,
                ) {
                    Text(
                        "${index + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (on) colors.onPrimary else colors.onPrimaryContainer,
                    )
                }
                Text(
                    stringResource(step),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                )
            }
        }
    }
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
                    stringResource(R.string.gama_remind_tomorrow),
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
