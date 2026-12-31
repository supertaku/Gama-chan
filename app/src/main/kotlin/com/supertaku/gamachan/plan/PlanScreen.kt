package com.supertaku.gamachan.plan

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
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
import com.supertaku.gamachan.settings.rememberReminders
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.TextButton
import com.supertaku.gamachan.ui.rise
import java.time.LocalDate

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
    onAddBill: (LocalDate?) -> Unit,
    onAddPayDate: () -> Unit,
    onChangePayday: (Payday) -> Unit,
    /** Opens the days pay is expected on. */
    onPaydays: () -> Unit,
    onAhead: () -> Unit,
    onPerson: (AccountRow) -> Unit,
    /** Opens the sheet of the installment recorded by this entry. */
    onInstallment: (Long) -> Unit,
    /** With whether it was borrowed, where that is known. */
    onNewLoan: (Boolean?) -> Unit,
    onNewInstallment: () -> Unit,
    /** With whether it is for each payday. */
    onAddBudget: (Boolean) -> Unit,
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
    val reminders = rememberReminders()
    if (reminders.on) return

    FloatingCard(Modifier.rise(5), spacing = 4.dp) {
        CardHeading(stringResource(R.string.reminders_title))
        Text(stringResource(R.string.reminders_off))
        TextButton(reminders.change, Modifier.heightIn(min = 48.dp).testTag("reminders_allow")) {
            Text(stringResource(R.string.reminders_allow))
        }
    }
}
