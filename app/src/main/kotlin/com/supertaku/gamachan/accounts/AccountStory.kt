package com.supertaku.gamachan.accounts

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.history.named
import java.time.LocalDate

// Plain rules for the page of an account: nothing here saves anything.

/** What an entry changed in this account, below zero for what went out. */
fun Entry.changeIn(account: AccountRow): Long =
    transaction.postings.filter { it.account.id == account.id }.sumOf { it.amount }

/** What was recorded with an account on [date], the latest first. What it started with is not one of them. */
fun Book.entriesOf(account: AccountRow, date: LocalDate): List<Entry> = done
    .filter { entry -> entry.transaction.date == date && entry.transaction.event.named().any { it.id == account.id } }
    .sortedByDescending { it.transaction.id }
