package com.supertaku.gamachan

import android.app.Application
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.budgets.open
import com.supertaku.gamachan.cards.cardSum
import com.supertaku.gamachan.count.BalanceFirst
import com.supertaku.gamachan.count.CashCount
import com.supertaku.gamachan.count.CountDraft
import com.supertaku.gamachan.count.askBalance
import com.supertaku.gamachan.count.balanceRetype
import com.supertaku.gamachan.count.cashCount
import com.supertaku.gamachan.count.save
import com.supertaku.gamachan.count.saveChecked
import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.BillDue
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.MoveTo
import com.supertaku.gamachan.data.Refused
import com.supertaku.gamachan.data.Spot
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.addPayDate
import com.supertaku.gamachan.data.changePayday
import com.supertaku.gamachan.data.closeAccount
import com.supertaku.gamachan.data.confirmPaydayWith
import com.supertaku.gamachan.data.confirmPlanned
import com.supertaku.gamachan.data.countAsked
import com.supertaku.gamachan.data.deleteAccount
import com.supertaku.gamachan.data.deleteCategory
import com.supertaku.gamachan.data.deleteGoal
import com.supertaku.gamachan.data.deletePlanned
import com.supertaku.gamachan.data.finishGoal
import com.supertaku.gamachan.data.finishSetup
import com.supertaku.gamachan.data.freeBillMoney
import com.supertaku.gamachan.data.hasMoneyAccount
import com.supertaku.gamachan.data.hideAmounts
import com.supertaku.gamachan.data.hideCategory
import com.supertaku.gamachan.data.makeDueAgain
import com.supertaku.gamachan.data.muteJokes
import com.supertaku.gamachan.data.payAlready
import com.supertaku.gamachan.data.removeBudget
import com.supertaku.gamachan.data.removePayDate
import com.supertaku.gamachan.data.rename
import com.supertaku.gamachan.data.renamePerson
import com.supertaku.gamachan.data.reopenAccount
import com.supertaku.gamachan.data.saveGoal
import com.supertaku.gamachan.data.savePlanned
import com.supertaku.gamachan.data.savePlannedPaidAlready
import com.supertaku.gamachan.data.setBillAmount
import com.supertaku.gamachan.data.setSetupStep
import com.supertaku.gamachan.data.settleWith
import com.supertaku.gamachan.data.skipGap
import com.supertaku.gamachan.data.skipGoal
import com.supertaku.gamachan.data.skipPlanned
import com.supertaku.gamachan.data.updateMascot
import com.supertaku.gamachan.engine.AMOUNT_IS_ZERO
import com.supertaku.gamachan.engine.PaySchedule
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.countedAlready
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.goals.GoalDue
import com.supertaku.gamachan.goals.GoalState
import com.supertaku.gamachan.goals.GoalWay
import com.supertaku.gamachan.goals.SAVINGS
import com.supertaku.gamachan.goals.goalMoneyDraft
import com.supertaku.gamachan.goals.goalsToAdd
import com.supertaku.gamachan.loans.loanDraft
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.Logged
import com.supertaku.gamachan.log.Span
import com.supertaku.gamachan.log.Typed
import com.supertaku.gamachan.log.Asking
import com.supertaku.gamachan.log.areClear
import com.supertaku.gamachan.log.asking
import com.supertaku.gamachan.log.readLines
import com.supertaku.gamachan.log.joined
import com.supertaku.gamachan.log.logged
import com.supertaku.gamachan.log.needsFields
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import com.supertaku.gamachan.log.withGoals
import com.supertaku.gamachan.mascot.Reaction
import com.supertaku.gamachan.mascot.reaction
import com.supertaku.gamachan.mascot.remembered
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.MOVED_DAYS
import com.supertaku.gamachan.plan.PayDateDraft
import com.supertaku.gamachan.plan.PayWay
import com.supertaku.gamachan.plan.PlannedKind
import com.supertaku.gamachan.plan.Settled
import com.supertaku.gamachan.plan.billMoneyDraft
import com.supertaku.gamachan.plan.cardDraft
import com.supertaku.gamachan.plan.cardPayment
import com.supertaku.gamachan.plan.centavos
import com.supertaku.gamachan.plan.expectedPay
import com.supertaku.gamachan.plan.installmentForm
import com.supertaku.gamachan.plan.newPlanned
import com.supertaku.gamachan.plan.nextCardDue
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.payAccount
import com.supertaku.gamachan.plan.payDraft
import com.supertaku.gamachan.plan.payShares
import com.supertaku.gamachan.plan.payingDraft
import com.supertaku.gamachan.plan.savePay
import com.supertaku.gamachan.plan.settled
import com.supertaku.gamachan.plan.toPlannedDraft
import com.supertaku.gamachan.plan.typed
import com.supertaku.gamachan.plan.unusedFor
import com.supertaku.gamachan.plan.usualWay
import com.supertaku.gamachan.receipt.ReadPicture
import com.supertaku.gamachan.receipt.receiptCard
import com.supertaku.gamachan.settings.saveCushion
import com.supertaku.gamachan.settings.savePayday
import com.supertaku.gamachan.setup.parseCentavos
import com.supertaku.gamachan.ui.Problem
import com.supertaku.gamachan.ui.Sound
import com.supertaku.gamachan.ui.savedSound
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FORM = "form"
private const val PAGE = "page"
private const val TYPED = "typed"
private const val LINE_LIMIT = 1_000

/** Said over the tabs for a few seconds. [number] tells one from the next. */
sealed interface Snack {
    val number: Int

    /** Something was saved, skipped or removed, which [said] says, and Undo can take [changes] back. */
    data class Saved(
        val changes: List<Undoable>,
        override val number: Int,
        @StringRes val said: Int = R.string.saved,
        /** What was typed in one line and saved without being checked first, to be said back. */
        val logged: Logged? = null,
    ) : Snack

    /** Undo was refused, so nothing was undone. */
    data class NotUndone(val why: String, override val number: Int) : Snack
}

/** Something was saved, and [sound] says so. [number] tells one from the next. */
data class Done(val sound: Sound, val number: Int)

/** What Gama-chan has to say to the last save, on the day of it. [number] tells one from the next. */
data class Answer(val reaction: Reaction, val day: LocalDate, val number: Int)

/**
 * What the tabs show and the form that is open. It outlives a rotation, so a save that is under way
 * is still known afterwards and cannot be started again.
 */
class AppViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as GamachanApplication

    /** Null while the database is being read. */
    val book: StateFlow<Book?> = app.store.book.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var form by mutableStateOf<Form?>(saved[FORM])
        private set

    /** The page of an account that what is open was opened from, and goes back to. */
    var page by mutableStateOf<Form.AccountPage?>(saved[PAGE])
        private set

    /** Why the last save or delete was refused. */
    var message by mutableStateOf<String?>(null)
        private set

    /** The same without amounts, for over a locked phone. */
    var quietMessage by mutableStateOf<String?>(null)
        private set

    /** The field that refusal is about, where it is about one. */
    var problem by mutableStateOf<Problem?>(null)
        private set
    private var refusals = 0

    private fun refused(why: Throwable) {
        message = why.message.orEmpty()
        quietMessage = (why as? Refused)?.quietly ?: message
        val spot = (why as? Refused)?.spot ?: Spot.AMOUNT.takeIf { why.message == AMOUNT_IS_ZERO }
        problem = spot?.let { Problem(it, ++refusals) }
    }

    /** The same for what was typed in [typedIn]. Spending more than is safe is not refused but asks for the balance. */
    private fun refused(why: Throwable, typedIn: Form) {
        if (why is BalanceFirst) show(typedIn.askBalance(why.overspent)) else refused(why)
    }

    /** What is typed in the log bar. It stays until it is saved or thrown away. */
    var typed by mutableStateOf(saved[TYPED] ?: Typed())
        private set

    var snack by mutableStateOf<Snack?>(null)
        private set

    /** Waits here until Home shows it. Another save or Undo takes it away. */
    var answer by mutableStateOf<Answer?>(null)
        private set

    /** Set when what was just saved is answered on Home, so that Home is shown. */
    var showHome by mutableStateOf(false)
        private set

    /** The last save that worked, to be heard. */
    var done by mutableStateOf<Done?>(null)
        private set

    private var snacks = 0
    private var saves = 0
    private var answers = 0
    private var busy = false
    private var seenRestores = app.files.restores

    fun open(next: Form) = show(next)

    /**
     * For what was asked for in the widget's bar. A screen with nothing to lose is closed for it. A form is left
     * as it is, with whatever is in it, and the answer is no.
     */
    fun makeRoom(): Boolean {
        if (busy) return false
        when (form) {
            null -> Unit
            is Form.Settings, is Form.Statistics, is Form.Ahead, is Form.View, is Form.Categories, is Form.Record,
            is Form.AccountPage, is Form.Sounds, is Form.MascotId, is Form.Guide, is Form.MoneyMap,
            is Form.Paid, is Form.AlreadyPaid,
            -> leave()
            else -> return false
        }
        return true
    }

    /**
     * After a restore, the open form, what was typed, what Undo would take back and what he was about to say
     * all belong to records that are gone.
     */
    fun follow(restores: Int) {
        if (restores == seenRestores) return
        seenRestores = restores
        keep(Typed())
        app.preferences.toAsk = emptySet()
        forgetAnswer()
        snack = null
        leave()
    }

    // What came from a photo or from the widget is no part of what is typed in the log bar.
    private fun Form.Confirm.fromLogBar(): Boolean = !elsewhere && cards.none { it.photo != null }

    /** Closing the confirm card throws away what was typed: the screen has asked first. */
    fun close() {
        if (busy) return
        val open = form
        if (open is Form.Confirm && open.fromLogBar()) keep(Typed())
        show(open?.under)
    }

    fun type(text: String) {
        if (!busy) keep(typed.edit(text.take(LINE_LIMIT)))
    }

    /** Makes a highlighted word plain text, or has a plain one read again. */
    fun toggle(span: Span) {
        if (!busy) keep(typed.toggle(span))
    }

    private fun keep(next: Typed) {
        typed = next
        asking = null
        saved[TYPED] = next
    }

    /** What is missing from the line that was sent. It is asked where it was typed, and is over with the next letter. */
    var asking by mutableStateOf<Asking?>(null)
        private set

    /**
     * Saves what is in the log bar, or turns it into a confirm card when something about it has to be asked. With
     * [quiet], over a locked phone, the card brings up no goals and no fields.
     */
    fun read(today: LocalDate = LocalDate.now(), quiet: Boolean = false) {
        read(typed, today, quiet, elsewhere = false)
    }

    /** With [elsewhere] it was not typed in the log bar, which is left as it is. */
    private fun read(typed: Typed, today: LocalDate, quiet: Boolean, elsewhere: Boolean) {
        val book = book.value ?: return
        val budgets = book.plans.budgets.open(today)
        val goals = book.goalsToAdd()
        val result = readLog(typed.text, book.accounts, book.entries, today, typed.plain, budgets, goals)
        if (result.cards.isEmpty()) return
        asking = book.asking(readLines(typed.text, book.accounts, today, typed.plain, budgets, goals), result.cards)
        if (asking != null) return
        if (result.cards.areClear(book, today, quiet)) return saveTyped(result.cards, today, elsewhere)
        if (quiet) return show(Form.Confirm(result.cards))
        // The first card that needs more than a tap or two starts open.
        val incomplete = result.cards.indexOfFirst { it.needsFields(book.accounts) }
        show(Form.Confirm(result.cards.map { it.withGoals(book, today) }, incomplete.takeIf { it >= 0 }, elsewhere = elsewhere))
    }

    private fun saveTyped(cards: List<LogCard>, today: LocalDate, elsewhere: Boolean) {
        var logged: Logged? = null
        write(
            { changes: List<Change> ->
                if (!elsewhere) keep(Typed())
                offerUndo(changes, logged = logged)
            },
            // Why it was refused is said on the card, where it can be changed.
            refused = {
                val card = Form.Confirm(cards, elsewhere = elsewhere)
                show(card)
                refused(it, card)
            },
        ) { store -> Form.Confirm(cards).saveChecked(store, today).also { logged = store.snapshot().logged(it, today, usual = cards.singleOrNull()?.accountSuggested == true) } }
    }

    /**
     * The confirm card for what was read from a photo of a receipt, or boxes to type it in when nothing could be
     * read. Nothing is saved until Save.
     */
    fun openReceipt(read: ReadPicture, today: LocalDate = LocalDate.now()) {
        val book = book.value ?: return
        val receipt = read.receipt
        if (receipt == null) {
            show(Form.Typing())
            return
        }
        val card = receiptCard(receipt, book.accounts, book.entries, today)
        show(Form.Confirm(listOf(card), open = 0.takeIf { card.needsFields(book.accounts) }))
    }

    /** What was asked for in the widget's bar. Cards from there have not been asked about goals yet. */
    fun openAsked(asked: Form) {
        val book = book.value ?: return
        val today = LocalDate.now()
        show(if (asked is Form.Confirm) asked.copy(cards = asked.cards.map { it.withGoals(book, today) }) else asked)
    }

    /** Ties an entry from the widget to the bill or payday it paid. */
    fun tie(entryId: Long, confirms: Confirms) {
        app.preferences.toAsk -= entryId
        write({ change: Undoable -> offerUndo(listOf(change)) }) { store ->
            when (confirms) {
                is Confirms.Bill -> store.settleWith(entryId, confirms.plannedId, LocalDate.ofEpochDay(confirms.due))
                is Confirms.Pay -> store.confirmPaydayWith(entryId, LocalDate.ofEpochDay(confirms.scheduled))
            }
        }
    }

    /** It paid no bill. */
    fun notTied(entryId: Long) {
        app.preferences.toAsk -= entryId
    }

    /** Forgets the entries from the widget that no bill fits, so that they are not looked at again. */
    fun nothingToAsk(book: Book) {
        val newest = book.entries.maxOfOrNull { it.transaction.id } ?: 0
        app.preferences.toAsk = app.preferences.toAsk.filter { it > newest }.toSet()
    }

    /** The sheet that pays this date of a planned item, or of a card shown by itself. */
    fun openDue(due: Due) {
        val today = LocalDate.now()
        val day = due.date.toEpochDay()
        if (due.auto) {
            val book = book.value ?: return
            show(Form.Money(book.cardDraft(due, today), due = day))
        } else {
            // By its key, which is not the day itself for a payday that was moved.
            val bill = Confirms.Bill(due.item.id, due.key.toEpochDay())
            val book = book.value ?: return
            show(Form.Money(book.payingDraft(due, today), bill, day))
        }
    }

    /** The sheet for money set aside for the bill in the open sheet. */
    fun openBillMoney() {
        val due = openBill() ?: return
        show(Form.BillMoney(checkNotNull(book.value).billMoneyDraft(due)))
    }

    /** Keeps what the bill in the open sheet says, in place of the estimate. It is not paid yet. */
    fun saveBillAmount(amount: Long) {
        val bill = (form as? Form.Money)?.bill ?: return
        write({ change: Undoable -> offerUndo(listOf(change)) }) { it.setBillAmount(BillDue(bill.plannedId, bill.due), amount) }
    }

    /** Frees what is set aside for the bill in the open sheet. */
    fun freeBillMoney() {
        val bill = when (val open = form) {
            is Form.Money -> open.bill?.let { BillDue(it.plannedId, it.due) }
            is Form.BillMoney -> open.draft.bill
            else -> null
        } ?: return
        remove(R.string.taken_back) { it.freeBillMoney(bill) }
    }

    private fun openBill(): Due? {
        val bill = (form as? Form.Money)?.bill ?: return null
        val last = LocalDate.ofEpochDay(bill.due).plusDays(MOVED_DAYS)
        return book.value?.openDues(last)?.find { it.item.id == bill.plannedId && it.key.toEpochDay() == bill.due }
    }

    /** The bill in the open sheet was not paid after all, or the pay did not arrive. */
    fun notPaid() {
        val already = form as? Form.AlreadyPaid
        if (already != null) return remove(R.string.marked_not_paid) { it.makeDueAgain(already.bill) }
        val id = (form as? Form.Paid)?.entryId ?: return
        val pay = book.value?.settled()?.get(id) is Settled.Pay
        remove(if (pay) R.string.pay_taken_out else R.string.marked_not_paid) { it.delete(id) }
    }

    /** The sheet that pays all that is on this card or pay later account now. */
    fun payCard(cardId: Long) {
        val book = book.value ?: return
        val today = LocalDate.now()
        val due = book.nextCardDue(cardId, today)
        if (due != null) return openDue(due)
        val card = book.accounts.find { it.id == cardId } ?: return
        val owed = book.cardSum(card, today).let { if (it.due > 0) it.due else it.owed }
        show(Form.Money(book.cardPayment(cardId, owed, today)))
    }

    /** The sheet for one share of a goal: to set it aside once its payday has come, and to look at before. */
    fun openGoalDue(due: GoalDue) {
        val today = LocalDate.now()
        val book = book.value ?: return
        if (due.ready || due.date <= today) {
            show(Form.GoalMoney(book.goalMoneyDraft(due.goal, GoalWay.SET_ASIDE, today)))
        } else {
            show(Form.Record(Form.Record.Of.GOAL, due.goal.goal.id))
        }
    }

    fun openGoalMoney(goal: GoalState, way: GoalWay) {
        val book = book.value ?: return
        show(Form.GoalMoney(book.goalMoneyDraft(goal, way, LocalDate.now())))
    }

    /** The sheet for money lent to, borrowed from or paid back by someone already on a loan. */
    fun openLoanMoney(person: AccountRow, type: EntryType) {
        val book = book.value ?: return
        show(Form.Money(book.loanDraft(person, type, LocalDate.now())))
    }

    /** The sheet that records the money of this payday arriving. */
    fun openPayday(payday: Payday) {
        if (needsAccount()) return
        val draft = book.value?.payDraft(LocalDate.now()) ?: return
        openPayday(payday.scheduled, draft)
    }

    // Pay typed in the log bar opens the same sheet, once it is said to be that of a payday.
    private fun openPayday(scheduled: LocalDate, typed: EntryDraft) {
        val book = book.value ?: return
        val draft = if (typed.accountId == null) typed.copy(accountId = book.payAccount()) else typed
        val today = LocalDate.now()
        val pay = parseCentavos(draft.amount)?.takeIf { it > 0 } ?: book.expectedPay()
        val shares = book.payShares(pay, scheduled, today)
        val unused = book.unusedFor(draft, scheduled, shares.goals.centavos(), today, shares.bills.centavos()).orEmpty()
        if ((form as? Form.Confirm)?.fromLogBar() == true) keep(Typed())
        show(Form.Sweldo(scheduled.toEpochDay(), draft, shares.goals, shares.bills, unused = unused))
    }

    /** Marks an installment as paid off today, which puts all that is left in the next bill, and opens that bill. */
    fun payOff(entryId: Long, cardId: Long) {
        val today = LocalDate.now()
        write(
            next = { book: Book ->
                val due = book.nextCardDue(cardId, today)
                due?.takeIf { it.auto }?.let { Form.Money(book.cardDraft(it, today), due = it.date.toEpochDay()) }
            },
            sound = Sound.LOAN,
        ) { store ->
            val draft = checkNotNull(store.entry(entryId).toDraft()) { "An installment can be changed" }
            draft.copy(endedOn = today.toEpochDay()).save(store, today)
            store.snapshot()
        }
    }

    /** The form for a new planned item, or for changing the one with this id. */
    fun openPlanned(id: Long? = null, due: LocalDate? = null) {
        if (id == null && needsAccount()) return
        val book = book.value ?: return
        val today = LocalDate.now()
        val item = book.plans.planned.find { it.id == id }
        val draft = if (item == null) {
            book.newPlanned(due ?: today)
        } else {
            val next = book.openDues(today.plusDays(FAR_DAYS)).find { it.item.id == item.id }
            item.toPlannedDraft(next?.date)
        }
        show(Form.Planned(draft))
    }

    /** The form for a new installment, paid the usual way or [way], and then with what was typed so far. */
    fun openInstallment(way: PayWay? = null) {
        if (needsAccount()) return
        val book = book.value ?: return
        show(book.installmentForm(way ?: book.usualWay(), LocalDate.now(), form.takeIf { way != null }))
    }

    /** The form for planning a repayment to this person. */
    fun openRepayment(lenderId: Long) {
        val book = book.value ?: return
        val draft = newPlanned(book.accounts, LocalDate.now()).asKind(PlannedKind.REPAYMENT, book.accounts)
        show(Form.Planned(draft.copy(lenderId = lenderId)))
    }

    /** The boxes for counting cash. */
    fun openCount() {
        val book = book.value ?: return
        show(Form.Count(book.cashCount()))
    }

    /** The boxes for typing any balance again. */
    fun openBalances() {
        val book = book.value ?: return
        show(Form.Count(book.balanceRetype().copy(afterGap = false)))
    }

    /** The sheet for what is really in this account. */
    fun openFixBalance(accountId: Long) = show(Form.Count(CountDraft(listOf(CashCount(accountId))), only = true))

    /** The boxes for typing every balance again after days away. */
    fun openRetype() {
        val book = book.value ?: return
        show(Form.Count(book.balanceRetype()))
    }

    /** Leaves the days away as they are. */
    fun skipGap() {
        app.saving.launch { app.store.skipGap() }
    }

    /** Leaves counting cash for another week. */
    fun skipCount() {
        app.saving.launch { app.store.countAsked() }
    }

    fun homeShown() {
        showHome = false
    }

    /** Adding a date of irregular pay, or with [scheduled], moving that payday from [date]. */
    fun openPayDate(scheduled: LocalDate? = null, date: LocalDate = LocalDate.now()) =
        show(Form.PayDate(PayDateDraft(scheduled?.toEpochDay(), date.toEpochDay())))

    /** What was typed. Ignored during the moment a save takes, so it cannot be lost. */
    fun change(next: Form) {
        if (!busy) {
            val pay = (next as? Form.Confirm)?.cards?.singleOrNull()?.takeIf { it.confirms is Confirms.Pay }
            if (pay != null) return openPayday(LocalDate.ofEpochDay((pay.confirms as Confirms.Pay).scheduled), pay.draft)
            form = next
            saved[FORM] = next
            // Why the last save was refused may no longer be true.
            message = null
            problem = null
            asking = null
        }
    }

    fun save() {
        when (val open = form) {
            is Form.Entry -> write(::offerUndo, refused = { refused(it, open) }) { open.saveChecked(it) }
            is Form.Overspending -> write({ changes: List<Undoable> ->
                if ((open.under as? Form.Confirm)?.fromLogBar() == true) keep(Typed())
                offerUndo(changes)
            }) { open.save(it) }
            is Form.Count -> write({ changes: List<Undoable> -> if (open.only) fixed(changes) else counted(changes) }) {
                open.draft.save(it)
            }
            // Added for a form that needed one, it is picked there.
            is Form.Account -> write(
                next = { id: Long -> open.under?.let { it.copy(draft = it.draft.withAccount(id, app.store.accounts())) } },
            ) { open.details.save(it) }
            is Form.Typing -> read(open.boxes.joined(), LocalDate.now(), quiet = false, elsewhere = true)
            is Form.Confirm -> write(
                { changes: List<Change> ->
                    if (open.fromLogBar()) keep(Typed())
                    offerUndo(changes)
                },
                refused = { refused(it, open) },
            ) { open.saveChecked(it) }
            // Null means that date was already paid, so nothing was saved and there is nothing to undo.
            is Form.Money -> write({ changes: List<Change> -> if (changes.isNotEmpty()) offerUndo(changes) }) { store ->
                store.together {
                    val draft = open.draft
                    val bill = open.bill ?: return@together draft.save(store)
                    val change = store.confirmPlanned(
                        bill.plannedId,
                        LocalDate.ofEpochDay(bill.due),
                        LocalDate.ofEpochDay(draft.date),
                        draft.eventIn(store),
                        draft.note,
                    )
                    if (change == null) {
                        emptyList()
                    } else {
                        listOf(change) + store.lowerCorrections(listOfNotNull(draft.countedAlready(store.snapshot())))
                    }
                }
            }
            // Null here too: that payday was confirmed already.
            is Form.Sweldo -> write({ changes: List<Change> -> if (changes.isNotEmpty()) offerUndo(changes) }) { store ->
                store.together { savePay(store, open) }
            }
            is Form.Planned -> write {
                val row = open.draft.toRow()
                if (open.draft.closesFirst) it.savePlannedPaidAlready(row) else it.savePlanned(row)
            }
            is Form.PayDate -> write(next = { _: Unit -> open.under }) {
                val scheduled = open.draft.scheduled
                val date = LocalDate.ofEpochDay(open.draft.date)
                if (scheduled == null) it.addPayDate(date) else it.changePayday(LocalDate.ofEpochDay(scheduled), date)
            }
            is Form.Budget -> write({ change: Undoable -> offerUndo(listOf(change)) }) { open.draft.save(it) }
            is Form.Goal -> write { it.saveGoal(open.draft.toRow()) }
            is Form.GoalMoney -> write({ change: Undoable -> offerUndo(listOf(change)) }) { open.draft.save(it) }
            is Form.BillMoney -> write({ change: Undoable -> offerUndo(listOf(change)) }) { open.draft.save(it) }
            is Form.Person -> write { it.renamePerson(open.id, open.name) }
            is Form.PaySetting -> write(next = { _: Unit -> open.under }) { open.draft.savePayday(it) }
            is Form.Cushion -> write(next = { _: Unit -> open.under }) { saveCushion(open.amount, it) }
            is Form.Category -> write(next = { _: Unit -> open.under }) { open.draft.save(it) }
            is Form.OwnNaming -> write(next = { _: Unit -> open.under }) {
                if (open.name != open.start) it.rename(open.own, open.name)
            }
            is Form.Record, is Form.View, is Form.Statistics, is Form.Ahead, is Form.Settings, is Form.Categories,
            is Form.AccountPage, is Form.Sounds, is Form.MascotId, is Form.Guide, is Form.MoneyMap,
            is Form.Paid, is Form.AlreadyPaid, null,
            -> {}
        }
    }

    /** Passes over the bill, or the share of a goal, in the open sheet. No entry is made. */
    fun skip() {
        when (val open = form) {
            is Form.Money -> {
                val bill = open.bill ?: return
                remove(R.string.skipped) { it.skipPlanned(bill.plannedId, LocalDate.ofEpochDay(bill.due)) }
            }
            is Form.GoalMoney -> remove(R.string.skipped) { it.skipGoal(open.draft.goalId) }
            else -> Unit
        }
    }

    /** The bill in the open sheet was paid in advance or by someone else. No entry is made. */
    fun payAlready() {
        val bill = (form as? Form.Money)?.bill ?: return
        write({ done: Undoable? -> if (done != null) offerUndo(listOf(done), R.string.marked_already) }) {
            it.payAlready(bill.plannedId, LocalDate.ofEpochDay(bill.due))
        }
    }

    fun deletePlanned(id: Long) {
        if (form != null) remove { it.deletePlanned(id) }
    }

    /** Takes away the date of irregular pay in the open form. */
    fun removePayDate() {
        val scheduled = (form as? Form.PayDate)?.draft?.scheduled ?: return
        write(sound = null) { it.removePayDate(LocalDate.ofEpochDay(scheduled)) }
    }

    /** Puts the payday in the open form back on its usual date. */
    fun resetPayday() {
        val scheduled = (form as? Form.PayDate)?.draft?.scheduled ?: return
        write(sound = null) { it.changePayday(LocalDate.ofEpochDay(scheduled), null) }
    }

    /** Takes away the budget in the open form. */
    fun removeBudget() {
        val id = (form as? Form.Budget)?.draft?.id ?: return
        remove { it.removeBudget(id) }
    }

    /** Marks the goal finished, or opens it again. */
    fun finishGoal(id: Long, finished: Boolean) {
        if (form == null) return
        write(sound = Sound.GOAL.takeIf { finished }) { it.finishGoal(id, LocalDate.now().takeIf { finished }) }
    }

    fun deleteGoal() {
        val id = (form as? Form.Goal)?.draft?.id ?: return
        remove { it.deleteGoal(id) }
    }

    /** Stops offering the category in the open form, or offers it again. */
    fun hideCategory(hidden: Boolean) {
        val open = form as? Form.Category ?: return
        write(next = { _: Unit -> open.under }, sound = null) { it.hideCategory(open.draft.id, hidden) }
    }

    /** Deletes the category in the open form. Its entries and bills go [to] another one. */
    fun deleteCategory(to: MoveTo?) {
        val open = form as? Form.Category ?: return
        write(next = { _: Unit -> open.under }, sound = null) { it.deleteCategory(open.draft.id, to) }
    }

    /** Deletes the account in the open form, which nothing was recorded with. */
    fun deleteAccount() {
        val id = (form as? Form.Account)?.details?.id ?: return
        write({ _: Unit -> keepPage(null) }, sound = null) { it.deleteAccount(id) }
    }

    /** Closes the account in the open form. What is left in it goes to [toId]. */
    fun closeAccount(toId: Long?) {
        val id = (form as? Form.Account)?.details?.id ?: return
        write({ _: Unit -> keepPage(null) }, sound = null) { it.closeAccount(id, toId) }
    }

    fun reopenAccount(id: Long) {
        app.saving.launch { app.store.reopenAccount(id) }
    }

    fun delete(id: Long) {
        if (form != null) remove { it.delete(id) }
    }

    // With no difference there is nothing to take back, only something to answer.
    private fun counted(changes: List<Undoable>) {
        if (changes.any { it is Change }) offerUndo(changes) else react(changes)
        showHome = true
    }

    private fun fixed(changes: List<Undoable>) {
        if (changes.any { it is Change }) offerUndo(changes)
    }

    private fun offerUndo(changes: List<Undoable>, @StringRes said: Int = R.string.saved, logged: Logged? = null) {
        snack = Snack.Saved(changes, ++snacks, said, logged)
        react(changes)
    }

    // Takes something away and offers to put it back. Null is when there was nothing to take.
    private fun remove(@StringRes said: Int = R.string.removed, action: (Store) -> Undoable?) {
        write({ gone: Undoable? -> if (gone != null) offerUndo(listOf(gone), said) }, sound = null, action = action)
    }

    // What was saved is saved by now, whatever he makes of it.
    private fun react(changes: List<Undoable>) {
        val number = answers
        val today = LocalDate.now()
        viewModelScope.launch {
            val reaction = withContext(Dispatchers.IO) { app.store.snapshot().reaction(changes, today) }
            // Something newer may have happened meanwhile.
            if (reaction != null && number == answers) answer = Answer(reaction, today, number)
        }
    }

    private fun forgetAnswer() {
        answers++
        answer = null
    }

    /** He has said it. */
    fun answered(number: Int) {
        if (answer?.number == number) answer = null
    }

    /** Lets him follow the money: at most one step in size a day. */
    fun noticeMascot(book: Book, today: LocalDate) {
        if (book.remembered(today) != book.settings.mascot) app.saving.launch { app.store.updateMascot(today) }
    }

    fun muteJokes(muted: Boolean) {
        app.saving.launch { app.store.muteJokes(muted) }
    }

    /**
     * The first run is over, and the app is there with nothing in it yet. Home offers the steps for setting up until the
     * owner has enough of them. With [steps] they are opened at once.
     */
    fun finishSetup(steps: Boolean) {
        app.saving.launch {
            app.store.finishSetup(
                accounts = emptyList(),
                PaySchedule.DEFAULT,
                LocalDate.now(),
                step = 0,
                savings = SAVINGS,
            )
        }
        if (steps) show(Form.Guide(fromSettings = false))
    }

    /** Home does not offer the steps for setting up any more. */
    fun setupOver() {
        app.saving.launch { app.store.setSetupStep(null) }
    }

    /** Every record needs an account. Without one this opens the form for the first, says why, and is true. */
    fun needsAccount(): Boolean {
        val book = book.value ?: return false
        if (book.hasMoneyAccount()) return false
        show(Form.Account(AccountDetails()))
        message = app.getString(R.string.account_first)
        return true
    }

    fun hideAmounts(hidden: Boolean) {
        app.saving.launch { app.store.hideAmounts(hidden) }
    }

    /** Takes back what was just saved. */
    fun undo() {
        val offered = snack as? Snack.Saved ?: return
        // Gone at once, so a second tap does nothing.
        snack = null
        forgetAnswer()
        viewModelScope.launch {
            val refusal = app.saving.async {
                try {
                    app.store.takeBack(offered.changes)
                    null
                } catch (e: IllegalArgumentException) {
                    e.message.orEmpty()
                }
            }.await()
            if (refusal != null) snack = Snack.NotUndone(refusal, ++snacks)
        }
    }

    /** The few seconds are over. */
    fun dismiss(number: Int) {
        if (snack?.number == number) snack = null
    }

    private fun show(next: Form?) {
        val from = form
        val back = page
        if (from is Form.AccountPage) {
            keepPage(from.takeIf { next != null })
        } else if (next == null && back != null) {
            keepPage(null)
            put(back)
            return
        }
        put(next)
    }

    /** Closes everything that is open. */
    private fun leave() {
        keepPage(null)
        put(null)
    }

    private fun put(next: Form?) {
        form = next
        saved[FORM] = next
        message = null
        problem = null
        // An entry may be changed in a form, and Undo must only ever act on it as it was saved.
        if (next != null && next !is Form.AccountPage) snack = null
    }

    private fun keepPage(next: Form.AccountPage?) {
        page = next
        saved[PAGE] = next
    }

    // [busy] is set before anything is started, so a second tap does nothing. [next] is the form that
    // follows, if one does. A change to entries, bills or goals is heard as what it was, anything else as
    // [sound], which is null for what was heard already when its button was pressed.
    private fun <T> write(
        done: (T) -> Unit = {},
        next: (T) -> Form? = { null },
        sound: Sound? = Sound.SAVED,
        refused: (Throwable) -> Unit = ::refused,
        action: (Store) -> T,
    ) {
        if (busy) return
        busy = true
        message = null
        problem = null
        snack = null
        forgetAnswer()
        viewModelScope.launch {
            // Started in the app's scope: it must finish even if the screen is closed.
            val outcome = app.saving.async {
                try {
                    val result = action(app.store)
                    val changes = (result as? List<*> ?: listOf(result)).filterIsInstance<Undoable>()
                    val heard = if (sound == null || changes.isEmpty()) {
                        sound
                    } else {
                        app.store.snapshot().savedSound(changes, LocalDate.now())
                    }
                    Result.success(result to heard)
                } catch (e: IllegalArgumentException) {
                    Result.failure<Pair<T, Sound?>>(e)
                }
            }.await()
            busy = false
            outcome
                .onSuccess { (result, heard) ->
                    done(result)
                    if (heard != null) this@AppViewModel.done = Done(heard, ++saves)
                    show(next(result))
                }
                .onFailure(refused)
        }
    }
}
