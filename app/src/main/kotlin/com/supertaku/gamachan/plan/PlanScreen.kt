package com.supertaku.gamachan.plan

import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.supertaku.gamachan.R
import com.supertaku.gamachan.ahead.canLookAhead
import com.supertaku.gamachan.budgets.BudgetState
import com.supertaku.gamachan.budgets.BudgetsList
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.GoalWay
import com.supertaku.gamachan.goals.GoalsList
import com.supertaku.gamachan.loans.LoansList
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.DateTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.onTile
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CardLook
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.Gold
import com.supertaku.gamachan.ui.theme.IOweLook
import com.supertaku.gamachan.ui.theme.LocalLook
import com.supertaku.gamachan.ui.theme.OnGold
import com.supertaku.gamachan.ui.tile
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The four parts of the Plan tab, one shown at a time. */
enum class PlanSection(@StringRes val label: Int) {
    BUDGETS(R.string.plan_budgets),
    UPCOMING(R.string.plan_upcoming),
    GOALS(R.string.plan_goals),
    LOANS(R.string.plan_utang),
}

@Composable
fun PlanScreen(
    /** Null while the database is being read. */
    book: Book?,
    section: PlanSection,
    onSection: (PlanSection) -> Unit,
    onDue: (Due) -> Unit,
    onPayday: (Payday) -> Unit,
    onAddBill: () -> Unit,
    onAddPayDate: () -> Unit,
    onChangePayday: (Payday) -> Unit,
    onAhead: () -> Unit,
    onLoanEntry: (EntryDraft) -> Unit,
    onPlanRepayment: (Long) -> Unit,
    onChangePlanned: (Long) -> Unit,
    onRenamePerson: (AccountRow) -> Unit,
    onAddBudget: () -> Unit,
    onChangeBudget: (BudgetState) -> Unit,
    onAddGoal: () -> Unit,
    onChangeGoal: (GoalState) -> Unit,
    onGoalMoney: (GoalState, GoalWay) -> Unit,
    /** Left free before the first row and after the last, for the phone's bar and the tabs. */
    top: Dp,
    bottom: Dp,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("screen_Plan")
            .padding(start = 20.dp, top = top + 12.dp, end = 20.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(R.string.tab_plan),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        SectionSwitch(
            options = PlanSection.entries,
            selected = section,
            name = { stringResource(it.label) },
            tag = { "section_${it.name}" },
            onPick = onSection,
            // 14dp under the title, and its shadow falls on the card below.
            modifier = Modifier.zIndex(1f).layout { measurable, constraints ->
                val placed = measurable.measure(constraints)
                val up = 2.dp.roundToPx()
                layout(placed.width, placed.height - up) { placed.place(0, -up) }
            },
        )
        // Each section makes an entrance of its own.
        key(section) {
            when (section) {
                PlanSection.UPCOMING -> if (book != null) {
                    UpcomingList(book, onDue, onPayday, onAddBill, onAddPayDate, onChangePayday, onAhead)
                }
                PlanSection.LOANS -> if (book != null) {
                    LoansList(book, onLoanEntry, onDue, onPlanRepayment, onChangePlanned, onRenamePerson)
                }
                PlanSection.BUDGETS -> if (book != null) BudgetsList(book, onAddBudget, onChangeBudget)
                PlanSection.GOALS -> if (book != null) GoalsList(book, onAddGoal, onChangeGoal, onGoalMoney)
            }
        }
    }
}

@Composable
private fun UpcomingList(
    book: Book,
    onDue: (Due) -> Unit,
    onPayday: (Payday) -> Unit,
    onAddBill: () -> Unit,
    onAddPayDate: () -> Unit,
    onChangePayday: (Payday) -> Unit,
    onAhead: () -> Unit,
) {
    val today = LocalDate.now()
    val upcoming = remember(book, today) { book.upcoming(today) }
    val lastPay = remember(book) { book.lastPay() }
    val looks = remember(book) { book.looks() }
    val next = upcoming.payday

    if (next == null) Text(stringResource(R.string.no_pay_date), modifier = Modifier.testTag("no_pay_date"))
    FloatingCard(Modifier.rise(0)) {
        val title = if (next == null) R.string.coming_up else R.string.before_payday
        CardHeading(stringResource(title), formatPesos(-upcoming.beforeTotal), "total_before")
        Bills(upcoming.before, looks, today, onDue)
    }

    if (next != null || upcoming.late.isNotEmpty()) {
        FloatingCard(Modifier.rise(1), color = LocalLook.current.hero, contentColor = Color.White) {
            val days = next?.let { ChronoUnit.DAYS.between(today, it.date).toInt() }
            val left = days?.let { pluralStringResource(R.plurals.days, it, it) }
            CardHeading(stringResource(R.string.payday_header), left, "days_to_payday")
            upcoming.late.forEach { late ->
                val note = if (late.date == today) R.string.pay_due_today else R.string.pay_late
                PayRow(late, note, amount = null, today, "payday_late_${late.scheduled.toEpochDay()}") {
                    onPayday(late)
                }
            }
            if (next != null) {
                PayRow(next, R.string.pay_counts, lastPay, today, "payday_next") { onPayday(next) }
            }
        }
    }

    if (next != null) {
        FloatingCard(Modifier.rise(2)) {
            CardHeading(stringResource(R.string.after_payday), formatPesos(-upcoming.afterTotal), "total_after")
            Bills(upcoming.after, looks, today, onDue)
        }
    }

    if (upcoming.later.isNotEmpty()) {
        FloatingCard(Modifier.rise(3)) {
            CardHeading(stringResource(R.string.later_header))
            Bills(upcoming.later, looks, today, onDue)
        }
    }

    var adding by rememberSaveable { mutableStateOf(false) }
    WideButton(stringResource(R.string.add_planned), { adding = true }, Modifier.rise(4).testTag("add_planned"))
    val canLookAhead = remember(book, today) { book.canLookAhead(today) }
    if (canLookAhead) {
        WideButton(stringResource(R.string.ahead_title), onAhead, Modifier.rise(4).testTag("balance_ahead"))
    }
    if (adding) {
        val irregular = book.settings.paySchedule is PaySchedule.Irregular
        fun choose(action: () -> Unit) {
            adding = false
            action()
        }
        AlertDialog(
            onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.add_planned)) },
            text = {
                Column {
                    Choose(R.string.add_bill, "choose_bill") { choose(onAddBill) }
                    if (irregular) Choose(R.string.add_pay_date, "choose_pay_date") { choose(onAddPayDate) }
                    if (next != null) {
                        Choose(R.string.change_payday, "choose_change") { choose { onChangePayday(next) } }
                    }
                }
            },
            confirmButton = {
                TextButton({ adding = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    RemindersCard()
}

@Composable
private fun Choose(@StringRes label: Int, tag: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) {
        Text(stringResource(label))
    }
}

/**
 * What is due, a row each. [looks] comes from `Book.looks`. With [inDays] a row says how far off it is, and
 * not whether a total counts it.
 */
@Composable
internal fun Bills(
    dues: List<Due>,
    looks: Map<Long, CategoryLook>,
    today: LocalDate,
    onDue: (Due) -> Unit,
    inDays: Boolean = false,
) {
    if (dues.isEmpty()) Text(stringResource(R.string.nothing_due), Modifier.padding(bottom = 8.dp))
    val resources = LocalResources.current
    dues.forEach { due ->
        val days = ChronoUnit.DAYS.between(today, due.date).toInt()
        val notes = listOfNotNull(
            when {
                days < 0 -> resources.getString(R.string.due_overdue)
                days == 0 -> resources.getString(R.string.due_today)
                days == 1 -> resources.getString(R.string.due_tomorrow)
                inDays -> resources.getQuantityString(R.plurals.in_days, days, days)
                else -> null
            },
            if (due.item.cardId != null && !inDays) resources.getString(R.string.held_back) else null,
        )
        val look = when {
            due.item.cardId != null -> CardLook
            due.item.lenderId != null -> IOweLook
            else -> due.item.categoryId?.let { looks[it] } ?: CategoryLook.OTHER
        }
        ItemRow(
            name = due.item.name,
            note = notes.joinToString(" · "),
            amount = formatPesos(-due.item.amount),
            onClick = { onDue(due) },
            modifier = Modifier.testTag("due_${due.item.id}_${due.date.toEpochDay()}"),
            noteColor = if (due.date < today) MaterialTheme.colorScheme.error else softer(),
        ) { DateTile(due.date, today, look.tile(), look.onTile()) }
    }
}

@Composable
private fun PayRow(
    payday: Payday,
    @StringRes note: Int,
    amount: Long?,
    today: LocalDate,
    tag: String,
    onClick: () -> Unit,
) {
    ItemRow(
        name = stringResource(R.string.sweldo),
        note = stringResource(note),
        amount = amount?.let { "+" + formatPesos(it) }.orEmpty(),
        onClick = onClick,
        modifier = Modifier.testTag(tag),
    ) { DateTile(payday.date, today, Gold, OnGold) }
}

/** Whether reminders can be shown, and what some phones need so that they keep coming. */
@Composable
internal fun RemindersCard() {
    val context = LocalContext.current
    // Looked at again on coming back from the question or from the phone's settings.
    val focused = LocalWindowInfo.current.isWindowFocused
    val allowed = remember(focused) {
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    FloatingCard(Modifier.rise(5), spacing = 4.dp) {
        CardHeading(stringResource(R.string.reminders_title))
        Text(stringResource(if (allowed) R.string.reminders_on else R.string.reminders_off))
        if (!allowed && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            TextButton(
                { ask.launch(Manifest.permission.POST_NOTIFICATIONS) },
                Modifier.heightIn(min = 48.dp).testTag("reminders_allow"),
            ) {
                Text(stringResource(R.string.reminders_allow))
            }
        }
        Text(
            stringResource(R.string.reminders_autostart),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(
            {
                context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )
            },
            Modifier.heightIn(min = 48.dp).testTag("reminders_settings"),
        ) {
            Text(stringResource(R.string.reminders_settings))
        }
    }
}
