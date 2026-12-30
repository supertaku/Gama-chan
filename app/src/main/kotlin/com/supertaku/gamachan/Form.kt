package com.supertaku.gamachan

import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.log.LogCard
import java.io.Serializable

/** What is open on top of the tabs. It is kept through a rotation, with what was typed. */
sealed interface Form : Serializable {
    /** [start] is the form as it was opened, so that closing knows whether anything was changed. */
    data class Entry(val draft: EntryDraft, val start: EntryDraft = draft) : Form

    /**
     * The confirm card for what was typed in the log bar, or for a usual entry. [utang] holds the lines that
     * will not be saved, [open] is the card whose fields are showing, and [start] the cards as they were
     * opened when nothing was typed for them.
     */
    data class Confirm(
        val cards: List<LogCard>,
        val utang: List<String> = emptyList(),
        val open: Int? = null,
        val start: List<LogCard> = emptyList(),
    ) : Form

    /** An entry the form cannot change yet: it can be looked at and deleted. */
    data class View(val id: Long) : Form

    data class Account(val details: AccountDetails) : Form
}
