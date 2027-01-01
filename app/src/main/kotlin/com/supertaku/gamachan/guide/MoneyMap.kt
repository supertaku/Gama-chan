package com.supertaku.gamachan.guide

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.largeLetters
import com.supertaku.gamachan.ui.onTile
import com.supertaku.gamachan.ui.rimmed
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.stitched
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.Silver
import com.supertaku.gamachan.ui.tile

// The picture of how money goes through the app: pay comes in as one stream, which splits into what is taken off first
// and what is safe to spend. Each stream is as wide as its amount.

private class Share(@StringRes val name: Int, val look: CategoryLook, val pesos: Long, @DrawableRes val icon: Int = look.icon)

// Made up, in whole pesos. What is taken off first and what is safe to spend come to the pay.
private const val PAY = 20_000L
private const val BOUGHT = 200L
private val first = listOf(
    Share(R.string.plan_bills, CategoryLook.BILLS, 6_000),
    Share(R.string.installments_header, CategoryLook.SHOPPING, 2_000),
    Share(R.string.plan_utang, CategoryLook.LOAN, 1_000),
    Share(R.string.plan_goals, CategoryLook.SALARY, 2_000),
    Share(R.string.sum_cushion, CategoryLook.BALANCE, 500, R.drawable.ic_category_cushion),
)
private val safe = listOf(
    Share(R.string.map_food, CategoryLook.FOOD, 4_000),
    Share(R.string.map_fares, CategoryLook.TRANSPORT, 1_500),
    Share(R.string.map_fun, CategoryLook.FUN, 1_000),
    Share(R.string.slices_rest, CategoryLook.OTHER, 2_000),
)
private val FIRST = first.sumOf { it.pesos }
private val SAFE = safe.sumOf { it.pesos }

private fun example(pesos: Long) = formatTypedPesos(pesos * 100)

private val Card = RoundedCornerShape(24.dp)
private val Leather = Color(0xFF2F7345)
private val PaleGold = Color(0xFFF2D88F)
private val DeepGold = Color(0xFFD5A94C)
private val CoinEdge = Color(0xFFB08A35)

/** What is still to come is this faint. */
private const val FAINT = 0.16f

/** How many seconds a coin takes from the top of a stream to its end. */
private const val FALL = 2.6f

/** The parts up to [reached] are there. Where it is told bit by bit, the last of them is in view and the rest is faint. */
@Composable
internal fun MoneyMap(modifier: Modifier = Modifier, reached: Int? = null) {
    val colors = MaterialTheme.colorScheme
    val hero = LocalLook.current.hero
    val clock = rememberClock(playing = true, length = FALL, still = FALL / 2)
    val places = remember { List(6) { BringIntoViewRequester() } }
    LaunchedEffect(reached) { if (reached != null) places[reached - 1].bringIntoView() }

    @Composable
    fun part(number: Int): Modifier {
        val isThere = reached == null || number <= reached
        val there by animateFloatAsState(
            if (isThere) 1f else FAINT,
            if (LocalMotion.current) tween(500) else snap(),
            label = "there",
        )
        return Modifier
            .bringIntoViewRequester(places[number - 1])
            .graphicsLayer { alpha = there }
            .then(if (isThere) Modifier else Modifier.clearAndSetSemantics {})
    }

    Column(modifier.fillMaxWidth().testTag("money_map")) {
        Pay(part(1))
        Streams(part(2), clock, Stream(HALF, WHOLE, HALF, WHOLE, DeepGold, lerp(DeepGold, Leather, 0.45f)), high = 58.dp)
        Accounts(part(2))
        val kept = WHOLE * FIRST / PAY
        val left = WHOLE * SAFE / PAY
        if (largeLetters()) {
            // Side by side there is no room for the words.
            Streams(part(3), clock, Stream(HALF, kept, HALF, kept, Leather, CategoryLook.BILLS.color))
            TakenFirst(part(3).fillMaxWidth())
            Streams(part(4), clock, Stream(HALF, left, HALF, left, Leather, hero))
            SafeToSpend(part(4).fillMaxWidth())
            Streams(part(5), clock, Stream(HALF, left, HALF, left, hero, colors.primary))
        } else {
            Box {
                // Side by side where they begin, as they are one until there.
                val fork = HALF - WHOLE / 2
                Streams(part(3), clock, Stream(fork + kept / 2, kept, LEFT, kept, Leather, CategoryLook.BILLS.color), high = 64.dp)
                Streams(part(4), clock, Stream(fork + kept + left / 2, left, RIGHT, left, Leather, hero), high = 64.dp)
            }
            Row(Modifier.height(IntrinsicSize.Min), Arrangement.spacedBy(12.dp)) {
                TakenFirst(part(3).weight(1f).fillMaxHeight())
                SafeToSpend(part(4).weight(1f).fillMaxHeight())
            }
            Streams(part(5), clock, Stream(RIGHT, left, RIGHT, left, hero, colors.primary))
        }
        Bought(part(5))
        Streams(part(6), clock, Stream(HALF, THIN, HALF, THIN, colors.primary, DeepGold))
        NextPayday(part(6))
        Text(
            stringResource(R.string.map_example),
            Modifier.padding(start = 4.dp, top = 14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
        )
    }
}

// Places across the page and widths of a stream, as parts of its width.
private const val HALF = 0.5f
private const val LEFT = 0.24f
private const val RIGHT = 0.76f
private const val WHOLE = 0.3f
private const val THIN = 0.07f

private class Stream(val from: Float, val wide: Float, val to: Float, val end: Float, val start: Color, val finish: Color)

/** Money on its way from one card to the next, with coins in it. It goes a little under both cards. */
@Composable
private fun Streams(modifier: Modifier, clock: FloatState, stream: Stream, high: Dp = 46.dp) {
    Spacer(
        modifier.fillMaxWidth().height(high).drawWithCache {
            val top = 0f
            val low = size.height
            val path = Path().apply {
                val a = size.width * (stream.from - stream.wide / 2)
                val b = size.width * (stream.from + stream.wide / 2)
                val c = size.width * (stream.to - stream.end / 2)
                val d = size.width * (stream.to + stream.end / 2)
                moveTo(a, top)
                lineTo(b, top)
                cubicTo(b, low * 0.55f, d, low * 0.45f, d, low)
                lineTo(c, low)
                cubicTo(c, low * 0.45f, a, low * 0.55f, a, top)
                close()
            }
            val fill = Brush.verticalGradient(listOf(stream.start.copy(alpha = 0.62f), stream.finish.copy(alpha = 0.5f)))
            val coin = 5.dp.toPx()
            // One for each so much of the width, each on its own way down.
            val lanes = if (stream.wide > 0.2f) listOf(-0.28f, 0.05f, 0.3f) else if (stream.wide > 0.1f) listOf(-0.2f, 0.2f) else listOf(0f)
            onDrawBehind {
                drawPath(path, fill)
                lanes.forEachIndexed { index, lane ->
                    val at = (clock.floatValue / FALL + index * 0.37f) % 1f
                    // The same curve as the sides of the stream.
                    val rest = 1f - at
                    val bend = 3 * rest * at * at + at * at * at
                    val x = size.width * ((stream.from + stream.wide * lane) * (1f - bend) + (stream.to + stream.end * lane) * bend)
                    val y = low * (3 * rest * rest * at * 0.55f + 3 * rest * at * at * 0.45f + at * at * at)
                    val seen = (minOf(at, rest) / 0.18f).coerceIn(0f, 1f)
                    drawCircle(CoinEdge, coin, Offset(x, y), alpha = seen)
                    drawCircle(PaleGold, coin * 0.74f, Offset(x, y), alpha = seen)
                }
            }
        },
    )
}

@Composable
private fun Pay(modifier: Modifier) {
    val shine = Brush.linearGradient(listOf(PaleGold, Gold, DeepGold))
    Panel(modifier.fillMaxWidth().floating(Card, Color.Transparent).background(shine, Card), OnGold) {
        val large = largeLetters()
        Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Badge(1)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.map_pay), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.map_pay_note), style = MaterialTheme.typography.bodySmall)
                if (large) Text(example(PAY), style = MaterialTheme.typography.titleLarge)
            }
            if (!large) Text(example(PAY), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/** A purse, with the cards in it looking out. */
@Composable
private fun Accounts(modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(20.dp)) {
            listOf(Color(0xFF2B5C8A), DeepGold, Color(0xFF8A3B46)).forEachIndexed { index, color ->
                Spacer(
                    Modifier
                        .padding(start = (18 + index * 10).dp, end = (38 - index * 10).dp)
                        .offset(y = (index * 6).dp)
                        .fillMaxWidth()
                        .height(34.dp)
                        .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.22f), color)), RoundedCornerShape(12.dp)),
                )
            }
        }
        Panel(
            Modifier.fillMaxWidth().floating(Card, Color.Transparent).rimmed(Leather, 24.dp, Silver, 5.dp).padding(top = 5.dp),
            Color.White,
        ) {
            Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Badge(2)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.map_accounts), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.map_accounts_note), style = MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.fillMaxWidth().height(2.dp).stitched(Color.White.copy(alpha = 0.34f)))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.type_cash, R.string.type_bank, R.string.type_ewallet).forEach {
                    Text(
                        stringResource(it),
                        Modifier.background(Color.White.copy(alpha = 0.14f), CircleShape).padding(horizontal = 14.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun TakenFirst(modifier: Modifier) {
    Panel(modifier.floating(Card), MaterialTheme.colorScheme.onSurface, 14.dp) {
        Heading(3, R.string.map_first, example(FIRST), stringResource(R.string.map_first_kept))
        Bar(first.map { it.pesos to it.look.color })
        Shares(first, onHero = false)
    }
}

@Composable
private fun SafeToSpend(modifier: Modifier) {
    val hero = LocalLook.current.hero
    val fill = Modifier
        .floating(Card, Color.Transparent)
        .background(Brush.verticalGradient(listOf(lerp(hero, Color.White, 0.1f), hero)), Card)
    Panel(modifier.then(fill), Color.White, 14.dp) {
        Heading(4, R.string.safe_to_spend, example(SAFE), stringResource(R.string.map_safe_yours))
        Bar(safe.mapIndexed { index, share -> share.pesos to Color.White.copy(alpha = 0.95f - 0.2f * index) })
        Shares(safe, onHero = true)
    }
}

/** One thing that is bought, and what it does to safe to spend. */
@Composable
private fun Bought(modifier: Modifier) {
    Panel(modifier.fillMaxWidth().floating(Card), MaterialTheme.colorScheme.onSurface) {
        Title(5, R.string.map_entries, R.string.map_entries_note)
        val before = example(SAFE)
        val after = example(SAFE - BOUGHT)
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background, RoundedCornerShape(16.dp))
                .padding(12.dp),
            Arrangement.spacedBy(10.dp),
        ) {
            ShareRow(stringResource(R.string.map_lunch), example(-BOUGHT), CategoryLook.FOOD, onHero = false)
            val said = stringResource(R.string.map_goes_down, before, after)
            FlowRow(
                Modifier.clearAndSetSemantics { contentDescription = said },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.safe_to_spend), style = MaterialTheme.typography.bodySmall, color = softer())
                Text("$before  →  $after", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun NextPayday(modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Panel(
        modifier.fillMaxWidth().floating(Card, colors.primaryContainer),
        colors.onPrimaryContainer,
    ) {
        Title(6, R.string.map_next, R.string.map_next_note)
    }
}

@Composable
private fun Panel(modifier: Modifier, ink: Color, pad: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides ink) {
        Column(modifier.padding(pad), Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
private fun Badge(number: Int) {
    val ink = LocalContentColor.current
    NumberDot(number, ink.copy(alpha = 0.13f), ink)
}

@Composable
private fun Title(number: Int, @StringRes name: Int, @StringRes note: Int) {
    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Badge(number)
        Column(Modifier.weight(1f)) {
            Text(stringResource(name), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = softer())
        }
    }
}

@Composable
private fun Heading(number: Int, @StringRes name: Int, amount: String, note: String) {
    Column(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Badge(number)
            Text(stringResource(name), style = MaterialTheme.typography.titleSmall)
        }
        Column {
            Text(amount, style = MaterialTheme.typography.headlineSmall)
            Text(note, style = MaterialTheme.typography.labelMedium, color = softer())
        }
    }
}

/** How an amount is made up, as one bar in pieces. */
@Composable
private fun Bar(pieces: List<Pair<Long, Color>>) {
    Spacer(
        Modifier.fillMaxWidth().height(8.dp).drawBehind {
            val gap = 2.dp.toPx()
            val room = size.width - gap * (pieces.size - 1)
            val all = pieces.sumOf { it.first }
            var at = 0f
            pieces.forEach { (pesos, color) ->
                val wide = room * pesos / all
                drawRoundRect(color, Offset(at, 0f), Size(wide, size.height), CornerRadius(size.height / 2))
                at += wide + gap
            }
        },
    )
}

@Composable
private fun Shares(shares: List<Share>, onHero: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        shares.forEach { ShareRow(stringResource(it.name), example(it.pesos), it.look, onHero, it.icon) }
    }
}

@Composable
private fun ShareRow(name: String, amount: String, look: CategoryLook, onHero: Boolean, @DrawableRes icon: Int = look.icon) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).background(if (onHero) Color.White.copy(alpha = 0.14f) else look.tile(), RoundedCornerShape(11.dp)),
            Alignment.Center,
        ) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = if (onHero) Color.White else look.onTile())
        }
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.labelMedium, color = softer())
            Text(amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
    }
}
