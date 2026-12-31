package com.supertaku.gamachan

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.accounts.AccountScreen
import com.supertaku.gamachan.accounts.AccountsScreen
import com.supertaku.gamachan.accounts.toDetails
import com.supertaku.gamachan.ahead.AheadScreen
import com.supertaku.gamachan.budgets.BudgetDraft
import com.supertaku.gamachan.budgets.BudgetScreen
import com.supertaku.gamachan.budgets.toDraft
import com.supertaku.gamachan.count.CountScreen
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryScreen
import com.supertaku.gamachan.entry.ViewEntryScreen
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.files.FilesPage
import com.supertaku.gamachan.goals.GoalDraft
import com.supertaku.gamachan.goals.GoalMoneyScreen
import com.supertaku.gamachan.goals.GoalScreen
import com.supertaku.gamachan.goals.goalMoneyDraft
import com.supertaku.gamachan.goals.toDraft
import com.supertaku.gamachan.history.HistoryFilter
import com.supertaku.gamachan.history.HistoryScreen
import com.supertaku.gamachan.history.HistoryView
import com.supertaku.gamachan.home.HomeScreen
import com.supertaku.gamachan.loans.PersonScreen
import com.supertaku.gamachan.log.ConfirmScreen
import com.supertaku.gamachan.log.LogBar
import com.supertaku.gamachan.plan.PayArrivedScreen
import com.supertaku.gamachan.plan.PayBillScreen
import com.supertaku.gamachan.plan.PayDateScreen
import com.supertaku.gamachan.plan.PlanScreen
import com.supertaku.gamachan.plan.PlanSection
import com.supertaku.gamachan.plan.PlannedScreen
import com.supertaku.gamachan.plan.SplitScreen
import com.supertaku.gamachan.receipt.ReceiptDialogs
import com.supertaku.gamachan.remind.Reminders
import com.supertaku.gamachan.settings.CategoriesScreen
import com.supertaku.gamachan.settings.CategoryScreen
import com.supertaku.gamachan.settings.CushionScreen
import com.supertaku.gamachan.settings.PaySettingScreen
import com.supertaku.gamachan.settings.SettingsScreen
import com.supertaku.gamachan.statistics.StatisticsScreen
import com.supertaku.gamachan.ui.DiscardDialog
import com.supertaku.gamachan.ui.FreshRows
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalEntrance
import com.supertaku.gamachan.ui.LocalFresh
import com.supertaku.gamachan.ui.LocalHold
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.floatingBar
import com.supertaku.gamachan.ui.popIn
import com.supertaku.gamachan.ui.rememberRubberBand
import com.supertaku.gamachan.ui.theme.LocalMotion
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay

/** How long "Saved" and its Undo stay. */
private const val SNACK_MILLIS = 6_000L

enum class Tab(@StringRes val label: Int, val icon: LiveIcon, val sound: Sound) {
    Home(R.string.tab_home, LiveIcons.Home, Sound.HOME),
    Accounts(R.string.tab_accounts, LiveIcons.Accounts, Sound.ACCOUNTS),
    Plan(R.string.tab_plan, LiveIcons.Plan, Sound.PLAN),
    History(R.string.tab_history, LiveIcons.History, Sound.HISTORY),
}

@Composable
fun GamachanApp(
    /** The app lock was switched on or off in settings. */
    onLock: (Boolean) -> Unit = {},
    /** The lock is on, but the phone has no screen lock to ask with. */
    lockPaused: Boolean = false,
    /** Opens the phone's camera app for a receipt. */
    onTakePhoto: () -> Unit = {},
    /** Opens Android's photo picker for a picture of one. */
    onChoosePicture: () -> Unit = {},
) {
    val activity = LocalActivity.current as ComponentActivity
    val model = remember(activity) { ViewModelProvider(activity)[AppViewModel::class.java] }
    val app = activity.application as GamachanApplication
    val book by model.book.collectAsState()

    // Kept up here so they are still there after a form is closed.
    var selected by rememberSaveable { mutableStateOf(Tab.Home) }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter()) }
    var historyView by rememberSaveable { mutableStateOf(HistoryView()) }
    var section by rememberSaveable { mutableStateOf(PlanSection.UPCOMING) }
    val historyScroll = rememberLazyListState()

    // A tab makes its entrance when it is opened, not when it is seen again after a form is closed.
    val view = if (selected == Tab.Plan) "${selected.name} ${section.name}" else selected.name
    var risen by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(view, book != null) {
        if (book != null) {
            withFrameNanos {}
            risen = view
        }
    }

    // Counting cash can start from Accounts, and Gama-chan answers it on Home.
    LaunchedEffect(model.showHome) {
        if (model.showHome) {
            selected = Tab.Home
            model.homeShown()
        }
    }
    // The reminder alarm is set again after every change to what is saved.
    val context = LocalContext.current.applicationContext
    LaunchedEffect(book) {
        val saved = book
        if (saved != null) Reminders.schedule(context, saved)
    }
    // Gama-chan follows the money whichever tab is open, so that no day of it is missed.
    val today = LocalDate.now()
    LaunchedEffect(book, today) {
        val saved = book
        if (saved != null) model.noticeMascot(saved, today)
    }

    // Whether the log bar is open, and whether it still has to take the cursor.
    var adding by rememberSaveable { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    fun add(open: Boolean) {
        adding = open
        typing = open
    }
    // The widget asks for the log bar. While the app is locked the asking waits, as this is not on screen.
    LaunchedEffect(app.quickAdd) {
        if (app.quickAdd) {
            app.quickAdd = false
            if (model.showLogBar()) add(true)
        }
    }
    LaunchedEffect(model.form == null) { if (model.form != null) add(false) }

    fun open(entry: Entry) {
        val draft = entry.toDraft()
        model.open(if (draft == null) Form.View(entry.transaction.id) else Form.Entry(draft))
    }

    // A picture that has been read opens its form, once nothing else is open over the tabs.
    val read = app.receipts.done
    LaunchedEffect(read, book != null, model.form == null) {
        if (read != null && book != null && model.form == null) {
            model.openReceipt(read)
            app.receipts.opened()
        }
    }
    ReceiptDialogs(app.receipts)

    val form = model.form
    // What was just added flies to Gama-chan as a coin when it was added on Home, and its row is pointed out.
    val justSaved = model.snack as? Snack.Saved
    val fresh = remember(justSaved?.number) {
        FreshRows(justSaved?.changes.orEmpty().filterIsInstance<Change>().filter { it.isNew }.map { it.id }.toSet())
    }
    val motion = LocalMotion.current
    val throws = remember { Throws() }
    val coin = remember(form == null, justSaved?.number) {
        justSaved?.number?.takeIf {
            form == null && throws.isNext(it) && motion && selected == Tab.Home && fresh.ids.isNotEmpty()
        }
    }
    SideEffect { throws.from = form }
    var caught by remember { mutableIntStateOf(0) }
    val coming = coin != null && coin != caught
    // Heard when Gama-chan has the coin, or at once when none is thrown.
    val sounds = LocalSounds.current
    var heard by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(justSaved?.number, coming) {
        val number = justSaved?.number ?: return@LaunchedEffect
        if (number > heard && !coming) {
            heard = number
            sounds.play(Sound.SAVED)
        }
    }

    // An entry to check slides up over the tab it was typed on.
    if (form == null || form is Form.Confirm) {
        CompositionLocalProvider(LocalFresh provides fresh, LocalHold provides (coming || form != null)) {
            Tabs(
                selected,
                onSelect = { selected = it },
                adding = adding,
                onAdding = ::add,
                // What lies behind the sheet is not there for a screen reader.
                modifier = if (form == null) Modifier else Modifier.clearAndSetSemantics {},
                unsaved = model.typed.text.isNotBlank(),
                onDiscard = { model.type("") },
                snack = model.snack,
                onUndo = model::undo,
                onDismiss = model::dismiss,
                coin = coin,
                onCaught = { caught = coin ?: 0 },
                logBar = { unfolded ->
                    LogBar(
                        typed = model.typed,
                        book = book,
                        onType = model::type,
                        onToggle = model::toggle,
                        onUsual = model::openUsual,
                        onSend = { model.read() },
                        onForm = { model.open(Form.Entry(EntryDraft(date = LocalDate.now().toEpochDay()))) },
                        onClose = { add(false) },
                        unfolded = unfolded,
                        ready = typing,
                        onReady = { typing = false },
                        onTakePhoto = onTakePhoto,
                        onChoosePicture = onChoosePicture,
                    )
                },
            ) { modifier, top, bottom ->
                val saved = book
                CompositionLocalProvider(LocalEntrance provides (risen != view)) {
                    when {
                        selected == Tab.Accounts && saved != null -> AccountsScreen(
                            book = saved,
                            onOpen = { model.open(Form.Account(it.toDetails())) },
                            onAdd = { model.open(Form.Account(AccountDetails())) },
                            onCount = model::openCount,
                            onPeople = {
                                section = PlanSection.LOANS
                                selected = Tab.Plan
                            },
                            top = top,
                            bottom = bottom,
                            modifier = modifier,
                        )
                        selected == Tab.History && saved != null -> HistoryScreen(
                            book = saved,
                            filter = filter,
                            onFilter = { filter = it },
                            scroll = historyScroll,
                            view = historyView,
                            onView = { historyView = it },
                            onOpen = ::open,
                            onStatistics = {
                                // The month being looked at in the calendar, or the current one.
                                val month = historyView.month.takeIf { historyView.calendar }
                                model.open(Form.Statistics(month ?: YearMonth.now().toString()))
                            },
                            top = top,
                            bottom = bottom,
                            modifier = modifier,
                        )
                        selected == Tab.Plan -> PlanScreen(
                            book = saved,
                            section = section,
                            onSection = { section = it },
                            onDue = model::openDue,
                            onPayday = model::openPayday,
                            onAddBill = { model.openPlanned() },
                            onAddPayDate = { model.openPayDate() },
                            onChangePayday = { model.openPayDate(it.scheduled, it.date) },
                            onAhead = { model.open(Form.Ahead) },
                            onLoanEntry = { model.open(Form.Entry(it)) },
                            onPlanRepayment = model::openRepayment,
                            onChangePlanned = { model.openPlanned(it) },
                            onRenamePerson = { model.open(Form.Person(it.id, it.name)) },
                            onAddBudget = { model.open(Form.Budget(BudgetDraft())) },
                            onChangeBudget = { model.open(Form.Budget(it.toDraft())) },
                            onAddGoal = {
                                model.open(Form.Goal(GoalDraft(plannedDate = LocalDate.now().toEpochDay())))
                            },
                            onChangeGoal = { model.open(Form.Goal(it.goal.toDraft(LocalDate.now()))) },
                            onGoalMoney = { goal, way ->
                                saved?.let { model.open(Form.GoalMoney(it.goalMoneyDraft(goal, way))) }
                            },
                            top = top,
                            bottom = bottom,
                            modifier = modifier,
                        )
                        selected == Tab.Home -> HomeScreen(
                            book = saved,
                            onSettings = { model.open(Form.Settings) },
                            onHide = model::hideAmounts,
                            onAddPayDate = { model.openPayDate() },
                            onDue = model::openDue,
                            onOpen = ::open,
                            // He speaks once he has the coin.
                            answer = model.answer.takeUnless { coming },
                            coming = coming,
                            onAnswered = model::answered,
                            onCount = model::openCount,
                            onSkipCount = model::skipCount,
                            onRetype = model::openRetype,
                            onSkipGap = model::skipGap,
                            onBackUp = { app.files.show(FilesPage.BACKUP) },
                            lockPaused = lockPaused,
                            top = top,
                            bottom = bottom,
                            modifier = modifier,
                        )
                        else -> EmptyTab(selected, modifier.padding(top = top))
                    }
                }
            }
        }
    }
    when (form) {
        null -> Unit
        is Form.Entry -> book?.let {
            EntryScreen(
                draft = form.draft,
                book = it,
                message = model.message,
                onChange = { draft -> model.change(form.copy(draft = draft)) },
                onSave = model::save,
                onDelete = model::delete,
                onClose = model::close,
                unsaved = form.draft != form.start,
                photoFailed = form.photoFailed,
            )
        }
        is Form.Confirm -> book?.let {
            ConfirmScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onClose = model::close,
            )
        }
        is Form.View -> book?.let {
            ViewEntryScreen(form.id, it, model.message, onDelete = model::delete, onClose = model::close)
        }
        is Form.Account -> AccountScreen(
            details = form.details,
            book = book,
            message = model.message,
            onChange = { model.change(Form.Account(it)) },
            onSave = model::save,
            onClose = model::close,
            onEntry = { model.open(Form.Entry(it)) },
        )
        is Form.Bill -> book?.let {
            PayBillScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onEdit = { model.openPlanned(form.plannedId) },
                onSkip = model::skipBill,
                onClose = model::close,
            )
        }
        is Form.Sweldo -> book?.let {
            PayArrivedScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onMove = { scheduled, date -> model.openPayDate(scheduled, date) },
                onClose = model::close,
            )
        }
        is Form.Split -> SplitScreen(
            form = form,
            book = book,
            message = model.message,
            onChange = model::change,
            onSave = model::save,
            onClose = model::close,
        )
        is Form.Planned -> book?.let {
            PlannedScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onDelete = model::deletePlanned,
                onClose = model::close,
            )
        }
        is Form.PayDate -> book?.let {
            PayDateScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onUsualDate = model::resetPayday,
                onRemove = model::removePayDate,
                onClose = model::close,
            )
        }
        is Form.Budget -> book?.let {
            BudgetScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onRemove = model::removeBudget,
                onClose = model::close,
            )
        }
        is Form.Goal -> book?.let {
            GoalScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onFinish = model::finishGoal,
                onDelete = model::deleteGoal,
                onClose = model::close,
            )
        }
        is Form.GoalMoney -> book?.let {
            GoalMoneyScreen(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
        }
        is Form.Statistics -> book?.let {
            StatisticsScreen(form, it, onChange = model::change, onClose = model::close)
        }
        is Form.Ahead -> book?.let { AheadScreen(it, onClose = model::close) }
        is Form.Count -> book?.let {
            CountScreen(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
        }
        is Form.Person ->
            PersonScreen(form, model.message, model::change, onSave = model::save, onClose = model::close)
        is Form.Settings -> book?.let {
            SettingsScreen(
                it,
                app.preferences,
                onGuide = { app.guide = true },
                onOpen = model::open,
                onFiles = app.files::show,
                phoneSecured = app.lock.phoneSecured,
                onLock = onLock,
                onMute = model::muteJokes,
                onClose = model::close,
            )
        }
        is Form.PaySetting ->
            PaySettingScreen(form, model.message, model::change, onSave = model::save, onClose = model::close)
        is Form.Cushion ->
            CushionScreen(form, model.message, model::change, onSave = model::save, onClose = model::close)
        is Form.Categories -> book?.let { CategoriesScreen(it, onOpen = model::open, onClose = model::close) }
        is Form.Category -> book?.let {
            CategoryScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onHide = model::hideCategory,
                onClose = model::close,
            )
        }
    }
}

/** Shown for the moment it takes to read the database. */
@Composable
private fun EmptyTab(tab: Tab, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxSize()
            .testTag("screen_${tab.name}")
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Text(
            text = stringResource(tab.label),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Whether a save is one to throw a coin for: once, and only from the screens that add an entry. */
private class Throws {
    var from: Form? = null
    private var last = 0

    fun isNext(number: Int): Boolean {
        val next = number > last && (from is Form.Confirm || from is Form.Entry)
        last = maxOf(last, number)
        return next
    }
}
