package com.supertaku.gamachan

import androidx.compose.foundation.layout.only
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.supertaku.gamachan.accounts.AccountActions
import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.accounts.AccountPage
import com.supertaku.gamachan.accounts.AccountScreen
import com.supertaku.gamachan.accounts.toDetails
import com.supertaku.gamachan.ahead.AheadScreen
import com.supertaku.gamachan.budgets.BudgetScreen
import com.supertaku.gamachan.budgets.toDraft
import com.supertaku.gamachan.cards.allInstallments
import com.supertaku.gamachan.count.CountScreen
import com.supertaku.gamachan.count.FixBalanceSheet
import com.supertaku.gamachan.count.OverspendingSheet
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.data.person
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryScreen
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.ViewEntryScreen
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.goals.GoalMoneySheet
import com.supertaku.gamachan.goals.GoalScreen
import com.supertaku.gamachan.goals.GoalSheet
import com.supertaku.gamachan.goals.goals
import com.supertaku.gamachan.goals.planStart
import com.supertaku.gamachan.goals.toDraft
import com.supertaku.gamachan.guide.GuideScreen
import com.supertaku.gamachan.guide.MoneyMapScreen
import com.supertaku.gamachan.loans.InstallmentSheet
import com.supertaku.gamachan.loans.PersonScreen
import com.supertaku.gamachan.loans.PersonSheet
import com.supertaku.gamachan.loans.loans
import com.supertaku.gamachan.history.HistoryFilter
import com.supertaku.gamachan.log.ConfirmScreen
import com.supertaku.gamachan.log.TypeScreen
import com.supertaku.gamachan.log.askText
import com.supertaku.gamachan.mascot.IdScreen
import com.supertaku.gamachan.plan.BillMoneySheet
import com.supertaku.gamachan.plan.MoneySheet
import com.supertaku.gamachan.plan.PaidSheet
import com.supertaku.gamachan.plan.PayDateDraft
import com.supertaku.gamachan.plan.PayDateScreen
import com.supertaku.gamachan.plan.PaySheet
import com.supertaku.gamachan.plan.PlannedScreen
import com.supertaku.gamachan.plan.alreadyPaid
import com.supertaku.gamachan.plan.like
import com.supertaku.gamachan.plan.settled
import com.supertaku.gamachan.settings.CategoriesScreen
import com.supertaku.gamachan.settings.CategoryScreen
import com.supertaku.gamachan.settings.CushionScreen
import com.supertaku.gamachan.settings.OwnNameScreen
import com.supertaku.gamachan.settings.PaySettingScreen
import com.supertaku.gamachan.settings.SettingsScreen
import com.supertaku.gamachan.settings.SoundsScreen
import com.supertaku.gamachan.settings.toPayDraft
import com.supertaku.gamachan.statistics.StatisticsScreen
import com.supertaku.gamachan.ui.LocalProblem
import com.supertaku.gamachan.ui.currentDay
import com.supertaku.gamachan.ui.plainAmount
import java.time.LocalDate

/** The screen or sheet for what is open over the tabs. It knows which of its fields the last save was refused for. */
@Composable
internal fun OpenForm(
    form: Form?,
    book: Book?,
    model: AppViewModel,
    app: GamachanApplication,
    onLock: (Boolean) -> Unit,
    /** Shows everything recorded with an account, in Transactions. */
    onTransactions: (HistoryFilter) -> Unit = {},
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
    onTransactions: (HistoryFilter) -> Unit,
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
                onClose = model::close,
                onWay = model::openInstallment,
                onAddAccount = { kind -> model.open(Form.Account(AccountDetails(kind = kind), under = form)) },
            )
        }
        is Form.Typing -> book?.let {
            TypeScreen(form, it, model.message ?: model.asking?.let { asking -> askText(asking) }, onChange = model::change, onSave = model::save, onClose = model::close)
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
        is Form.AccountPage -> AccountPage(form, book, model, onAll = { onTransactions(HistoryFilter(accountId = it)) })
        is Form.Money -> book?.let {
            MoneySheet(
                form = form,
                book = it,
                message = model.message,
                onChange = model::change,
                onSave = model::save,
                onSkip = model::skip,
                onAlready = model::payAlready,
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
                    val draft = settled.entry?.toDraft()
                    model.open(if (draft == null) Form.View(form.entryId) else Form.Entry(draft))
                },
                onClose = model::close,
            )
        }
        is Form.AlreadyPaid -> book?.let {
            val settled = remember(it) { it.alreadyPaid().find { one -> one.bill == form.bill } } ?: return@let Gone(model)
            PaidSheet(
                settled,
                it,
                model.message,
                onNotPaid = model::notPaid,
                onEdit = { model.openPlanned(form.bill.plannedId) },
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
                onWay = model::openInstallment,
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
                onPayday = { oneDate ->
                    // The first day a payday can be on for it to count.
                    val first = it.planStart(LocalDate.now())
                    model.open(
                        if (oneDate) Form.PayDate(PayDateDraft(null, first), under = form) else Form.PaySetting(it.toPayDraft(), goal = form),
                    )
                },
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
            StatisticsScreen(
                form,
                it,
                onChange = model::change,
                onEntries = { category, month ->
                    model.close()
                    onTransactions(HistoryFilter(categoryId = category, month = month.toString()))
                },
                onClose = model::close,
            )
        }
        is Form.Ahead -> book?.let { AheadScreen(it, onClose = model::close) }
        is Form.Count -> book?.let {
            if (form.only) {
                FixBalanceSheet(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
            } else {
                CountScreen(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
            }
        }
        is Form.Overspending -> book?.let {
            OverspendingSheet(form, it, model.message, model::change, onSave = model::save, onClose = model::close)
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
        is Form.MascotId -> book?.let { IdScreen(it, onClose = model::close) }
        is Form.Guide -> GuideScreen(
            from = app.preferences.guideStep,
            onStep = { app.preferences.guideStep = it },
            onClose = model::close,
        )
        is Form.MoneyMap -> MoneyMapScreen(onClose = model::close)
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
internal fun AccountPage(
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
                    model.open(
                        Form.Entry(
                            EntryDraft(date = today, type = EntryType.TRANSFER, accountId = account.id),
                            door = Door.TRANSFER,
                        ),
                    )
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
