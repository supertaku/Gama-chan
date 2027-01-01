package com.supertaku.gamachan.guide

import androidx.annotation.ArrayRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.FormScreen
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.heard
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.LocalMotion

/** One thing to tap on the way to a screen, by the name and the icon it has there. */
internal class Stop(@StringRes val name: Int, val icon: LiveIcon? = null)

private val Home = Stop(R.string.tab_home, LiveIcons.Home)
private val Calendar = Stop(R.string.tab_calendar, LiveIcons.Calendar)
private val Plan = Stop(R.string.tab_plan, LiveIcons.Plan)
private val Accounts = Stop(R.string.tab_accounts, LiveIcons.Accounts)
private val Settings = Stop(R.string.settings, LiveIcons.Settings)

/** The way to this page. */
internal val HelpWay = listOf(Home, Settings, Stop(R.string.settings_help))

/** What is explained, in the order to set it up. Its words are in guide.xml. */
private enum class Lesson(
    @StringRes val title: Int,
    @StringRes val why: Int,
    @ArrayRes val steps: Int,
    @StringRes val remember: Int,
    @StringRes val tip: Int,
    val way: List<Stop>,
    /** Nothing is done there. It is only explained. */
    val explains: Boolean = false,
) {
    PAYDAY(
        R.string.guide_payday, R.string.guide_payday_why, R.array.guide_payday_do, R.string.guide_payday_remember,
        R.string.guide_payday_tip, listOf(Home, Settings, Stop(R.string.pay_title)),
    ),
    ACCOUNTS(
        R.string.guide_accounts, R.string.guide_accounts_why, R.array.guide_accounts_do, R.string.guide_accounts_remember,
        R.string.guide_accounts_tip, listOf(Accounts, Stop(R.string.add_account_button)),
    ),
    BILLS(
        R.string.guide_bills, R.string.guide_bills_why, R.array.guide_bills_do, R.string.guide_bills_remember,
        R.string.guide_bills_tip, listOf(Plan, Stop(R.string.plan_bills), Stop(R.string.add_bill, LiveIcons.Plus)),
    ),
    INSTALLMENTS(
        R.string.guide_installments, R.string.guide_installments_why, R.array.guide_installments_do,
        R.string.guide_installments_remember, R.string.guide_installments_tip,
        listOf(Plan, Stop(R.string.plan_utang), Stop(R.string.installment_new, LiveIcons.Plus)),
    ),
    SAFE(
        R.string.guide_safe, R.string.guide_safe_why, R.array.guide_safe_do, R.string.guide_safe_remember,
        R.string.guide_safe_tip, listOf(Home, Stop(R.string.safe_to_spend), Stop(R.string.see_how)), explains = true,
    ),
    ENTRY(
        R.string.guide_entry, R.string.guide_entry_why, R.array.guide_entry_do, R.string.guide_entry_remember,
        R.string.guide_entry_tip, listOf(Stop(R.string.add_entry, LiveIcons.Plus)),
    ),
    LOANS(
        R.string.guide_loans, R.string.guide_loans_why, R.array.guide_loans_do, R.string.guide_loans_remember,
        R.string.guide_loans_tip, listOf(Plan, Stop(R.string.plan_utang), Stop(R.string.loan_new, LiveIcons.Plus)),
    ),
    CALENDAR(
        R.string.guide_calendar, R.string.guide_calendar_why, R.array.guide_calendar_do, R.string.guide_calendar_remember,
        R.string.guide_calendar_tip, listOf(Calendar), explains = true,
    ),
    ARRIVED(
        R.string.guide_arrived, R.string.guide_arrived_why, R.array.guide_arrived_do, R.string.guide_arrived_remember,
        R.string.guide_arrived_tip, listOf(Calendar, Stop(R.string.payday_header), Stop(R.string.sweldo)),
    ),
    STATISTICS(
        R.string.guide_statistics, R.string.guide_statistics_why, R.array.guide_statistics_do,
        R.string.guide_statistics_remember, R.string.guide_statistics_tip,
        listOf(Calendar, Stop(R.string.statistics, LiveIcons.Statistics)), explains = true,
    ),
    GOALS(
        R.string.guide_goals, R.string.guide_goals_why, R.array.guide_goals_do, R.string.guide_goals_remember,
        R.string.guide_goals_tip, listOf(Plan, Stop(R.string.plan_goals), Stop(R.string.goal_add, LiveIcons.Plus)),
    ),
    BUDGETS(
        R.string.guide_budgets, R.string.guide_budgets_why, R.array.guide_budgets_do, R.string.guide_budgets_remember,
        R.string.guide_budgets_tip, listOf(Plan, Stop(R.string.plan_budgets), Stop(R.string.budget_add, LiveIcons.Plus)),
    ),
    SAFETY(
        R.string.guide_safety, R.string.guide_safety_why, R.array.guide_safety_do, R.string.guide_safety_remember,
        R.string.guide_safety_tip, listOf(Home, Settings),
    ),
}

/**
 * How to set up the app and take care of money with it. A tap opens a step, and the others stay as they are. It starts at
 * the step that was opened last, [from], as each one is tried out in the app itself. [onStep] is told of the next.
 */
@Composable
fun GuideScreen(from: Int, onStep: (Int) -> Unit, onClose: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(listOf(from.coerceIn(Lesson.entries.indices))) }
    val start = remember { BringIntoViewRequester() }
    val first = remember { open.first() }
    LaunchedEffect(Unit) { if (first > 0) start.bringIntoView() }
    FormScreen(
        title = stringResource(R.string.guide_title),
        tag = "screen_Guide",
        message = null,
        onClose = onClose,
        onSave = null,
        carded = false,
    ) {
        Text(
            stringResource(R.string.guide_intro),
            Modifier.padding(horizontal = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Lesson.entries.forEach { lesson ->
            val at = lesson.ordinal
            LessonCard(lesson, at in open, if (at == first) Modifier.bringIntoViewRequester(start) else Modifier) {
                if (at !in open) onStep(at)
                open = if (at in open) open.filter { it != at } else open + at
            }
        }
    }
}

@Composable
private fun LessonCard(lesson: Lesson, open: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val motion = LocalMotion.current
    FloatingCard(modifier, padding = PaddingValues(0.dp)) {
        val turn by animateFloatAsState(if (open) 180f else 0f, if (motion) tween(260) else snap(), label = "chevron")
        val step = stringResource(R.string.guide_step, lesson.ordinal + 1, Lesson.entries.size)
        val state = stringResource(if (open) R.string.guide_step_open else R.string.guide_step_closed)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .clickable(role = Role.Button, onClick = heard(if (open) Sound.CLOSE else Sound.OPEN, onTap))
                .heightIn(min = 64.dp)
                .padding(horizontal = 18.dp, vertical = 12.dp)
                .semantics { stateDescription = state }
                .testTag("guide_${lesson.name}"),
            Arrangement.spacedBy(14.dp),
            Alignment.CenterVertically,
        ) {
            NumberDot(lesson.ordinal + 1, strong = open, Modifier.clearAndSetSemantics { contentDescription = step })
            Text(
                stringResource(lesson.title),
                Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            LiveIcon(LiveIcons.Chevron, { 1f }, softer(), Modifier.graphicsLayer { rotationZ = turn }, size = 20.dp)
        }
        if (motion) {
            AnimatedVisibility(
                open,
                enter = expandVertically(tween(260)) + fadeIn(tween(260)),
                exit = shrinkVertically(tween(220)) + fadeOut(tween(140)),
            ) { Inside(lesson) }
        } else if (open) {
            Inside(lesson)
        }
    }
}

@Composable
private fun Inside(lesson: Lesson) {
    Column(
        Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp).testTag("guide_${lesson.name}_open"),
        Arrangement.spacedBy(16.dp),
    ) {
        Part(R.string.guide_go_to) { Way(lesson.way) }
        Text(stringResource(lesson.why), style = MaterialTheme.typography.bodyLarge)
        Part(if (lesson.explains) R.string.guide_how else R.string.guide_do) {
            stringArrayResource(lesson.steps).forEachIndexed { index, step -> Numbered(index + 1, step) }
        }
        Part(R.string.guide_remember) { Text(stringResource(lesson.remember), style = MaterialTheme.typography.bodyMedium) }
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier
                .fillMaxWidth()
                .background(colors.primaryContainer, RoundedCornerShape(16.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .semantics(mergeDescendants = true) {},
            Arrangement.spacedBy(4.dp),
        ) {
            Text(stringResource(R.string.guide_tip), style = MaterialTheme.typography.titleSmall, color = colors.primary)
            Text(stringResource(lesson.tip), style = MaterialTheme.typography.bodyMedium, color = colors.onPrimaryContainer)
        }
    }
}

@Composable
private fun Part(@StringRes name: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(name),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        content()
    }
}

/** What to tap, in order, to get to the screen. Read out as one line. */
@Composable
internal fun Way(stops: List<Stop>) {
    val colors = MaterialTheme.colorScheme
    val names = stops.map { stringResource(it.name) }
    val said = names.joinToString(", ")
    FlowRow(
        Modifier.clearAndSetSemantics { contentDescription = said },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        stops.forEachIndexed { index, stop ->
            // The arrow stays with what comes after it.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (index > 0) {
                    LiveIcon(LiveIcons.Chevron, { 1f }, softer(), Modifier.graphicsLayer { rotationZ = -90f }, size = 16.dp)
                }
                Row(
                    Modifier
                        .background(colors.surfaceVariant, RoundedCornerShape(12.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    Arrangement.spacedBy(6.dp),
                    Alignment.CenterVertically,
                ) {
                    stop.icon?.let { LiveIcon(it, { 1f }, colors.primary, size = 20.dp) }
                    Text(
                        names[index],
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.onSurface,
                    )
                }
            }
        }
    }
}

/** One of several things in order. */
@Composable
private fun Numbered(number: Int, text: String) {
    Row(Modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp)) {
        Text(
            "$number.",
            Modifier.sizeIn(minWidth = 18.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

/** A number in a circle. */
@Composable
internal fun NumberDot(number: Int, strong: Boolean, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    NumberDot(
        number,
        if (strong) colors.primary else colors.primaryContainer,
        if (strong) colors.onPrimary else colors.onPrimaryContainer,
        modifier,
    )
}

@Composable
internal fun NumberDot(number: Int, back: Color, ink: Color, modifier: Modifier = Modifier) {
    Box(modifier.background(back, CircleShape).sizeIn(28.dp, 28.dp), Alignment.Center) {
        Text("$number", style = MaterialTheme.typography.labelLarge, color = ink)
    }
}
