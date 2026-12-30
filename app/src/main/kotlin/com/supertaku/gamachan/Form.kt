package com.supertaku.gamachan

import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.entry.EntryDraft
import java.io.Serializable

/** What is open on top of the tabs. It is kept through a rotation, with what was typed. */
sealed interface Form : Serializable {
    data class Entry(val draft: EntryDraft) : Form

    /** An entry the form cannot change yet: it can be looked at and deleted. */
    data class View(val id: Long) : Form

    data class Account(val details: AccountDetails) : Form
}
