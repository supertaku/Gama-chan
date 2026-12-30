package com.supertaku.gamachan

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Store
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
private const val LINE = "line"
private const val LINE_LIMIT = 1_000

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
    var line by mutableStateOf(saved[LINE] ?: "")
        private set

    /** The last text sent was all utang, so there was nothing to confirm. */
    var utangOnly by mutableStateOf(false)
        private set

    private var busy = false

    fun open(next: Form) = show(next)

    /** Closing the confirm card throws away what was typed: the screen has asked first. */
    fun close() {
        if (busy) return
        if (form is Form.Confirm) type("")
        show(null)
    }

    fun type(text: String) {
        if (busy) return
        line = text.take(LINE_LIMIT)
        saved[LINE] = line
        utangOnly = false
    }

    /** Turns the log bar into a confirm card. Nothing is saved yet. */
    fun read(today: LocalDate = LocalDate.now()) {
        val book = book.value ?: return
        val result = readLog(line, book.accounts, book.entries, today)
        if (result.cards.isEmpty()) {
            utangOnly = result.utang.isNotEmpty()
            return
        }
        // The first card with something missing starts open.
        val incomplete = result.cards.indexOfFirst { it.missing(book.accounts).isNotEmpty() }
        show(Form.Confirm(result.cards, result.utang, incomplete.takeIf { it >= 0 }))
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
            is Form.Entry -> write { open.draft.save(it) }
            is Form.Account -> write { open.details.save(it) }
            is Form.Confirm -> write(done = { type("") }) { open.cards.save(it) }
            is Form.View, null -> {}
        }
    }

    fun delete(id: Long) {
        if (form != null) write { it.delete(id) }
    }

    private fun show(next: Form?) {
        form = next
        saved[FORM] = next
        message = null
    }

    // [busy] is set before anything is started, so a second tap does nothing.
    private fun write(done: () -> Unit = {}, action: (Store) -> Unit) {
        if (busy) return
        busy = true
        message = null
        viewModelScope.launch {
            // Started in the app's scope: it must finish even if the screen is closed.
            val refusal = app.saving.async {
                try {
                    action(app.store)
                    null
                } catch (e: IllegalArgumentException) {
                    e.message.orEmpty()
                }
            }.await()
            busy = false
            if (refusal == null) {
                done()
                show(null)
            } else {
                message = refusal
            }
        }
    }
}
