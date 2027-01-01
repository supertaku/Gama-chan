package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.entry.EntryDraft
import com.supertaku.gamachan.entry.EntryType
import com.supertaku.gamachan.entry.toDraft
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
