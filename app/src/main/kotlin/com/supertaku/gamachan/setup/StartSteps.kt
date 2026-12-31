package com.supertaku.gamachan.setup

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.supertaku.gamachan.AddButton
import com.supertaku.gamachan.AppViewModel
import com.supertaku.gamachan.Form
import com.supertaku.gamachan.PLUS_INSET
import com.supertaku.gamachan.R
import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.accounts.toDetails
import com.supertaku.gamachan.budgets.BudgetsList
import com.supertaku.gamachan.budgets.budgets
import com.supertaku.gamachan.budgets.newBudget
import com.supertaku.gamachan.budgets.toDraft
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.entry.newEntry
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.guide.EntryExample
import com.supertaku.gamachan.guide.ReminderDemo
import com.supertaku.gamachan.guide.ShakeDemo
import com.supertaku.gamachan.guide.WidgetDemo
import com.supertaku.gamachan.history.EntryRow
import com.supertaku.gamachan.history.accountNames
import com.supertaku.gamachan.history.describe
import com.supertaku.gamachan.home.SafeToSpendCard
import com.supertaku.gamachan.home.home
import com.supertaku.gamachan.log.LogBar
import com.supertaku.gamachan.mascot.Clip
import com.supertaku.gamachan.mascot.MascotPlayer
import com.supertaku.gamachan.mascot.MascotSays
import com.supertaku.gamachan.moving
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.RemindersCard
import com.supertaku.gamachan.plan.Repeat
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.settings.Preferences
import com.supertaku.gamachan.ui.BankTile
import com.supertaku.gamachan.ui.CardHeading
import com.supertaku.gamachan.ui.CategoryTile
import com.supertaku.gamachan.ui.FloatingCard
import com.supertaku.gamachan.ui.ItemRow
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Movement
import com.supertaku.gamachan.ui.SectionSwitch
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.SwitchRow
import com.supertaku.gamachan.ui.WideButton
import com.supertaku.gamachan.ui.formatPesos
import com.supertaku.gamachan.ui.looks
import com.supertaku.gamachan.ui.rise
import com.supertaku.gamachan.ui.shortDay
import com.supertaku.gamachan.ui.softer
import com.supertaku.gamachan.ui.theme.CategoryLook
import com.supertaku.gamachan.ui.theme.SettleEasing
import com.supertaku.gamachan.widget.QuickAddWidget
import java.time.LocalDate

/** The next payment of every bill that is not over, the soonest first. */
internal fun Book.nextBills(today: LocalDate): List<Due> =
    openDues(today.plusDays(FAR_DAYS)).filter { !it.auto }.distinctBy { it.item.id }

internal fun Book.hasBudgets(today: LocalDate = LocalDate.now()): Boolean = budgets(today).rows.isNotEmpty()

/** Whether the screen is read aloud and touched by ear. */
internal fun isListening(context: Context): Boolean =
    context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true

/** The accounts, bills or budgets there are already, to change or to add to with the app's own forms. */
@Composable
internal fun There(step: SetupStep, book: Book, model: AppViewModel, onNext: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        StepPage(Modifier.weight(1f).testTag("start_${step.name}")) {
            when (step) {
                SetupStep.ACCOUNTS -> Accounts(book, model)
                SetupStep.BILLS -> Bills(book, model)
                SetupStep.SAFE -> WhatIsSafe(book, model)
                SetupStep.BUDGET -> {
                    val add = { model.open(Form.Budget(book.newBudget(LocalDate.now()))) }
                    // Empty for a moment while the first one is being saved, or when the last one was removed.
                    if (book.hasBudgets()) {
                        BudgetsList(book, add) { model.open(Form.Budget(it.toDraft())) }
                    } else {
                        WideButton(stringResource(R.string.budget_add), add, Modifier.testTag("add_budget"))
                    }
                }
                else -> Unit
            }
        }
        Foot { Actions(R.string.start_next, "start_next", onNext) }
    }
}

@Composable
private fun Accounts(book: Book, model: AppViewModel) {
    FloatingCard(Modifier.rise(0)) {
        book.accounts.filter { (it.kind.isMoney || it.kind.isCard) && !it.hidden }.forEach { account ->
            val balance = book.balance(account)
            ItemRow(
                name = account.name,
                note = stringResource(ACCOUNT_TYPES.first { it.first == account.kind }.second),
                amount = if (account.kind.isCard) {
                    stringResource(R.string.sum_owed, formatPesos(maxOf(0L, -balance)))
                } else {
                    formatPesos(balance)
                },
                onClick = { model.open(Form.Account(account.toDetails())) },
                modifier = Modifier.testTag("start_account_${account.id}"),
                sound = Sound.ACCOUNT,
            ) { BankTile(account) }
        }
    }
    WideButton(
        stringResource(R.string.setup_add_account),
        { model.open(Form.Account(AccountDetails())) },
        Modifier.rise(1).testTag("new_account"),
    )
}

@Composable
private fun Bills(book: Book, model: AppViewModel) {
    val today = LocalDate.now()
    val looks = remember(book) { book.looks() }
    val bills = remember(book, today) { book.nextBills(today) }
    if (bills.isNotEmpty()) {
        FloatingCard(Modifier.rise(0)) {
            bills.forEach { (bill, date) ->
                val repeats = Repeat.of(bill.repeats)
                val day = shortDay(date, today)
                ItemRow(
                    name = bill.name,
                    note = if (repeats == Repeat.ONCE) {
                        day
                    } else {
                        stringResource(R.string.start_bill_next, stringResource(repeats.label), day)
                    },
                    amount = formatPesos(bill.amount),
                    onClick = { model.openPlanned(bill.id) },
                    modifier = Modifier.testTag("start_bill_${bill.id}"),
                ) { CategoryTile(looks[bill.categoryId] ?: CategoryLook.BILLS) }
            }
        }
    }
    WideButton(stringResource(R.string.add_bill), { model.openPlanned() }, Modifier.rise(1).testTag("add_planned"))
}

/** How the money works, on the owner's own amounts: what is in safe to spend, what is not, and what budgets are for. */
@Composable
private fun WhatIsSafe(book: Book, model: AppViewModel) {
    val today = LocalDate.now()
    val home = remember(book, today) { book.home(today) }
    SafeToSpendCard(home, today, { model.openPayDate() }, Modifier.rise(0), startOpen = true)
    FloatingCard(Modifier.rise(1)) {
        CardHeading(stringResource(R.string.lesson_outside))
        Column(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.lesson_next_pay), style = MaterialTheme.typography.bodyMedium)
            val kept = book.accounts.filter { it.kind.isMoney && !it.forSpending && !it.hidden }
            if (kept.isEmpty()) {
                Text(stringResource(R.string.lesson_kept), style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(stringResource(R.string.lesson_kept_yours), style = MaterialTheme.typography.bodyMedium)
                kept.forEach { Movement(it.name, formatPesos(book.balance(it))) }
            }
        }
    }
    FloatingCard(Modifier.rise(2)) {
        CardHeading(stringResource(R.string.lesson_last))
        Text(
            stringResource(R.string.lesson_budgets),
            Modifier.padding(bottom = 8.dp).testTag("lesson_budgets"),
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** The + and the bar it opens, as they are in the app, and what was added with them. */
@Composable
internal fun FirstEntry(
    book: Book,
    model: AppViewModel,
    player: MascotPlayer,
    onTakePhoto: () -> Unit,
    onChoosePicture: () -> Unit,
    onNext: () -> Unit,
) {
    val sounds = LocalSounds.current
    val today = LocalDate.now()
    val resources = LocalResources.current
    val focus = LocalFocusManager.current
    var adding by rememberSaveable { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(model.form == null) { if (model.form != null) adding = false }
    LaunchedEffect(model.snack?.number) { if (model.snack != null) adding = false }
    val unfolded = moving(adding, 500, SettleEasing, "unfolded")
    val barShown by remember(adding, unfolded) { derivedStateOf { adding || unfolded() > 0.01f } }
    val entries = remember(book, today) { book.done.filter { it.transaction.date == today }.reversed() }

    Column(Modifier.fillMaxSize()) {
        StepPage(Modifier.weight(1f).testTag("start_ENTRY")) {
            if (entries.isEmpty()) {
                EntryExample()
                MascotSays(
                    player = player,
                    line = stringResource(R.string.start_entry_try),
                    modifier = Modifier.padding(top = 8.dp),
                    onTap = {
                        sounds.play(Sound.MASCOT)
                        player.play(Clip.POKED)
                    },
                )
            } else {
                val names = remember(book, resources) { accountNames(resources, book.accounts, book.settings.names) }
                val looks = remember(book) { book.looks() }
                FloatingCard(Modifier.rise(0)) {
                    CardHeading(stringResource(R.string.today))
                    entries.forEach { entry ->
                        val id = entry.transaction.id
                        key(id) {
                            EntryRow(entry, describe(resources, entry, names, today), looks, "start_entry_$id") {
                                val draft = entry.toDraft()
                                model.open(if (draft == null) Form.View(id) else Form.Entry(draft))
                            }
                        }
                    }
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .then(if (adding) Modifier.navigationBarsPadding().imePadding().padding(bottom = 12.dp) else Modifier),
        ) {
            if (barShown) {
                LogBar(
                    typed = model.typed,
                    book = book,
                    onType = model::type,
                    onToggle = model::toggle,
                    onUsual = model::openUsual,
                    onSend = { model.read() },
                    onForm = { model.open(Form.Entry(book.newEntry(today))) },
                    onClose = { adding = false },
                    unfolded = unfolded,
                    ready = typing,
                    onReady = { typing = false },
                    onTakePhoto = onTakePhoto,
                    onChoosePicture = onChoosePicture,
                )
            }
            AddButton(
                open = adding,
                onClick = {
                    if (adding) focus.clearFocus()
                    adding = !adding
                    typing = adding
                },
                moved = { wide, across, _ -> Offset((PLUS_INSET.toPx() - wide / 2f) * across, 0f) },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (!adding) {
            Foot {
                if (entries.isEmpty()) SkipButton(onNext) else Actions(R.string.start_next, "start_next", onNext)
            }
        }
    }
}

private enum class Extra(@StringRes val label: Int, @StringRes val said: Int, val clip: Clip) {
    WIDGET(R.string.start_widget, R.string.start_widget_said, Clip.LOOK_AROUND),
    REMINDERS(R.string.reminders_title, R.string.start_reminders_said, Clip.BILL_DUE),
    DARK(R.string.start_dark, R.string.start_dark_said, Clip.PAYDAY),
}

/** The widget, reminders and shaking for dark mode: each with its demo, and with what turns it on. */
@Composable
internal fun Extras(preferences: Preferences, player: MascotPlayer, onDone: () -> Unit) {
    val sounds = LocalSounds.current
    var extra by rememberSaveable { mutableStateOf(Extra.WIDGET) }
    LaunchedEffect(extra) { player.play(extra.clip) }
    Column(Modifier.fillMaxSize()) {
        StepPage(Modifier.weight(1f).testTag("start_EXTRAS")) {
            SectionSwitch(
                Extra.entries,
                extra,
                { stringResource(it.label) },
                { "extra_${it.name}" },
                { extra = it },
            )
            key(extra) {
                when (extra) {
                    Extra.WIDGET -> {
                        WidgetDemo(true)
                        AddWidget()
                    }
                    Extra.REMINDERS -> {
                        ReminderDemo(true)
                        RemindersCard()
                    }
                    Extra.DARK -> {
                        ShakeDemo(true)
                        FloatingCard {
                            SwitchRow(
                                title = stringResource(R.string.settings_shake),
                                note = stringResource(R.string.settings_shake_note),
                                checked = preferences.shake,
                                onChange = { preferences.shake = it },
                                modifier = Modifier.testTag("start_shake").padding(vertical = 9.dp),
                            )
                        }
                    }
                }
            }
        }
        Foot {
            MascotSays(
                player = player,
                line = stringResource(extra.said),
                aloud = true,
                onTap = {
                    sounds.play(Sound.MASCOT)
                    player.play(Clip.POKED)
                },
            )
            val next = Extra.entries.getOrNull(extra.ordinal + 1)
            if (next != null) {
                Actions(R.string.start_next, "start_next", { extra = next })
            } else {
                Actions(R.string.start_done, "start_done", onDone, sound = null)
            }
        }
    }
}

/** Has the phone put the widget on its home screen, where it can. */
@Composable
private fun AddWidget() {
    val context = LocalContext.current
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    if (manager?.isRequestPinAppWidgetSupported == true) {
        WideButton(
            stringResource(R.string.guide_widget_add),
            { manager.requestPinAppWidget(ComponentName(context, QuickAddWidget::class.java), null, null) },
            Modifier.testTag("guide_widget_add"),
        )
    } else {
        Text(
            stringResource(R.string.guide_widget_by_hand),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = softer(),
            textAlign = TextAlign.Center,
        )
    }
}
