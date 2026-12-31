package com.supertaku.gamachan

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import com.supertaku.gamachan.accounts.AccountActions
import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.accounts.AccountPage
import com.supertaku.gamachan.accounts.AccountScreen
import com.supertaku.gamachan.accounts.AccountsScreen
import com.supertaku.gamachan.accounts.toDetails
import com.supertaku.gamachan.ahead.AheadScreen
import com.supertaku.gamachan.budgets.BudgetScreen
import com.supertaku.gamachan.budgets.newBudget
import com.supertaku.gamachan.budgets.toDraft
import com.supertaku.gamachan.calendar.CalendarActions
import com.supertaku.gamachan.calendar.CalendarPart
import com.supertaku.gamachan.calendar.CalendarScreen
import com.supertaku.gamachan.calendar.CalendarView
import com.supertaku.gamachan.cards.allInstallments
import com.supertaku.gamachan.count.CountScreen
import com.supertaku.gamachan.count.FixBalanceSheet
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryScreen
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.ViewEntryScreen
import com.supertaku.gamachan.entry.newEntry
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.files.FilesPage
import com.supertaku.gamachan.goals.GoalMoneySheet
import com.supertaku.gamachan.goals.GoalScreen
import com.supertaku.gamachan.goals.GoalSheet
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.newGoal
import com.supertaku.gamachan.goals.toDraft
import com.supertaku.gamachan.history.HistoryFilter
import com.supertaku.gamachan.history.TransactionsScreen
import com.supertaku.gamachan.home.HomeScreen
import com.supertaku.gamachan.loans.InstallmentSheet
import com.supertaku.gamachan.loans.PersonScreen
import com.supertaku.gamachan.loans.PersonSheet
import com.supertaku.gamachan.loans.loans
import com.supertaku.gamachan.log.ConfirmScreen
import com.supertaku.gamachan.log.LogBar
import com.supertaku.gamachan.plan.BillMoneySheet
import com.supertaku.gamachan.plan.MoneySheet
import com.supertaku.gamachan.plan.PaidSheet
import com.supertaku.gamachan.plan.PayDateScreen
import com.supertaku.gamachan.plan.PaySheet
import com.supertaku.gamachan.plan.PlanScreen
import com.supertaku.gamachan.plan.PlanSection
import com.supertaku.gamachan.plan.PlannedScreen
import com.supertaku.gamachan.plan.Unconnected
import com.supertaku.gamachan.plan.like
import com.supertaku.gamachan.plan.newInstallment
import com.supertaku.gamachan.plan.settled
import com.supertaku.gamachan.plan.unasked
import com.supertaku.gamachan.receipt.ReceiptDialogs
import com.supertaku.gamachan.remind.Reminders
import com.supertaku.gamachan.settings.CategoriesScreen
import com.supertaku.gamachan.settings.CategoryScreen
import com.supertaku.gamachan.settings.CushionScreen
import com.supertaku.gamachan.settings.OwnNameScreen
import com.supertaku.gamachan.settings.PaySettingScreen
import com.supertaku.gamachan.settings.SettingsScreen
import com.supertaku.gamachan.settings.SoundsScreen
import com.supertaku.gamachan.settings.toPayDraft
import com.supertaku.gamachan.setup.Setup
import com.supertaku.gamachan.setup.SetupStep
import com.supertaku.gamachan.statistics.StatisticsScreen
import com.supertaku.gamachan.ui.FreshRows
import com.supertaku.gamachan.ui.LiveIcon
import com.supertaku.gamachan.ui.LiveIcons
import com.supertaku.gamachan.ui.LocalEntrance
import com.supertaku.gamachan.ui.LocalFresh
import com.supertaku.gamachan.ui.LocalHold
import com.supertaku.gamachan.ui.LocalProblem
import com.supertaku.gamachan.ui.LocalSheetBefore
import com.supertaku.gamachan.ui.LocalSounds
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.plainAmount
import com.supertaku.gamachan.ui.theme.LocalMotion
import com.supertaku.gamachan.widget.Asked
import java.time.LocalDate
import java.time.YearMonth

/** How long "Saved" and its Undo stay. */
private const val SNACK_MILLIS = 6_000L

enum class Tab(@StringRes val label: Int, val icon: LiveIcon, val sound: Sound) {
    Home(R.string.tab_home, LiveIcons.Home, Sound.HOME),
    Calendar(R.string.tab_calendar, LiveIcons.Calendar, Sound.CALENDAR),
    Plan(R.string.tab_plan, LiveIcons.Plan, Sound.PLAN),
    Accounts(R.string.tab_accounts, LiveIcons.Accounts, Sound.ACCOUNTS),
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
    var calendar by rememberSaveable { mutableStateOf(CalendarView()) }
    var section by rememberSaveable { mutableStateOf(PlanSection.BILLS) }
    val historyScroll = rememberLazyListState()

    // A tab makes its entrance when it is opened, not when it is seen again after a form is closed.
    val view = when (selected) {
        Tab.Plan -> "${selected.name} ${section.name}"
        Tab.Calendar -> "${selected.name} ${calendar.part.name}"
        else -> selected.name
    }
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
    val today = currentDay()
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
    // The widget's bar hands on what it has no room for. While the app is locked that waits, as this is not on
    // screen, and so it does while a form is being filled in.
    val asked = app.asked
    LaunchedEffect(asked, book != null, model.form == null) {
        if (asked == null || book == null || !model.makeRoom()) return@LaunchedEffect
        app.asked = null
        when (asked) {
            is Asked.Open -> model.openAsked(asked.form)
            Asked.TakePhoto -> onTakePhoto()
            Asked.ChoosePicture -> onChoosePicture()
        }
    }
    // An entry saved over a locked phone may have been a bill, which only the app may ask.
    val waiting = app.preferences.toAsk
    val unasked = remember(book, waiting, today) { book?.unasked(waiting, today) }
    LaunchedEffect(book, unasked, waiting) {
        val saved = book
        if (saved != null && unasked == null && waiting.isNotEmpty()) model.nothingToAsk(saved)
    }
    LaunchedEffect(model.form == null) { if (model.form != null) add(false) }
    // A clear line is saved as it is sent, and the bar makes way for what is said of it.
    LaunchedEffect(model.snack?.number) { if (model.snack != null) add(false) }

    fun open(entry: Entry) {
        val draft = entry.toDraft()
        model.open(if (draft == null) Form.View(entry.transaction.id) else Form.Entry(draft))
    }

    OpenReceipts(app, model, book)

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
    HearSaves(model, waiting = coming)

    // An entry to check slides up over the tab it was typed on.
    val page = model.page
    if (form?.sheet == true && page != null) {
        // What was opened from the page of an account slides up over that page.
        AccountPage(page, book, model, Modifier.clearAndSetSemantics {})
    } else if (form == null || form.sheet) {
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
                        onForm = { model.open(Form.Entry(book.newEntry(LocalDate.now()))) },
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
                            preferences = app.preferences,
                            onOpen = { model.open(Form.AccountPage(it.id)) },
                            onAdd = { model.open(Form.Account(AccountDetails())) },
                            onCount = model::openBalances,
                            onPeople = {
                                section = PlanSection.LOANS
                                selected = Tab.Plan
                            },
                            top = top,
                            bottom = bottom,
                            modifier = modifier,
                        )
                        selected == Tab.Calendar && saved != null && calendar.part == CalendarPart.TRANSACTIONS ->
                            TransactionsScreen(
                                book = saved,
                                filter = filter,
                                onFilter = { filter = it },
                                scroll = historyScroll,
                                onCalendar = { calendar = calendar.copy(part = CalendarPart.CALENDAR) },
                                onOpen = ::open,
                                onStatistics = { model.open(Form.Statistics(YearMonth.now().toString())) },
                                top = top,
                                bottom = bottom,
                                modifier = modifier,
                            )
                        selected == Tab.Calendar && saved != null -> CalendarScreen(
                            book = saved,
                            view = calendar,
                            onView = { calendar = it },
                            actions = CalendarActions(
                                onDue = model::openDue,
                                onGoalDue = model::openGoalDue,
                                onPayday = model::openPayday,
                                onOpen = ::open,
                                onSettled = { model.open(Form.Paid(it.transaction.id)) },
                                onAddBill = { model.openPlanned(due = it) },
                                onAddPayDate = { model.openPayDate() },
                                onChangePayday = { model.openPayDate(it.scheduled, it.date) },
                                onPaydays = { model.open(Form.PaySetting(saved.toPayDraft(), fromPlan = true)) },
                                onAhead = { model.open(Form.Ahead) },
                                onStatistics = {
                                    // The month being looked at, or the current one when that is still to come.
                                    val month = minOf(calendar.shownMonth(today), YearMonth.from(today))
                                    model.open(Form.Statistics(month.toString()))
                                },
                            ),
                            top = top,
                            bottom = bottom,
                            modifier = modifier,
                        )
                        selected == Tab.Plan -> PlanScreen(
                            book = saved,
                            section = section,
                            onSection = { section = it },
                            onDue = model::openDue,
                            onAddBill = { model.openPlanned() },
                            onChangeBill = { model.openPlanned(it) },
                            onPerson = { model.open(Form.Record(Form.Record.Of.PERSON, it.id)) },
                            onInstallment = { model.open(Form.Record(Form.Record.Of.INSTALLMENT, it)) },
                            onNewLoan = { borrowed ->
                                val type = when (borrowed) {
                                    null -> EntryType.LOAN
                                    true -> EntryType.BORROW
                                    false -> EntryType.LEND
                                }
                                val draft = EntryDraft(date = LocalDate.now().toEpochDay(), type = type)
                                model.open(Form.Entry(draft, door = Door.LOAN))
                            },
                            onNewInstallment = model::openInstallment,
                            onAddBudget = { saved?.let { book -> model.open(Form.Budget(book.newBudget(LocalDate.now()))) } },
                            onChangeBudget = { model.open(Form.Budget(it.toDraft())) },
                            onAddGoal = { saved?.let { book -> model.open(Form.Goal(book.newGoal())) } },
                            onGoal = { model.open(Form.Record(Form.Record.Of.GOAL, it.goal.id)) },
                            onChangeGoal = { model.open(Form.Goal(it.goal.toDraft())) },
                            top = top,
                            bottom = bottom,
                            modifier = modifier,
                        )
                        selected == Tab.Home -> HomeScreen(
                            book = saved,
                            unasked = unasked,
                            onTie = model::tie,
                            onNotTied = model::notTied,
                            onSettings = { model.open(Form.Settings) },
                            onHide = model::hideAmounts,
                            onAddPayDate = { model.openPayDate() },
                            onPayday = model::openPayday,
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
                            onFinishSetup = { app.setup = Setup(it, it.ordinal) },
                            onNoSetup = { model.setupReached(null) },
                            onPickAccount = { loose ->
                                when (loose) {
                                    is Unconnected.Payment -> model.openPlanned(loose.item.id)
                                    is Unconnected.Goal -> model.open(Form.Goal(loose.goal.goal.toDraft()))
                                }
                            },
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
    val behind = remember { Behind() }
    val before = remember(form?.javaClass) { behind.sheet }
    SideEffect { behind.sheet = form?.sheet == true }
    CompositionLocalProvider(LocalSheetBefore provides before) {
        OpenForm(form, book, model, app, onLock) { accountId ->
            filter = HistoryFilter(accountId = accountId)
            calendar = calendar.copy(part = CalendarPart.TRANSACTIONS)
            selected = Tab.Calendar
        }
    }
}

/** A picture that has been read opens its form, once nothing else is open. */
@Composable
internal fun OpenReceipts(app: GamachanApplication, model: AppViewModel, book: Book?) {
    val read = app.receipts.done
    LaunchedEffect(read, book != null, model.form == null) {
        if (read != null && book != null && model.form == null) {
            model.openReceipt(read)
            app.receipts.opened()
        }
    }
    ReceiptDialogs(app.receipts)
}

/** Plays the sound of every save from now on, but not while it is [waiting]. */
@Composable
internal fun HearSaves(model: AppViewModel, waiting: Boolean) {
    val sounds = LocalSounds.current
    var heard by remember { mutableIntStateOf(model.done?.number ?: 0) }
    val done = model.done
    LaunchedEffect(done?.number, waiting) {
        if (done != null && done.number > heard && !waiting) {
            heard = done.number
            sounds.play(done.sound)
        }
    }
}

/** Whether a sheet was open just before. */
private class Behind {
    var sheet = false
}

/** The screen or sheet for what is open over the tabs. It knows which of its fields the last save was refused for. */
@Composable
internal fun OpenForm(
    form: Form?,
    book: Book?,
    model: AppViewModel,
    app: GamachanApplication,
    onLock: (Boolean) -> Unit,
    /** Shows everything recorded with an account, in Transactions. */
    onTransactions: (Long) -> Unit = {},
) = CompositionLocalProvider(LocalProblem provides model.problem) {
    FormOf(form, book, model, app, onLock, onTransactions)
}

@Composable
private fun FormOf(
    form: Form?,
    book: Book?,
    model: AppViewModel,
    app: GamachanApplication,
    onLock: (Boolean) -> Unit,
    onTransactions: (Long) -> Unit,
) {
    when (form) {
        null -> Unit
        is Form.Entry -> book?.let {
            EntryScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onDelete = model::delete,
                onPerson = { person -> model.open(Form.Record(Form.Record.Of.PERSON, person.id)) },
                onClose = model::close,
                onDirect = { model.open(Form.Planned(it.newInstallment(LocalDate.now()).like(form.draft))) },
                onAddAccount = {
                    model.open(Form.Account(AccountDetails(kind = AccountKind.PAY_LATER), under = form))
                },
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
            start = form.start,
            book = book,
            message = model.message,
            onChange = { model.change(form.copy(details = it)) },
            onSave = model::save,
            onDelete = model::deleteAccount,
            onCloseAccount = model::closeAccount,
            onClose = model::close,
        )
        is Form.AccountPage -> AccountPage(form, book, model, onAll = onTransactions)
        is Form.Money -> book?.let {
            MoneySheet(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onSkip = model::skip,
                onSetAside = model::openBillMoney,
                onFree = model::freeBillMoney,
                onAmount = model::saveBillAmount,
                onEdit = {
                    // What pays a card is not a bill of its own: it is the card that can be changed.
                    val card = it.accounts.find { row -> row.id == form.draft.toId && row.kind.isCard }
                    if (card != null) model.open(Form.Account(card.toDetails())) else model.openPlanned(form.bill?.plannedId)
                },
                onClose = model::close,
            )
        }
        is Form.Sweldo -> book?.let {
            PaySheet(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
        }
        is Form.BillMoney -> book?.let {
            BillMoneySheet(
                form,
                it,
                model.message,
                model::change,
                onSave = model::save,
                onFree = model::freeBillMoney,
                onClose = model::close,
            )
        }
        is Form.Paid -> book?.let {
            // Taken back a moment ago, so there is nothing left to show.
            val settled = remember(it) { it.settled()[form.entryId] } ?: return@let Gone(model)
            PaidSheet(
                settled,
                it,
                model.message,
                onNotPaid = model::notPaid,
                onEdit = {
                    val draft = settled.entry.toDraft()
                    model.open(if (draft == null) Form.View(form.entryId) else Form.Entry(draft))
                },
                onClose = model::close,
            )
        }
        is Form.Record -> book?.let { RecordSheet(form, it, model) }
        is Form.Planned -> book?.let {
            PlannedScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onDelete = model::deletePlanned,
                onClose = model::close,
                onCard = {
                    val card = newInstallment(LocalDate.now())
                    model.open(card.copy(draft = card.draft.like(form.draft)))
                },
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
                onFinish = { finished -> model.finishGoal(form.draft.id, finished) },
                onDelete = model::deleteGoal,
                onClose = model::close,
            )
        }
        is Form.GoalMoney -> book?.let {
            GoalMoneySheet(
                form,
                it,
                model.message,
                model::change,
                onSave = model::save,
                onSkip = model::skip,
                onClose = model::close,
            )
        }
        is Form.Statistics -> book?.let {
            StatisticsScreen(form, it, onChange = model::change, onClose = model::close)
        }
        is Form.Ahead -> book?.let { AheadScreen(it, onClose = model::close) }
        is Form.Count -> book?.let {
            if (form.only) {
                FixBalanceSheet(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
            } else {
                CountScreen(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
            }
        }
        is Form.Person -> book?.let {
            PersonScreen(
                form,
                it,
                model.message,
                model::change,
                onSave = model::save,
                onPlan = { plan -> if (plan == null) model.openRepayment(form.id) else model.openPlanned(plan) },
                onGiveUp = { left ->
                    val draft = EntryDraft(
                        date = LocalDate.now().toEpochDay(),
                        type = EntryType.GIVE_UP,
                        amount = plainAmount(left),
                        personId = form.id,
                    )
                    model.open(Form.Entry(draft))
                },
                onClose = model::close,
            )
        }
        is Form.Settings -> book?.let {
            SettingsScreen(
                it,
                app.preferences,
                onGuide = {
                    model.close()
                    app.setup = Setup(SetupStep.PAYDAY, it.settings.setupStep, fromSettings = true)
                },
                onOpen = model::open,
                onFiles = app.files::show,
                phoneSecured = app.lock.phoneSecured,
                onLock = onLock,
                onMute = model::muteJokes,
                onClose = model::close,
            )
        }
        is Form.PaySetting -> book?.let {
            PaySettingScreen(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
        }
        is Form.Cushion ->
            CushionScreen(form, model.message, model::change, onSave = model::save, onClose = model::close)
        is Form.Sounds -> SoundsScreen(app.preferences, onClose = model::close)
        is Form.Categories -> book?.let { CategoriesScreen(it, onOpen = model::open, onClose = model::close) }
        is Form.Category -> book?.let {
            CategoryScreen(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onHide = model::hideCategory,
                onDelete = model::deleteCategory,
                onClose = model::close,
            )
        }
        is Form.OwnNaming ->
            OwnNameScreen(form, model.message, model::change, onSave = model::save, onClose = model::close)
    }
}

/** The page of an account with all that it leads to. One that is gone since closes by itself. */
@Composable
private fun AccountPage(
    form: Form.AccountPage,
    book: Book?,
    model: AppViewModel,
    modifier: Modifier = Modifier,
    /** Shows everything recorded with this account. */
    onAll: (Long) -> Unit = {},
) {
    if (book == null) return
    val account = book.accounts.find { it.id == form.id } ?: return Gone(model)
    val today = currentDay().toEpochDay()
    AccountPage(
        account,
        book,
        model.snack,
        AccountActions(
            onMove = {
                if (account.kind.isCard) {
                    model.payCard(account.id)
                } else {
                    model.open(Form.Entry(EntryDraft(date = today, type = EntryType.TRANSFER, accountId = account.id)))
                }
            },
            onFix = { model.openFixBalance(account.id) },
            onEdit = { model.open(Form.Account(account.toDetails())) },
            onReopen = { model.reopenAccount(account.id) },
            onCharge = { model.open(Form.Entry(EntryDraft(date = today, type = EntryType.CHARGE, accountId = account.id))) },
            onInstallment = { model.open(Form.Record(Form.Record.Of.INSTALLMENT, it)) },
            onOpen = { entry ->
                val draft = entry.toDraft()
                model.open(if (draft == null) Form.View(entry.transaction.id) else Form.Entry(draft))
            },
            onAll = {
                model.close()
                onAll(account.id)
            },
            onUndo = model::undo,
            onDismiss = model::dismiss,
            onClose = model::close,
        ),
        modifier,
    )
}

/** A goal, a person or an installment at a glance. One that is gone since closes by itself. */
@Composable
private fun RecordSheet(form: Form.Record, book: Book, model: AppViewModel) {
    val today = currentDay()
    when (form.of) {
        Form.Record.Of.GOAL -> {
            val goal = book.goals().find { it.goal.id == form.id } ?: return Gone(model)
            GoalSheet(
                goal,
                book,
                model.message,
                onMoney = { model.openGoalMoney(goal, it) },
                onFinish = { model.finishGoal(goal.goal.id, true) },
                onEdit = { model.open(Form.Goal(goal.goal.toDraft())) },
                onClose = model::close,
            )
        }
        Form.Record.Of.PERSON -> {
            val loans = remember(book, today) { book.loans(today) }
            val row = (loans.iOwe + loans.owedToMe).find { it.person.id == form.id } ?: return Gone(model)
            PersonSheet(
                row,
                book,
                model.message,
                onMoney = { model.openLoanMoney(row.person, it) },
                onPay = { row.next?.let(model::openDue) },
                onPlan = { model.openRepayment(row.person.id) },
                onEdit = { model.open(Form.Person(row.person.id, row.person.name)) },
                onStart = { start -> start.toDraft()?.let { model.open(Form.Entry(it)) } },
                onClose = model::close,
            )
        }
        Form.Record.Of.INSTALLMENT -> {
            val row = remember(book, today) { book.allInstallments(today) }.find { it.entry.transaction.id == form.id }
                ?: return Gone(model)
            InstallmentSheet(
                row,
                book,
                model.message,
                onPayBill = { model.payCard(row.card.id) },
                onPayOff = { model.payOff(form.id, row.card.id) },
                onEdit = { row.entry.toDraft()?.let { model.open(Form.Entry(it)) } },
                onClose = model::close,
            )
        }
    }
}

@Composable
private fun Gone(model: AppViewModel) {
    LaunchedEffect(Unit) { model.close() }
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
        val next = number > last && (from is Form.Confirm || from is Form.Entry || from is Form.Sweldo)
        last = maxOf(last, number)
        return next
    }
}
