package com.supertaku.gamachan

import com.supertaku.gamachan.log.needsFields
import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.count.balanceRetype
import com.supertaku.gamachan.count.cashCount
import com.supertaku.gamachan.count.save
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.data.Undoable
import com.supertaku.gamachan.data.lowered
import com.supertaku.gamachan.entry.countedAlready
import com.supertaku.gamachan.engine.Payday
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.Span
import com.supertaku.gamachan.log.Typed
import com.supertaku.gamachan.log.missing
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import com.supertaku.gamachan.mascot.Reaction
import com.supertaku.gamachan.mascot.reaction
import com.supertaku.gamachan.mascot.remembered
import com.supertaku.gamachan.plan.Confirms
import com.supertaku.gamachan.plan.Due
import com.supertaku.gamachan.plan.FAR_DAYS
import com.supertaku.gamachan.plan.PayDateDraft
import com.supertaku.gamachan.plan.PlannedKind
import com.supertaku.gamachan.plan.cardDraft
import com.supertaku.gamachan.plan.newPlanned
import com.supertaku.gamachan.plan.openDues
import com.supertaku.gamachan.plan.payDraft
import com.supertaku.gamachan.plan.payingDraft
import com.supertaku.gamachan.plan.startSplit
import com.supertaku.gamachan.plan.toPlannedDraft
import com.supertaku.gamachan.receipt.ReadPicture
import com.supertaku.gamachan.receipt.receiptCard
import com.supertaku.gamachan.settings.saveCushion
import com.supertaku.gamachan.settings.savePayday
import com.supertaku.gamachan.setup.parseCentavos
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val FORM = "form"
private const val TYPED = "typed"
private const val LINE_LIMIT = 1_000

/** What a confirm card saved, and the split to ask about if a payday was among it. */
private data class Confirmed(val changes: List<Change>, val split: Form.Split?)

// Reads the database, so it is called off the main thread.
private fun Store.splitAfter(pay: Change, draft: EntryDraft, changes: List<Change>): Form.Split {
    val amount = parseCentavos(draft.amount) ?: 0L
    return Form.Split(
        draft = snapshot().startSplit(pay.id, amount, LocalDate.now()),
        // The new entries, and apart from them the corrections lowered for them.
        ids = changes.filter { it.before == null }.map { it.id },
        lowered = changes.mapNotNull { it.lowered() },
    )
}

// What Undo takes back once the split is done with.
private fun Form.Split.saved(): List<Change> = ids.map { Change(it) } + lowered.map { it.toChange() }

/** Said over the tabs for a few seconds. [number] tells one from the next. */
sealed interface Snack {
    val number: Int

    /** Something was saved, and Undo can take [changes] back. */
    data class Saved(val changes: List<Undoable>, override val number: Int) : Snack

    /** Undo was refused, so nothing was undone. */
    data class NotUndone(val why: String, override val number: Int) : Snack
}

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

    /** Why the last save or delete was refused. */
    var message by mutableStateOf<String?>(null)
        private set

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

    private var snacks = 0
    private var answers = 0
    private var busy = false
    private var seenRestores = app.files.restores

    fun open(next: Form) = show(next)

    /**
     * For the widget, which wants the log bar. A screen with nothing to lose is closed for it. A form is left
     * as it is, with whatever is in it, and the answer is no.
     */
    fun showLogBar(): Boolean {
        if (busy) return false
        when (form) {
            null -> Unit
            is Form.Settings, is Form.Statistics, is Form.Ahead, is Form.View, is Form.Categories -> show(null)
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
        forgetAnswer()
        snack = null
        show(null)
    }

    // A card read from a photo came from no typing, so what is in the log bar is not part of it.
    private fun Form.Confirm.fromPhoto(): Boolean = cards.any { it.photo != null }

    /** Closing the confirm card throws away what was typed: the screen has asked first. */
    fun close() {
        if (busy) return
        val open = form
        if (open is Form.Confirm && !open.fromPhoto()) keep(Typed())
        show(open?.under)
        // The pay was saved before the split was asked about, so it can still be taken back.
        if (open is Form.Split) offerUndo(open.saved())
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
        saved[TYPED] = next
    }

    /** Turns the log bar into a confirm card. Nothing is saved yet. */
    fun read(today: LocalDate = LocalDate.now()) {
        val book = book.value ?: return
        val result = readLog(typed.text, book.accounts, book.entries, today, typed.plain)
        if (result.cards.isEmpty()) return
        // The first card that needs more than a tap or two starts open.
        val incomplete = result.cards.indexOfFirst { it.needsFields(book.accounts) }
        show(Form.Confirm(result.cards, incomplete.takeIf { it >= 0 }))
    }

    /**
     * The confirm card for what was read from a photo of a receipt, or the empty form when nothing could be
     * read. Nothing is saved until Save.
     */
    fun openReceipt(read: ReadPicture, today: LocalDate = LocalDate.now()) {
        val book = book.value ?: return
        val receipt = read.receipt
        if (receipt == null) {
            show(Form.Entry(EntryDraft(date = today.toEpochDay()), photoFailed = true))
            return
        }
        val card = receiptCard(receipt, book.accounts, book.entries, today)
        show(Form.Confirm(listOf(card), open = 0.takeIf { card.needsFields(book.accounts) }))
    }

    /** The confirm card for a usual entry. Nothing is saved without it. */
    fun openUsual(draft: EntryDraft) {
        val cards = listOf(LogCard(draft))
        show(Form.Confirm(cards, start = cards))
    }

    /** The form that pays this date of a planned item, or the card payment for a card shown by itself. */
    fun openDue(due: Due) {
        val today = LocalDate.now()
        if (due.auto) {
            val book = book.value ?: return
            show(Form.Entry(book.cardDraft(due, today)))
        } else {
            show(Form.Bill(due.item.id, due.date.toEpochDay(), payingDraft(due.item, today)))
        }
    }

    /** The form that records the money of this payday arriving. */
    fun openPayday(payday: Payday) {
        val book = book.value ?: return
        show(Form.Sweldo(payday.scheduled.toEpochDay(), book.payDraft(LocalDate.now())))
    }

    /** The form for a new planned item, or for changing the one with this id. */
    fun openPlanned(id: Long? = null) {
        val book = book.value ?: return
        val today = LocalDate.now()
        val item = book.plans.planned.find { it.id == id }
        val draft = if (item == null) {
            newPlanned(book.accounts, today)
        } else {
            val next = book.openDues(today.plusDays(FAR_DAYS)).find { it.item.id == item.id }
            item.toPlannedDraft(next?.date)
        }
        show(Form.Planned(draft))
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
            form = next
            saved[FORM] = next
            // Why the last save was refused may no longer be true.
            message = null
        }
    }

    fun save() {
        when (val open = form) {
            is Form.Entry -> write(::offerUndo) {
                // A bill picked for it is marked paid with it, as on the card that checks a typed one.
                if (open.confirms == null) open.draft.save(it) else listOf(LogCard(open.draft, confirms = open.confirms)).save(it)
            }
            is Form.Count -> write(::counted) { open.draft.save(it) }
            // An account cannot be removed, so there is nothing to offer.
            is Form.Account -> write { open.details.save(it) }
            is Form.Confirm -> write(
                done = { confirmed: Confirmed ->
                    if (!open.fromPhoto()) keep(Typed())
                    // With a split to follow, Undo waits until that is done.
                    if (confirmed.split == null) offerUndo(confirmed.changes)
                },
                next = { it.split },
            ) { store ->
                val changes = open.cards.save(store)
                val pay = open.cards.indexOfFirst { it.confirms is Confirms.Pay }
                val split = if (pay < 0) {
                    null
                } else {
                    store.splitAfter(changes[pay], open.cards[pay].draft, changes)
                }
                Confirmed(changes, split)
            }
            // Null means that date was already paid, so nothing was saved and there is nothing to undo.
            is Form.Bill -> write({ changes: List<Change> -> if (changes.isNotEmpty()) offerUndo(changes) }) { store ->
                store.together {
                    val draft = open.draft
                    val change = store.confirmPlanned(
                        open.plannedId,
                        LocalDate.ofEpochDay(open.due),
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
            is Form.Sweldo -> write(next = { split: Form.Split? -> split }) { store ->
                val draft = open.draft
                val change = store.confirmPayday(
                    LocalDate.ofEpochDay(open.scheduled),
                    LocalDate.ofEpochDay(draft.date),
                    draft.toEvent(store.accounts()),
                    draft.note,
                )
                change?.let { store.splitAfter(it, draft, listOf(it)) }
            }
            is Form.Split -> write({ _: Unit -> offerUndo(open.saved()) }) {
                open.draft.save(it)
            }
            is Form.Planned -> write { it.savePlanned(open.draft.toRow()) }
            is Form.PayDate -> write {
                val scheduled = open.draft.scheduled
                val date = LocalDate.ofEpochDay(open.draft.date)
                if (scheduled == null) it.addPayDate(date) else it.changePayday(LocalDate.ofEpochDay(scheduled), date)
            }
            is Form.Budget -> write({ change: Undoable -> offerUndo(listOf(change)) }) { open.draft.save(it) }
            is Form.Goal -> write { it.saveGoal(open.draft.toRow()) }
            is Form.GoalMoney -> write({ change: Undoable -> offerUndo(listOf(change)) }) { open.draft.save(it) }
            is Form.Person -> write { it.renamePerson(open.id, open.name) }
            is Form.PaySetting -> write(next = { _: Unit -> open.under }) { open.draft.savePayday(it) }
            is Form.Cushion -> write(next = { _: Unit -> open.under }) { saveCushion(open.amount, it) }
            is Form.Category -> write(next = { _: Unit -> open.under }) { open.draft.save(it) }
            is Form.View, is Form.Statistics, is Form.Ahead, is Form.Settings, is Form.Categories, null -> {}
        }
    }

    /** Passes over the due date in the open form, saving no entry. */
    fun skipBill() {
        val open = form as? Form.Bill ?: return
        write { it.skipPlanned(open.plannedId, LocalDate.ofEpochDay(open.due)) }
    }

    fun deletePlanned(id: Long) {
        if (form != null) write { it.deletePlanned(id) }
    }

    /** Takes away the date of irregular pay in the open form. */
    fun removePayDate() {
        val scheduled = (form as? Form.PayDate)?.draft?.scheduled ?: return
        write { it.removePayDate(LocalDate.ofEpochDay(scheduled)) }
    }

    /** Puts the payday in the open form back on its usual date. */
    fun resetPayday() {
        val scheduled = (form as? Form.PayDate)?.draft?.scheduled ?: return
        write { it.changePayday(LocalDate.ofEpochDay(scheduled), null) }
    }

    /** Takes away the budget in the open form. */
    fun removeBudget() {
        val category = (form as? Form.Budget)?.draft?.categoryId ?: return
        write({ change: Undoable -> offerUndo(listOf(change)) }) { it.removeBudget(category) }
    }

    /** Marks the goal in the open form finished, or opens it again. */
    fun finishGoal(finished: Boolean) {
        val id = (form as? Form.Goal)?.draft?.id ?: return
        write { it.finishGoal(id, LocalDate.now().takeIf { finished }) }
    }

    fun deleteGoal() {
        val id = (form as? Form.Goal)?.draft?.id ?: return
        write { it.deleteGoal(id) }
    }

    /** Stops offering the category in the open form, or offers it again. */
    fun hideCategory(hidden: Boolean) {
        val open = form as? Form.Category ?: return
        write(next = { _: Unit -> open.under }) { it.hideCategory(open.draft.id, hidden) }
    }

    fun delete(id: Long) {
        if (form != null) write { it.delete(id) }
    }

    // With no difference there is nothing to take back, only something to answer.
    private fun counted(changes: List<Undoable>) {
        if (changes.any { it is Change }) offerUndo(changes) else react(changes)
        showHome = true
    }

    private fun offerUndo(changes: List<Undoable>) {
        snack = Snack.Saved(changes, ++snacks)
        react(changes)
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
        form = next
        saved[FORM] = next
        message = null
        // An entry may be changed in a form, and Undo must only ever act on it as it was saved.
        if (next != null) snack = null
    }

    // [busy] is set before anything is started, so a second tap does nothing. [next] is the form that
    // follows, if one does.
    private fun <T> write(done: (T) -> Unit = {}, next: (T) -> Form? = { null }, action: (Store) -> T) {
        if (busy) return
        busy = true
        message = null
        snack = null
        forgetAnswer()
        viewModelScope.launch {
            // Started in the app's scope: it must finish even if the screen is closed.
            val outcome = app.saving.async {
                try {
                    Result.success(action(app.store))
                } catch (e: IllegalArgumentException) {
                    Result.failure<T>(e)
                }
            }.await()
            busy = false
            outcome
                .onSuccess {
                    done(it)
                    show(next(it))
                }
                .onFailure { message = it.message.orEmpty() }
        }
    }
}
