package com.supertaku.gamachan.guide

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.supertaku.gamachan.ui.Movement
import com.supertaku.gamachan.ui.Purse
import com.supertaku.gamachan.ui.floating
import com.supertaku.gamachan.ui.formatTypedPesos
import com.supertaku.gamachan.ui.purseLook
import com.supertaku.gamachan.ui.rimmed
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.theme.PopEasing
import com.supertaku.gamachan.ui.theme.Silver

// The demos of the setup. Each acts out what is really tapped and typed, all with the money of one made-up person, so
// that what one demo adds is there in the next.

private const val PAY_FOR_BILL = 1_500_00L
private const val PAY_FOR_SAVINGS = 1_000_00L
private const val PAY = 20_000_00L
private const val RENT = 8_000_00L
private const val FOR_GOALS = 2_000_00L
private const val SAFE = PAY - RENT - FOR_GOALS
private const val FOOD_BUDGET = 3_000_00L
private const val SPENT = 200_00L

/** An account typed in and saved, which then has its place beside the other. */
@Composable
internal fun AccountsDemo(playing: Boolean) {
    val clock = rememberClock(playing, 9f, 8f)
    val cash = AccountRow(kind = AccountKind.CASH, name = stringResource(R.string.type_cash))
    val bank = AccountRow(kind = AccountKind.BANK, name = "BDO")
    FloatingCard {
        Box(Modifier.padding(vertical = 6.dp).clearAndSetSemantics {}, Alignment.Center) {
            Column(Modifier.during(clock, 0f, 4.3f), Arrangement.spacedBy(10.dp)) {
                TypedField(clock, stringResource(R.string.account_name), bank.name, 0.8f, 1.5f, Modifier.fillMaxWidth())
                TypedField(clock, stringResource(R.string.amount_balance), formatTypedPesos(PAY), 2.1f, 3.2f, Modifier.fillMaxWidth())
                TappedButton(clock, stringResource(R.string.save), 4f, Modifier.fillMaxWidth())
            }
            Row(Modifier.during(clock, 4.6f), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(cash to 1_250_00L, bank to PAY).forEachIndexed { index, (account, balance) ->
                    Purse(
                        name = account.name,
                        note = stringResource(R.string.for_spending),
                        balance = formatTypedPesos(balance),
                        look = purseLook(account),
                        onClick = null,
                        modifier = Modifier.weight(1f).graphicsLayer {
                            // The new one is what stands out.
                            scaleX = if (index == 0) 1f else 0.85f + 0.15f * PopEasing.transform(clock.part(4.7f, 5.2f))
                            scaleY = scaleX
                        },
                    )
                }
            }
        }
    }
    StepsOf(
        clock,
        listOf(R.string.guide_account_name, R.string.guide_account_balance, R.string.guide_account_save),
        listOf(0f, 1.8f, 3.6f),
    )
}

/** The days of pay are picked and the usual amount typed. On the day itself it is confirmed. */
@Composable
internal fun PaydayDemo(playing: Boolean) {
    val clock = rememberClock(playing, 11f, 10f)
    val colors = MaterialTheme.colorScheme
    FloatingCard {
        Box(Modifier.padding(vertical = 6.dp).clearAndSetSemantics {}, Alignment.Center) {
            Column(Modifier.during(clock, 0f, 5.6f), Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(10 to null, 15 to 1f, 20 to null, 30 to 2f).forEach { (day, at) ->
                        val on by remember { derivedStateOf { at != null && clock.floatValue >= at } }
                        Box(
                            Modifier
                                .weight(1f)
                                .height(48.dp)
                                .background(if (on) colors.primary else colors.primaryContainer, RoundedCornerShape(14.dp)),
                            Alignment.Center,
                        ) {
                            Text(
                                "$day",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (on) colors.onPrimary else colors.onPrimaryContainer,
                            )
                            if (at != null) Finger({ clock.tap(at) })
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TypedField(clock, stringResource(R.string.guide_pay_into), "BDO", 2.8f, 3.1f, Modifier.weight(1f))
                    TypedField(clock, stringResource(R.string.guide_usual_pay), formatTypedPesos(PAY), 3.5f, 4.5f, Modifier.weight(1f))
                }
                TappedButton(clock, stringResource(R.string.save), 5.2f, Modifier.fillMaxWidth())
            }
            val came by remember { derivedStateOf { clock.floatValue >= 8.3f } }
            Column(Modifier.during(clock, 5.9f), Arrangement.spacedBy(10.dp)) {
                ItemRow(
                    name = stringResource(R.string.sweldo),
                    note = stringResource(if (came) R.string.calendar_arrived else R.string.pay_expected_only),
                    amount = "+" + formatTypedPesos(PAY),
                    onClick = null,
                ) {
                    Box(Modifier.size(46.dp).background(Gold, RoundedCornerShape(15.dp)), Alignment.Center) {
                        Text(if (came) "✓" else "15", color = OnGold, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Finger({ clock.tap(8.2f) })
                    }
                }
                val left = PAY - PAY_FOR_BILL - PAY_FOR_SAVINGS
                Movement(stringResource(R.string.guide_plan_bill) + " · GCash", if (came) formatTypedPesos(PAY_FOR_BILL) else stringResource(R.string.guide_not_yet))
                Movement(stringResource(R.string.guide_savings) + " · Maya", if (came) formatTypedPesos(PAY_FOR_SAVINGS) else stringResource(R.string.guide_not_yet))
                Movement(stringResource(R.string.safe_to_spend), if (came) "+" + formatTypedPesos(left) else stringResource(R.string.guide_not_yet))
            }
        }
    }
    StepsOf(
        clock,
        listOf(R.string.guide_pay_days, R.string.guide_pay_usual, R.string.guide_pay_arrived),
        listOf(0f, 2.5f, 5.6f),
    )
}

/** A bill from beginning to end: added once, its money set aside, and paid. */
@Composable
internal fun BillDemo(playing: Boolean) {
    val clock = rememberClock(playing, 12f, 8f)
    val rent = stringResource(R.string.guide_rent)
    FloatingCard {
        Box(Modifier.padding(vertical = 6.dp).clearAndSetSemantics {}, Alignment.Center) {
            Column(Modifier.during(clock, 0f, 4.2f), Arrangement.spacedBy(10.dp)) {
                TypedField(clock, stringResource(R.string.field_what), rent, 0.7f, 1.4f, Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TypedField(clock, stringResource(R.string.field_amount), formatTypedPesos(RENT), 1.8f, 2.6f, Modifier.weight(1f))
                    TypedField(clock, stringResource(R.string.field_paid_from), "BDO", 3f, 3.3f, Modifier.weight(1f))
                }
                TappedButton(clock, stringResource(R.string.save), 3.9f, Modifier.fillMaxWidth())
            }
            val kept by remember { derivedStateOf { clock.floatValue >= 6.4f } }
            val paid by remember { derivedStateOf { clock.floatValue >= 9.6f } }
            Column(Modifier.during(clock, 4.5f), Arrangement.spacedBy(12.dp)) {
                ItemRow(
                    name = rent,
                    note = when {
                        paid -> stringResource(R.string.calendar_paid)
                        kept -> stringResource(R.string.bill_kept, "BDO")
                        else -> stringResource(R.string.bill_not_kept, "BDO")
                    },
                    amount = formatTypedPesos(-RENT),
                    onClick = null,
                ) { if (paid) Ticked() else CategoryTile(CategoryLook.BILLS) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TappedButton(clock, stringResource(R.string.bill_ready), 6.3f, Modifier.weight(1f), quiet = true)
                    TappedButton(clock, stringResource(R.string.bill_paid_title), 9.5f, Modifier.weight(1f))
                }
            }
        }
    }
    StepsOf(
        clock,
        listOf(R.string.guide_bill_add, R.string.guide_bill_keep, R.string.guide_bill_pay),
        listOf(0f, 4.5f, 8f),
    )
}

/** In place of the tile of something that is done. */
@Composable
private fun Ticked() {
    val colors = MaterialTheme.colorScheme
    Box(Modifier.size(46.dp).background(colors.primary, RoundedCornerShape(15.dp)), Alignment.Center) {
        Text("✓", color = colors.onPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

/** The money there is, and what is taken off it before it is safe to spend. */
@Composable
internal fun SafeDemo(playing: Boolean) {
    val clock = rememberClock(playing, 10f, 8f)
    val left by remember {
        derivedStateOf {
            val taken = RENT * clock.settled(2.4f, 3.4f) + FOR_GOALS * clock.settled(4.2f, 5.2f)
            // In whole hundreds, so that the figure does not flicker.
            (PAY - taken.toLong()) / 100_00 * 100_00
        }
    }
    val done by remember { derivedStateOf { clock.floatValue >= 5.4f } }
    Column(
        Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {}
            .rimmed(LocalLook.current.hero, 22.dp, Silver, 7.dp)
            .padding(start = 22.dp, top = 24.dp, end = 22.dp, bottom = 20.dp),
    ) {
        Text(
            stringResource(if (done) R.string.safe_to_spend else R.string.guide_safe_money),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = Color.White.copy(alpha = 0.85f),
        )
        Text(formatTypedPesos(left), style = MaterialTheme.typography.displayMedium, color = Color.White)
        val rows = listOf(
            Triple(R.string.guide_safe_bills, -RENT, 1.9f),
            Triple(R.string.guide_safe_goals, -FOR_GOALS, 3.7f),
        )
        rows.forEach { (name, amount, at) ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp).during(clock, at), Arrangement.SpaceBetween) {
                Text(stringResource(name), Modifier.weight(1f), color = Color.White)
                Text(formatTypedPesos(amount), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
    StepsOf(
        clock,
        listOf(R.string.guide_safe_start, R.string.guide_safe_taken, R.string.guide_safe_left),
        listOf(0f, 1.8f, 5.4f),
    )
}

/** A budget typed in and saved. Its bar is full, and goes down with everything that is bought. */
@Composable
internal fun BudgetDemo(playing: Boolean) {
    val clock = rememberClock(playing, 11f, 10f)
    val spent by remember { derivedStateOf { BUDGET_BUYS.sumOf { if (clock.floatValue > it.at) it.amount else 0L } } }
    val bought by remember { derivedStateOf { BUDGET_BUYS.lastOrNull { clock.floatValue > it.at } } }
    val food = stringResource(R.string.start_budget_food)
    FloatingCard {
        Box(Modifier.padding(vertical = 6.dp).clearAndSetSemantics {}, Alignment.Center) {
            Column(Modifier.during(clock, 0f, 3.9f), Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(contentAlignment = Alignment.Center) {
                        CategoryTile(CategoryLook.FOOD)
                        Finger({ clock.tap(0.9f) })
                    }
                    Text(food, style = MaterialTheme.typography.titleMedium)
                }
                TypedField(clock, stringResource(R.string.budget_limit), formatTypedPesos(FOOD_BUDGET), 1.6f, 2.7f, Modifier.fillMaxWidth())
                TappedButton(clock, stringResource(R.string.save), 3.6f, Modifier.fillMaxWidth())
            }
            Column(Modifier.during(clock, 4.2f), Arrangement.spacedBy(10.dp)) {
                ItemRow(
                    name = food,
                    note = stringResource(R.string.budget_spent, formatTypedPesos(spent), formatTypedPesos(FOOD_BUDGET)),
                    amount = stringResource(R.string.budget_left, formatTypedPesos(FOOD_BUDGET - spent)),
                    onClick = null,
                    bar = {
                        DemoBar {
                            BUDGET_BUYS.fold(1f) { full, buy -> full - clock.settled(buy.at, buy.at + 0.6f) * buy.amount / FOOD_BUDGET }
                        }
                    },
                ) { CategoryTile(CategoryLook.FOOD) }
                Movement(bought?.where ?: " ", bought?.let { formatTypedPesos(-it.amount) }.orEmpty())
            }
        }
    }
    StepsOf(
        clock,
        listOf(R.string.guide_budget_set, R.string.guide_budget_full, R.string.guide_budget_down),
        listOf(0f, 4.1f, 5.8f),
    )
}

/** Something bought in [BudgetDemo], and when. */
private data class Buy(val at: Float, val where: String, val amount: Long)

private val BUDGET_BUYS = listOf(Buy(6f, "Jollibee", 200_00), Buy(7.4f, "Puregold", 1_150_00), Buy(8.8f, "7-Eleven", 150_00))

/** What each part of a line is, in the order they are typed. */
private val PARTS = listOf(
    R.string.meaning_action,
    R.string.meaning_amount,
    R.string.meaning_text,
    R.string.meaning_category,
    R.string.meaning_account,
)

/** The example line in as many parts as there are in [PARTS]. */
private fun partsOf(line: String): List<String> = (line.split(' ') + List(PARTS.size) { "" }).take(PARTS.size)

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
    val (_, _, text, category, account) = remember(line) { partsOf(line) }
    FloatingCard {
        CardHeading(stringResource(R.string.start_entry_example))
        FlowRow(
            Modifier.padding(vertical = 4.dp).clearAndSetSemantics { contentDescription = line },
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            partsOf(line).forEachIndexed { index, word -> Meaning(word, PARTS[index]) }
        }
        ItemRow(name = text, note = "$category, $account", amount = formatTypedPesos(-SPENT), onClick = null) {
            CategoryTile(CategoryLook.FOOD)
        }
    }
}

/** An entry typed in one line: the + opens the bar, the words are understood, and it is saved. */
@Composable
internal fun AddDemo(playing: Boolean) {
    val clock = rememberClock(playing, 10f, 9f)
    val line = stringResource(R.string.log_example)
    val parts = partsOf(line)
    val typed by remember(line) { derivedStateOf { line.take((line.length * clock.part(1.2f, 3.6f)).toInt()) } }
    val colors = MaterialTheme.colorScheme

    Box(
        Modifier.fillMaxWidth().height(292.dp).floating(Stage).clip(Stage).clearAndSetSemantics {},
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
                name = parts[2],
                note = "${parts[3]}, ${parts[4]}",
                amount = formatTypedPesos(-SPENT),
                onClick = null,
            ) { CategoryTile(CategoryLook.FOOD) }
        }
        // What it does to the rest: the budget it names, and safe to spend.
        Column(
            Modifier.padding(start = 20.dp, top = 84.dp, end = 20.dp).during(clock, 5.9f),
            Arrangement.spacedBy(8.dp),
        ) {
            val moved by remember { derivedStateOf { (SPENT * clock.settled(6.6f, 7.6f)).toLong() / 10_00 * 10_00 } }
            Movement(
                stringResource(R.string.start_budget_food),
                stringResource(R.string.budget_left, formatTypedPesos(FOOD_BUDGET - moved)),
            )
            DemoBar { 1f - clock.settled(6.6f, 7.6f) * SPENT / FOOD_BUDGET }
            Movement(stringResource(R.string.safe_to_spend), formatTypedPesos(SAFE - moved))
        }
        // The words as they are understood.
        FlowRow(
            Modifier.align(Alignment.BottomStart).padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            parts.forEachIndexed { index, word ->
                val at = 1.4f + 0.55f * index
                Meaning(
                    word,
                    PARTS[index],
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
                R.string.guide_add_sign,
                R.string.guide_add_amount,
                R.string.guide_add_where,
                R.string.guide_add_to,
                R.string.guide_add_account,
            )
            parts.zip(meanings).forEach { (word, meaning) ->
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
