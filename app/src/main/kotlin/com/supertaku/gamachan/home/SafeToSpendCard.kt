package com.supertaku.gamachan.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.Slices
import com.supertaku.gamachan.engine.SafeToSpend
import com.supertaku.gamachan.engine.SafeToSpendParts
import com.supertaku.gamachan.ui.CoinInk
import com.supertaku.gamachan.ui.CountingAmount
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.look
import com.supertaku.gamachan.ui.oneLine
import com.supertaku.gamachan.ui.popIn
import com.supertaku.gamachan.ui.rimmed
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.stitched
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.ui.theme.PopEasing
import com.supertaku.gamachan.ui.theme.SettleEasing
import com.supertaku.gamachan.ui.wholePesos
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private val CORNER = 30.dp
private val CardShape = RoundedCornerShape(CORNER)
private val Rim = Color(0xFFA9B7B2)
private val RimEdge = Color(0xFF5F716A)

/** The peso sign on the coin of payday. */

/** Small words on the dark green card. */
private val PaleMint = Color(0xFFC4EAD5)

/** What is left at the end of the sum. */
private val LeftGreen = Color(0xFF7FE0AE)

/** Today, on the way to payday. */
private val TodayMint = Color(0xFFBFE8D2)

private val HeroShadow =
    Shadow(radius = 36.dp, color = Color(0x42073022), offset = DpOffset(0.dp, 18.dp))

/** More days than this until payday are too many to draw one by one. */
private const val MOST_DAYS = 31L

/**
 * Safe to spend as a purse. A tap opens the clasp and shows how the amount was worked out. With no payday
 * ahead there is nothing to count up to, so it asks for a pay date instead.
 */
@Composable
internal fun SafeToSpendCard(
    home: Home,
    today: LocalDate,
    onAddPayDate: () -> Unit,
    modifier: Modifier = Modifier,
    startOpen: Boolean = false,
) {
    var opened by rememberSaveable { mutableStateOf(startOpen) }
    val parts = home.parts
    val open = opened && parts != null
    val sounds = LocalSounds.current
    val motion = LocalMotion.current

    Box(modifier.fillMaxWidth()) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .dropShadow(CardShape, HeroShadow)
                    .rimmed(LocalLook.current.hero, CORNER, Rim, 9.dp, RimEdge)
                    .clip(CardShape)
                    .padding(top = 9.dp),
            ) {
                if (parts == null) {
                    NoPayday(onAddPayDate)
                } else {
                    Summary(home, parts, today, open) {
                        sounds.play(Sound.PURSE)
                        opened = !opened
                    }
                    AnimatedVisibility(
                        open,
                        enter = if (motion) {
                            expandVertically(tween(500, easing = SettleEasing))
                        } else {
                            EnterTransition.None
                        },
                        exit = if (motion) {
                            shrinkVertically(tween(320, easing = SettleEasing)) + fadeOut(tween(180))
                        } else {
                            ExitTransition.None
                        },
                    ) { Sum(parts, home.slices, today) }
                }
            }
        }
        Clasp(open, Modifier.align(Alignment.TopCenter))
    }
}

/** The part that is tapped. A screen reader hears it as one button, and whether the sum is showing. */
@Composable
private fun Summary(home: Home, parts: SafeToSpendParts, today: LocalDate, open: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (open) R.string.sum_open else R.string.sum_closed)
    val payday = shortDay(parts.payday, today)
    val days = ChronoUnit.DAYS.between(today, parts.payday)
    val guide = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = state }
            .testTag("safe_to_spend")
            .padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 22.dp),
    ) {
        FlowRow(
            Modifier.fillMaxWidth().padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.safe_to_spend),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = PaleMint,
                modifier = Modifier.padding(end = 12.dp),
            )
            SeeHow(open)
        }
        when (val safe = home.safe) {
            is SafeToSpend.Enough -> {
                val exact = formatPesos(safe.amount)
                Fitted(exact, MaterialTheme.typography.displayLarge) {
                    CountingAmount(safe.amount, it, Modifier.oneLine(it.fontSize))
                }
                Text(stringResource(R.string.per_day, formatPesos(wholePesos(safe.perDay)), payday), Modifier.padding(top = 2.dp), style = guide)
            }
            is SafeToSpend.Short -> {
                Text(formatPesos(0), style = MaterialTheme.typography.displayLarge)
                Text(
                    when {
                        parts.toReady > 0 -> stringResource(R.string.get_ready, formatPesos(parts.toReady), payday)
                        parts.noMoneyYet -> stringResource(R.string.nothing_yet)
                        else -> stringResource(R.string.only_cushion)
                    },
                    Modifier.padding(top = 2.dp).testTag("get_ready"),
                    style = guide,
                )
            }
            SafeToSpend.NoPayday -> {}
        }
        DayTrack(days, Modifier.padding(top = 18.dp, bottom = 8.dp))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                when (val pace = home.pace) {
                    is Pace.Learning -> stringResource(R.string.pace_learning, pace.day, LEARNING_DAYS)
                    is Pace.Lasts -> stringResource(R.string.pace_lasts, shortDay(pace.until, today))
                    null -> stringResource(R.string.payday_on, payday)
                },
                style = MaterialTheme.typography.bodySmall,
                color = PaleMint,
                modifier = Modifier.padding(end = 12.dp),
            )
            Text(
                pluralStringResource(R.plurals.days, days.toInt(), days.toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = PaleMint,
            )
        }
    }
}

@Composable
private fun SeeHow(open: Boolean) {
    val turn by animateFloatAsState(
        if (open) 180f else 0f,
        if (LocalMotion.current) tween(400, easing = PopEasing) else snap(),
        label = "chevron",
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(if (open) R.string.close else R.string.see_how),
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = PaleMint,
        )
        LiveIcon(LiveIcons.Chevron, { 1f }, PaleMint, Modifier.graphicsLayer { rotationZ = turn }, size = 20.dp)
    }
}

/** Gives [content] the largest of the big sizes, from [largest] down, in which [text] fits on one line. */
@Composable
private fun Fitted(text: String, largest: TextStyle, content: @Composable (TextStyle) -> Unit) {
    val type = MaterialTheme.typography
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val room = constraints.maxWidth
        val sizes = with(type) { listOf(displayLarge, displayMedium, displaySmall, headlineLarge, titleLarge) }
            .dropWhile { it != largest }
        val style = remember(text, room, sizes, measurer) {
            sizes.firstOrNull { measurer.measure(text, it, softWrap = false, maxLines = 1).size.width <= room }
        }
        content(style ?: sizes.last())
    }
}

/** Swells to 1 and back, slowly and over and over, or stays at 0 with animations turned off. */
@Composable
private fun heartbeat(): () -> Float {
    if (!LocalMotion.current) return { 0f }
    val beat = rememberInfiniteTransition(label = "today")
        .animateFloat(0f, 1f, infiniteRepeatable(tween(1_200), RepeatMode.Reverse), label = "today")
    return { beat.value }
}

/** Today, a mark for each day in between, and the coin of payday. The words under it say the same. */
@Composable
private fun DayTrack(days: Long, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val beat = heartbeat()
        Spacer(
            Modifier.size(12.dp).drawBehind {
                val now = beat()
                if (now > 0f) {
                    drawCircle(TodayMint.copy(alpha = 0.22f * now), size.minDimension / 2 + 6.dp.toPx() * now)
                }
                drawCircle(TodayMint)
            },
        )
        val marks = if (days in 1..MOST_DAYS) (days - 1).toInt().coerceAtLeast(1) else 1
        repeat(marks) {
            Spacer(
                Modifier.weight(1f).height(6.dp).background(Color.White.copy(alpha = 0.24f), RoundedCornerShape(3.dp)),
            )
        }
        val sign = stringResource(R.string.peso_prefix)
        val measurer = rememberTextMeasurer()
        // A picture of a coin, so it does not grow with the letters.
        val letter = MaterialTheme.typography.labelLarge.copy(color = CoinInk, fontWeight = FontWeight.ExtraBold)
        Spacer(
            Modifier.size(24.dp).drawBehind {
                drawCircle(Gold)
                val drawn = measurer.measure(sign, letter.copy(fontSize = (14f / fontScale).sp))
                val left = (size.width - drawn.size.width) / 2
                drawText(drawn, topLeft = Offset(left, (size.height - drawn.size.height) / 2))
            },
        )
    }
}

/** How the amount was worked out: one bar, then a line for each part. */
@Composable
private fun Sum(parts: SafeToSpendParts, slices: Slices?, today: LocalDate) {
    val lines = parts.lines()
    val lacking = parts.toReady > 0
    val payday = shortDay(parts.payday, today)
    Column(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 20.dp).testTag("safe_sum"),
    ) {
        Spacer(Modifier.fillMaxWidth().height(2.dp).stitched(PaleMint.copy(alpha = 0.5f)))
        Spacer(Modifier.height(16.dp))
        val pieces = lines.map { it.first.color to it.second } +
            listOfNotNull((LeftGreen to parts.left).takeIf { parts.left > 0 })
        Stacked(pieces)
        Spacer(Modifier.height(10.dp))
        SumLine(null, stringResource(R.string.sum_money), formatPesos(parts.money), "sum_money", 0, strong = true)
        lines.forEachIndexed { index, (part, amount) ->
            val label = if (part.dated) stringResource(part.label, payday) else stringResource(part.label)
            SumLine(part.color, label, formatPesos(-amount), "sum_${part.name.lowercase()}", index + 1)
        }
        SumLine(
            LeftGreen.takeIf { !lacking },
            stringResource(if (lacking) R.string.sum_to_ready else R.string.safe_to_spend),
            formatPesos(if (lacking) parts.toReady else maxOf(0L, parts.left)),
            "sum_left",
            lines.size + 1,
            strong = true,
        )
        if (slices != null) Divided(slices, lines.size + 2)
    }
}

/** What is left in each budget, and what is in none. Money in no budget is as safe to spend as the rest. */
@Composable
private fun Divided(slices: Slices, turn: Int) {
    Spacer(Modifier.height(12.dp))
    Text(
        stringResource(R.string.slices_title),
        Modifier.popIn(turn).padding(bottom = 2.dp),
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = PaleMint,
    )
    slices.budgets.forEachIndexed { index, budget ->
        SumLine(budget.category.look.color, budget.name, formatPesos(budget.left), "slice_${budget.budget.id}", turn + 1 + index)
    }
    if (slices.rest >= 0) {
        SumLine(null, stringResource(R.string.slices_rest), formatPesos(slices.rest), "slice_rest", turn + 1 + slices.budgets.size)
    } else {
        Text(
            stringResource(R.string.slices_over, formatPesos(-slices.rest)),
            Modifier.popIn(turn + 1 + slices.budgets.size).padding(top = 6.dp).testTag("slices_over"),
            style = MaterialTheme.typography.bodySmall,
            color = PaleMint,
        )
    }
}

/** The pieces side by side, each as long as its share. The lines under it say the same in words. */
@Composable
private fun Stacked(pieces: List<Pair<Color, Long>>) {
    val total = pieces.sumOf { it.second.toDouble() }
    if (total <= 0.0) return
    Spacer(
        Modifier.fillMaxWidth().height(14.dp).popIn().drawBehind {
            val shown = pieces.filter { it.second > 0 }
            val gap = 3.dp.toPx()
            val room = size.width - gap * (shown.size - 1)
            var left = 0f
            shown.forEach { (color, amount) ->
                val width = (room * (amount / total)).toFloat()
                drawRoundRect(color, Offset(left, 0f), Size(width, size.height), CornerRadius(4.dp.toPx()))
                left += width + gap
            }
        },
    )
}

@Composable
private fun SumLine(color: Color?, label: String, amount: String, tag: String, turn: Int, strong: Boolean = false) {
    val weight = if (strong) FontWeight.Bold else FontWeight.Medium
    Row(
        Modifier
            .fillMaxWidth()
            .popIn(turn)
            .heightIn(min = 34.dp)
            .semantics(mergeDescendants = true) {}
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(
            Modifier.size(10.dp).drawBehind {
                if (color != null) drawRoundRect(color, cornerRadius = CornerRadius(3.dp.toPx()))
            },
        )
        // The amount takes its own line when the letters are large.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontWeight = weight, modifier = Modifier.padding(end = 10.dp))
            Text(amount, fontWeight = weight)
        }
    }
}

/** Irregular pay with no date ahead. */
@Composable
private fun NoPayday(onAddPayDate: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("safe_no_payday")
            .padding(start = 24.dp, top = 20.dp, end = 24.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            stringResource(R.string.safe_to_spend),
            style = MaterialTheme.typography.titleSmall,
            color = PaleMint,
        )
        Text(stringResource(R.string.no_pay_date), style = MaterialTheme.typography.titleMedium)
        TextButton(
            onAddPayDate,
            Modifier.heightIn(min = 48.dp).testTag("home_add_pay_date"),
            colors = ButtonDefaults.textButtonColors(contentColor = LeftGreen),
        ) { Text(stringResource(R.string.add_pay_date)) }
    }
}

/** The two balls of the clasp. They cross when it is shut and swing apart when it opens. */
@Composable
private fun Clasp(open: Boolean, modifier: Modifier = Modifier) {
    val apart by animateFloatAsState(
        if (open) 1f else 0f,
        if (LocalMotion.current) tween(500, easing = PopEasing) else snap(),
        label = "clasp",
    )
    Spacer(
        // It stands out above the card without taking any room there.
        modifier.size(width = 96.dp, height = 24.dp).drawBehind {
            val middle = size.width / 2
            ball(Offset(middle + (-9f - 15f * apart).dp.toPx(), (3f + 3f * apart).dp.toPx()))
            ball(Offset(middle + (9f + 15f * apart).dp.toPx(), (-2f + 7f * apart).dp.toPx()))
        },
    )
}

private fun DrawScope.ball(center: Offset) {
    val radius = 12.dp.toPx()
    val shine = Offset(center.x - radius * 0.3f, center.y - radius * 0.4f)
    drawCircle(Color(0xFF4C5E57), radius + 1.5.dp.toPx(), center)
    drawCircle(
        Brush.radialGradient(
            0f to Color.White,
            0.16f to Color.White,
            0.42f to Color(0xFFD3DCD9),
            1f to Color(0xFF84958F),
            center = shine,
            radius = radius * 1.9f,
        ),
        radius,
        center,
    )
}
