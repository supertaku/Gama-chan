package com.supertaku.gamachan

import com.supertaku.gamachan.accounts.AccountDetails
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.log.LogCard
import com.supertaku.gamachan.plan.PayDateDraft
import com.supertaku.gamachan.plan.PlannedDraft
import com.supertaku.gamachan.plan.SplitDraft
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

    /** Paying one date of a planned item. [due] is as days since 1970-01-01. */
    data class Bill(val plannedId: Long, val due: Long, val draft: EntryDraft, val start: EntryDraft = draft) : Form

    /** Recording that the money of the payday on [scheduled] arrived. */
    data class Sweldo(val scheduled: Long, val draft: EntryDraft, val start: EntryDraft = draft) : Form

    /** Splitting the pay just recorded. [ids] are the entries saved with it, for Undo once this is done. */
    data class Split(val draft: SplitDraft, val ids: List<Long>, val start: SplitDraft = draft) : Form

    /** A new planned item, or one being changed. */
    data class Planned(val draft: PlannedDraft, val start: PlannedDraft = draft) : Form

    /** A date of irregular pay being added, or a payday being moved. */
    data class PayDate(val draft: PayDateDraft, val start: PayDateDraft = draft) : Form
}
