package com.supertaku.gamachan.plan

import android.Manifest
import android.app.NotificationManager
import android.content.Context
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.supertaku.gamachan.R
import com.supertaku.gamachan.budgets.BudgetState
import com.supertaku.gamachan.budgets.BudgetsList
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.goals.GoalDue
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.GoalsList
import com.supertaku.gamachan.loans.LoansList
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.rise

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
    onGoalDue: (GoalDue) -> Unit,
    onPayday: (Payday) -> Unit,
    onAddBill: () -> Unit,
    onAddPayDate: () -> Unit,
    onChangePayday: (Payday) -> Unit,
    /** Opens the days pay is expected on. */
    onPaydays: () -> Unit,
    onAhead: () -> Unit,
    onPerson: (AccountRow) -> Unit,
    /** Opens the sheet of the installment recorded by this entry. */
    onInstallment: (Long) -> Unit,
    onNewLoan: () -> Unit,
    onNewInstallment: () -> Unit,
    onAddBudget: () -> Unit,
    onChangeBudget: (BudgetState) -> Unit,
    onAddGoal: () -> Unit,
    onGoal: (GoalState) -> Unit,
    onChangeGoal: (GoalState) -> Unit,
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
                    UpcomingList(
                        book,
                        onDue,
                        onGoalDue,
                        onPayday,
                        onAddBill,
                        onAddPayDate,
                        onChangePayday,
                        onPaydays,
                        onAhead,
                    )
                }
                PlanSection.LOANS -> if (book != null) {
                    LoansList(book, onPerson, onInstallment, onNewLoan, onNewInstallment)
                }
                PlanSection.BUDGETS -> if (book != null) BudgetsList(book, onAddBudget, onChangeBudget)
                PlanSection.GOALS -> if (book != null) GoalsList(book, onAddGoal, onGoal, onChangeGoal)
            }
        }
    }
}

/** Offers to turn reminders on. It is gone once they are. */
@Composable
internal fun RemindersCard() {
    val context = LocalContext.current
    // Looked at again on coming back from the question or from the phone's settings.
    val focused = LocalWindowInfo.current.isWindowFocused
    val allowed = remember(focused) {
        context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    if (allowed) return

    FloatingCard(Modifier.rise(5), spacing = 4.dp) {
        CardHeading(stringResource(R.string.reminders_title))
        Text(stringResource(R.string.reminders_off))
        val turnOn = {
            // Before Android 13 there is no question to ask: only the phone's settings can turn them on.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                context.startActivity(appSettings(context))
            }
        }
        TextButton(turnOn, Modifier.heightIn(min = 48.dp).testTag("reminders_allow")) {
            Text(stringResource(R.string.reminders_allow))
        }
    }
}

/** The page of this app in the phone's own settings. */
internal fun appSettings(context: Context) = Intent(
    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
    Uri.fromParts("package", context.packageName, null),
)
