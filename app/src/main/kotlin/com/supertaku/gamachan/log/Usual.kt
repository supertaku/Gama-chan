package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.toDraft
import com.supertaku.gamachan.budgets.open
import com.supertaku.gamachan.data.Book
import com.supertaku.gamachan.data.isRandom
import com.supertaku.gamachan.goals.goalsToAdd
import com.supertaku.gamachan.setup.parseCentavos
import java.time.LocalDate

private const val DAYS = 60L
private const val TIMES = 3
private const val MOST = 4

/**
 * The entries logged most often lately, ready to be checked and saved again: the same note, amount, type and
 * accounts, at least three times in the last 60 days. Each is a new entry dated [today]. [addedTo] has the goal that
 * the money of an entry was added to, by the id of the entry.
 */
fun usualEntries(entries: List<Entry>, today: LocalDate, addedTo: Map<Long, Long> = emptyMap()): List<EntryDraft> {
    val window = today.minusDays(DAYS - 1).toEpochDay()..today.toEpochDay()
    return entries.mapNotNull { entry ->
        entry.toDraft()?.let { if (it.type == EntryType.INCOME) it.copy(goalId = addedTo[it.id]) else it }
    }
        // Only what the confirm card can show in full.
        .filter { it.type in EntryType.PICKED && !it.installment && it.date in window }
        // A transfer to somewhere else, or with another fee, is another entry.
        .groupBy { listOf(it.type, it.amount, it.accountId, it.toId, it.fee, it.note.trim().lowercase()) }
        .values
        .filter { it.size >= TIMES }
        .map { same -> same.sortedWith(compareByDescending<EntryDraft> { it.date }.thenByDescending { it.id }) }
        .sortedWith(
            compareByDescending<List<EntryDraft>> { it.size }
                .thenByDescending { it.first().date }
                .thenByDescending { it.first().id },
        )
        .take(MOST)
        .map { same ->
            // The category used most of those times, and of two used as often the later.
            val category = same.groupingBy { it.categoryId }.eachCount().maxByOrNull { it.value }?.key
            same.first().copy(id = null, date = today.toEpochDay(), categoryId = category)
        }
}

/** The line that says this entry, or null when a line cannot say all of it. */
fun Book.lineFor(draft: EntryDraft, today: LocalDate): String? {
    fun name(id: Long?) = accounts.find { it.id == id && !it.hidden }?.name
    val category = accounts.find { it.id == draft.categoryId }
    val budget = plans.budgets.find { it.id == draft.budgetId }?.name?.ifEmpty { null }
    val parts = when (draft.type) {
        EntryType.EXPENSE -> listOf("-", draft.amount, draft.note, budget ?: category?.name?.takeIf { !category.isRandom }, name(draft.accountId))
        EntryType.INCOME -> {
            val goal = plans.goals.find { it.id == draft.goalId }?.name
            val pay = "Salary".takeIf { draft.note.isBlank() && category?.isStarter("Salary") == true }
            listOf("+", draft.amount, pay ?: draft.note, goal, name(draft.accountId))
        }
        EntryType.TRANSFER -> listOf("Transfer", draft.amount, name(draft.accountId), name(draft.toId))
        else -> return null
    }
    val line = parts.mapNotNull { it?.trim()?.ifEmpty { null } }.joinToString(" ") + " "
    // Read again it has to be the same: a note can have the name of an account in it, or a transfer a fee.
    val read = readLog(line, accounts, entries, today, budgets = plans.budgets.open(today), goals = goalsToAdd()).cards.singleOrNull()?.draft
    val same = read != null && parseCentavos(read.amount) == parseCentavos(draft.amount) && read.type == draft.type &&
        read.accountId == draft.accountId && read.toId == draft.toId && read.goalId == draft.goalId &&
        read.fee.isBlank() == draft.fee.isBlank() && read.note.equals(draft.note.trim(), ignoreCase = true)
    return line.takeIf { same }
}
