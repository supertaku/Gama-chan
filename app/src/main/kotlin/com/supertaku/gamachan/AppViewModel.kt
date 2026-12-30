package com.supertaku.gamachan

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Change
import com.supertaku.gamachan.data.Store
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.log.Span
import com.supertaku.gamachan.log.Typed
import com.supertaku.gamachan.log.missing
import com.supertaku.gamachan.log.readLog
import com.supertaku.gamachan.log.save
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val FORM = "form"
private const val TYPED = "typed"
private const val LINE_LIMIT = 1_000

/** Said over the tabs for a few seconds. [number] tells one from the next. */
sealed interface Snack {
    val number: Int

    /** Entries were saved, and Undo can take [changes] back. */
    data class Saved(val changes: List<Change>, override val number: Int) : Snack

    /** Undo was refused, so nothing was undone. */
    data class NotUndone(val why: String, override val number: Int) : Snack
}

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

    /** Why something is left in the bar after sending it, as a string to show. */
    var notice by mutableStateOf<Int?>(null)
        private set

    var snack by mutableStateOf<Snack?>(null)
        private set

    private var snacks = 0
    private var busy = false

    fun open(next: Form) = show(next)

    /** Closing the confirm card throws away what was typed: the screen has asked first. */
    fun close() {
        if (busy) return
        if (form is Form.Confirm) keep(Typed())
        show(null)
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
        notice = null
    }

    /** Turns the log bar into a confirm card. Nothing is saved yet. */
    fun read(today: LocalDate = LocalDate.now()) {
        val book = book.value ?: return
        val result = readLog(typed.text, book.accounts, book.entries, today, typed.plain)
        if (result.cards.isEmpty()) {
            notice = R.string.log_utang.takeIf { result.utang.isNotEmpty() }
            return
        }
        // The first card with something missing starts open.
        val incomplete = result.cards.indexOfFirst { it.missing(book.accounts).isNotEmpty() }
        show(Form.Confirm(result.cards, result.utang, incomplete.takeIf { it >= 0 }))
    }

    /** The confirm card for a usual entry. Nothing is saved without it. */
    fun openUsual(draft: EntryDraft) {
        val cards = listOf(LogCard(draft))
        show(Form.Confirm(cards, start = cards))
    }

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
            is Form.Entry -> write(::offerUndo) { listOf(open.draft.save(it)) }
            // An account cannot be removed, so there is nothing to offer.
            is Form.Account -> write { open.details.save(it) }
            is Form.Confirm -> write(
                done = { changes: List<Change> ->
                    keepUtang(open)
                    offerUndo(changes)
                },
            ) { open.cards.save(it) }
            is Form.View, null -> {}
        }
    }

    // Utang cannot be saved yet, so those lines wait in the bar.
    private fun keepUtang(confirmed: Form.Confirm) {
        val accounts = book.value?.accounts.orEmpty()
        keep(if (confirmed.utang.isEmpty()) Typed() else typed.utangLines(accounts, LocalDate.now()))
        notice = R.string.log_utang_left.takeIf { typed.text.isNotEmpty() }
    }

    fun delete(id: Long) {
        if (form != null) write { it.delete(id) }
    }

    private fun offerUndo(changes: List<Change>) {
        snack = Snack.Saved(changes, ++snacks)
    }

    /** Takes back what was just saved. */
    fun undo() {
        val offered = snack as? Snack.Saved ?: return
        // Gone at once, so a second tap does nothing.
        snack = null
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

    // [busy] is set before anything is started, so a second tap does nothing.
    private fun <T> write(done: (T) -> Unit = {}, action: (Store) -> T) {
        if (busy) return
        busy = true
        message = null
        snack = null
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
                    show(null)
                }
                .onFailure { message = it.message.orEmpty() }
        }
    }
}
