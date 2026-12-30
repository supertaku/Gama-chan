package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.data.Entry
import com.supertaku.gamachan.engine.Event
import com.supertaku.gamachan.entry.EntryType

// Worked out only from the entries saved on this phone, and a short list to start with.

private val FILLERS = setOf(
    "an", "and", "the", "for", "of", "on", "in", "to", "from", "with", "using", "via", "my",
    "sa", "ng", "ang", "mga", "si", "ni", "kay", "na", "at", "ko", "mo", "po", "yung",
)

/** Common words and shops, by the name of a starting category. */
private val STARTER: Map<String, String> = mapOf(
    "Food" to "food coffee kape breakfast lunch dinner merienda snack snacks meal rice ulam bread pandesal " +
        "milktea pizza burger jollibee mcdo mcdonalds chowking inasal kfc greenwich starbucks dunkin " +
        "andoks chooks carinderia grocery groceries palengke puregold savemore alfamart ministop 7eleven milk tea",
    "Transport" to "transport jeep jeepney tricycle trike bus mrt lrt uv taxi grab angkas joyride uber fare " +
        "pamasahe gas gasoline diesel shell petron caltex parking toll beep",
    "Bills" to "bill bills meralco kuryente electric electricity maynilad internet wifi pldt converge globe " +
        "smart dito load postpaid rent upa",
    "Home" to "gasul lpg sabon soap detergent furniture hardware",
    "Family" to "nanay tatay mama papa parents kapatid allowance baon padala",
    "Health" to "gamot medicine mercury watsons generika tgp doctor checkup dentist hospital clinic vitamins",
    "Shopping" to "shopee lazada tiktok shirt clothes damit shoes sapatos uniqlo penshoppe bench divisoria",
    "Fun" to "movie movies cinema sine netflix spotify game games steam karaoke videoke ktv inom beer concert",
    "Salary" to "salary sweldo suweldo sahod payroll",
).flatMap { (category, words) -> words.split(' ').map { it to category } }.toMap()

/** The words of a note that say what the item was. */
internal fun itemWords(note: String): Set<String> = splitWords(note)
    .map(::plainWord)
    .filter { word -> word.length > 1 && word !in FILLERS && !word.all { it.isDigit() } }
    .toSet()

/**
 * A saved entry as the guesses see it. [account] is the one paid from, or received into. [to] is where a
 * transfer went, or for a loan who it was with.
 */
private class Past(val words: Set<String>, val account: Long, val category: Long? = null, val to: Long? = null)

private fun Entry.past(type: EntryType): Past? {
    val words = itemWords(note)
    val event = transaction.event
    // A refund goes back to the category of what was bought, so the two teach each other.
    val expense = type == EntryType.EXPENSE || type == EntryType.REFUND
    return when {
        expense && event is Event.Expense -> Past(words, event.from.id, event.category.id)
        expense && event is Event.CardPurchase -> Past(words, event.card.id, event.category.id)
        expense && event is Event.InstallmentPurchase -> Past(words, event.card.id, event.category.id)
        expense && event is Event.Refund -> Past(words, event.to.id, event.category.id)
        type == EntryType.INCOME && event is Event.Income -> Past(words, event.to.id, event.category.id)
        type == EntryType.TRANSFER && event is Event.Transfer -> Past(words, event.from.id, to = event.to.id)
        type == EntryType.TRANSFER && event is Event.CardPayment -> Past(words, event.from.id, to = event.card.id)
        type == EntryType.BORROW && event is Event.Borrow -> Past(words, event.to.id, to = event.lender.id)
        type == EntryType.REPAY && event is Event.Repay -> Past(words, event.from.id, to = event.lender.id)
        type == EntryType.LEND && event is Event.Lend -> Past(words, event.from.id, to = event.borrower.id)
        type == EntryType.COLLECT && event is Event.Collect -> Past(words, event.to.id, to = event.borrower.id)
        type == EntryType.CARD_FOR && event is Event.CardPurchaseForSomeone ->
            Past(words, event.card.id, to = event.borrower.id)
        else -> null
    }
}

/** The one with the most, or null when there is none or two have as many. */
private fun <T> most(votes: List<T>): T? {
    val counts = votes.groupingBy { it }.eachCount()
    val top = counts.values.maxOrNull() ?: return null
    return counts.filterValues { it == top }.keys.singleOrNull()
}

/**
 * The category for a note: by the words of past notes, else by the starter list. Null to ask, which is
 * also when two categories fit as well as each other. [categories] are the ones that can be picked, and
 * [skip] the words of the note that the owner made plain text.
 */
fun guessCategory(
    type: EntryType,
    note: String,
    categories: List<AccountRow>,
    entries: List<Entry>,
    skip: Set<String> = emptySet(),
): Long? {
    val words = itemWords(note) - skip
    val ids = categories.map { it.id }.toSet()
    val votes = entries.mapNotNull { it.past(type) }.flatMap { past ->
        val category = past.category?.takeIf { it in ids } ?: return@flatMap emptyList()
        words.filter { it in past.words }.map { category }
    }
    if (votes.isNotEmpty()) return most(votes)

    val name = words.mapNotNull { STARTER[it] }.distinct().singleOrNull() ?: return null
    return categories.find { it.name.equals(name, ignoreCase = true) }?.id
}

/**
 * The account usually used for this item, among [choices]. Null to ask: with no past entry for it, or a
 * tie. It is never simply the last one used. The item is the words of the note; for a transfer it is
 * where the money goes and for a loan the person, both given as [toId]; with no words at all it is the
 * category.
 */
fun guessAccount(
    type: EntryType,
    note: String,
    categoryId: Long?,
    toId: Long?,
    choices: List<AccountRow>,
    entries: List<Entry>,
    skip: Set<String> = emptySet(),
): Long? {
    val words = itemWords(note) - skip
    val same = entries.mapNotNull { it.past(type) }
    val item = when {
        type == EntryType.TRANSFER || type.isLoan -> same.filter { toId != null && it.to == toId }
        words.isNotEmpty() -> same.filter { past -> words.any { it in past.words } }
        else -> same.filter { categoryId != null && it.category == categoryId }
    }
    val ids = choices.map { it.id }.toSet()
    return most(item.map { it.account }.filter { it in ids })
}
