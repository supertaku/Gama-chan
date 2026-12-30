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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.R
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.shortDay
import java.time.LocalDate

/** The four parts of the Plan tab, one shown at a time. Only Upcoming is built so far. */
enum class PlanSection(@StringRes val label: Int) {
    BUDGETS(R.string.plan_budgets),
    UPCOMING(R.string.plan_upcoming),
    GOALS(R.string.plan_goals),
    UTANG(R.string.plan_utang),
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
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .testTag("screen_Plan")
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            stringResource(R.string.tab_plan),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlanSection.entries.forEach {
                FilterChip(
                    selected = it == section,
                    onClick = { onSection(it) },
                    label = { Text(stringResource(it.label)) },
                    modifier = Modifier.testTag("section_${it.name}"),
                )
            }
        }
        if (section != PlanSection.UPCOMING) {
            Text(stringResource(R.string.plan_later_update), modifier = Modifier.padding(top = 16.dp))
        } else if (book != null) {
            UpcomingList(book, onDue, onPayday, onAddBill, onAddPayDate, onChangePayday)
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
) {
    val today = LocalDate.now()
    val upcoming = remember(book, today) { book.upcoming(today) }
    val lastPay = remember(book) { book.lastPay() }
    val next = upcoming.payday

    if (next == null) {
        Text(
            stringResource(R.string.no_pay_date),
            modifier = Modifier.padding(top = 12.dp).testTag("no_pay_date"),
        )
    }
    Header(if (next == null) R.string.coming_up else R.string.before_payday, upcoming.beforeTotal, "total_before")
    Bills(upcoming.before, today, onDue)
    if (upcoming.before.isEmpty()) Text(stringResource(R.string.nothing_due))

    if (next != null || upcoming.late.isNotEmpty()) {
        Header(R.string.payday_header)
        upcoming.late.forEach { late ->
            val note = if (late.date == today) R.string.pay_due_today else R.string.pay_late
            PayLine(late, note, amount = null, today, "payday_late_${late.scheduled.toEpochDay()}") { onPayday(late) }
        }
        if (next != null) {
            val note = if (lastPay == null) R.string.pay_counts else R.string.pay_last
            PayLine(next, note, lastPay, today, "payday_next") { onPayday(next) }
        }
    }

    if (next != null) {
        Header(R.string.after_payday, upcoming.afterTotal, "total_after")
        Bills(upcoming.after, today, onDue)
        if (upcoming.after.isEmpty()) Text(stringResource(R.string.nothing_due))
    }

    if (upcoming.later.isNotEmpty()) {
        Header(R.string.later_header)
        Bills(upcoming.later, today, onDue)
    }

    var adding by rememberSaveable { mutableStateOf(false) }
    Button(
        { adding = true },
        Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp).testTag("add_planned"),
    ) {
        Text(stringResource(R.string.add_planned))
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

    Reminders()
}

@Composable
private fun Choose(@StringRes label: Int, tag: String, onClick: () -> Unit) {
    TextButton(onClick, Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)) {
        Text(stringResource(label))
    }
}

/** A part of the list and, unless [total] is null, what goes out in it. */
@Composable
private fun Header(@StringRes title: Int, total: Long? = null, tag: String = "") {
    Row(
        Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (total != null) {
            Text(
                if (total == 0L) formatPesos(0) else "-" + formatPesos(total),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag(tag),
            )
        }
    }
}

@Composable
private fun Bills(dues: List<Due>, today: LocalDate, onDue: (Due) -> Unit) {
    dues.forEach { due ->
        val notes = listOfNotNull(
            when {
                due.date < today -> R.string.due_overdue
                due.date == today -> R.string.due_today
                due.date == today.plusDays(1) -> R.string.due_tomorrow
                else -> null
            },
            R.string.held_back.takeIf { due.item.cardId != null },
        )
        val resources = LocalResources.current
        Line(
            day = shortDay(due.date, today),
            name = due.item.name,
            note = notes.joinToString(" · ") { resources.getString(it) },
            amount = "-" + formatPesos(due.item.amount),
            tag = "due_${due.item.id}_${due.date.toEpochDay()}",
            onClick = { onDue(due) },
        )
    }
}

@Composable
private fun PayLine(
    payday: Payday,
    @StringRes note: Int,
    amount: Long?,
    today: LocalDate,
    tag: String,
    onClick: () -> Unit,
) {
    Line(
        day = shortDay(payday.date, today),
        name = stringResource(R.string.sweldo),
        note = stringResource(note),
        amount = amount?.let { "+" + formatPesos(it) }.orEmpty(),
        tag = tag,
        onClick = onClick,
    )
}

/** One dated row, tapped to act on it. */
@Composable
private fun Line(day: String, name: String, note: String, amount: String, tag: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(vertical = 8.dp)
            .testTag(tag),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            day,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(56.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            if (note.isNotEmpty()) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Text(amount, style = MaterialTheme.typography.titleMedium)
    }
    HorizontalDivider()
}

/** Whether reminders can be shown, and what some phones need so that they keep coming. */
@Composable
private fun Reminders() {
    val context = LocalContext.current
    // Looked at again on coming back from the question or from the phone's settings.
    val focused = LocalWindowInfo.current.isWindowFocused
    val allowed = remember(focused) {
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Column(Modifier.fillMaxWidth().padding(top = 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            stringResource(R.string.reminders_title),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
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
