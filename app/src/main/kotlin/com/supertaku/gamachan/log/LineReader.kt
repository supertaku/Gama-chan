package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.setup.parseCentavos
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

// Rules only: nothing here saves anything, and nothing here knows about screens.

/** What a line asks for. Utang is recognised so that it is never saved as spending. */
enum class Action { SPENT, INCOME, TRANSFER, PAID, UTANG }

/** The side of a transfer a word such as "from" or "sa" put an account on. */
enum class Side { FROM, TO }

data class NamedAccount(val account: AccountRow, val side: Side?)

/** A number that could be the amount, and the note there is if it is the one. */
data class Amount(val centavos: Long, val note: String)

data class ReadLine(
    val text: String,
    val action: Action?,
    /** Null when the line names no day. */
    val date: LocalDate?,
    /** More than one means the owner has to say which. */
    val amounts: List<Amount>,
    /** Cash, bank, e-wallet and cards named, in the order written. */
    val accounts: List<NamedAccount>,
    /** Expense and income categories named. Their words stay in the note. */
    val categories: List<AccountRow>,
    val note: String,
    /** The line said salary or sweldo, and is income. */
    val salary: Boolean,
)

/** One entry to a line, or separated by ";". */
fun readLines(text: String, accounts: List<AccountRow>, today: LocalDate): List<ReadLine> = text
    .split('\n', ';')
    .map { it.trim() }
    .filter { it.isNotEmpty() }
    .map { readLine(it, accounts, today) }

// Commas part two words, except inside a number such as 1,250.
private val BREAKS = Regex("""\s+|(?<!\d),|,(?!\d{3}(?!\d))""")

/** Small letters and digits only, so that "G-Cash," and "gcash" are the same word. */
internal fun plainWord(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

internal fun splitWords(text: String): List<String> = text.split(BREAKS).filter { it.isNotEmpty() }

private class Word(val raw: String) {
    val plain = plainWord(raw)

    /** Taken as an amount, date, action or account, so not part of the note. */
    var used = false
}

private val UTANG_WORDS = setOf(
    "lent", "lend", "pahiram", "nagpahiram", "pinahiram", "pautang", "nagpautang", "pinautang",
    "borrow", "borrowed", "umutang", "nangutang", "inutang", "hiram", "humiram", "hiniram", "nanghiram",
)

// Also what a card debt is called, so paying one by name is still a card payment.
private const val UTANG = "utang"
private val TRANSFER_WORDS =
    setOf("transfer", "transferred", "lipat", "nilipat", "ilipat", "naglipat", "maglipat", "nagtransfer")
private val RECEIVED_WORDS = setOf("received", "receive", "natanggap", "nareceive")
private val PAID_WORDS = setOf("paid", "bayad", "nagbayad", "binayad", "binayaran", "bayaran")
private val SPENT_WORDS = setOf("spent", "spend", "gumastos", "nagastos")
private val SALARY_WORDS = setOf("salary", "sweldo", "suweldo", "sahod")

private val FROM_WORDS = setOf("from", "galing", "mula")
private val TO_WORDS = setOf("to", "into", "sa", "papunta", "papuntang")

// Removed only when they sit right before an account.
private val ACCOUNT_WORDS = FROM_WORDS + TO_WORDS +
    setOf("using", "via", "gamit", "with", "on", "thru", "through", "ng", "my", "the", "yung", "ang")

private val DATE_WORDS = setOf("on", "last", "noong", "nung", "nong")
private val NOTE_EDGES = setOf("on", "for", "sa", "ng", "of", "at", "na")

private val WEEKDAYS = mapOf(
    "monday" to DayOfWeek.MONDAY, "lunes" to DayOfWeek.MONDAY,
    "tuesday" to DayOfWeek.TUESDAY, "martes" to DayOfWeek.TUESDAY,
    "wednesday" to DayOfWeek.WEDNESDAY, "miyerkules" to DayOfWeek.WEDNESDAY,
    "thursday" to DayOfWeek.THURSDAY, "huwebes" to DayOfWeek.THURSDAY,
    "friday" to DayOfWeek.FRIDAY, "biyernes" to DayOfWeek.FRIDAY,
    "saturday" to DayOfWeek.SATURDAY, "sabado" to DayOfWeek.SATURDAY,
    "sunday" to DayOfWeek.SUNDAY, "linggo" to DayOfWeek.SUNDAY,
)

private val MONTHS: Map<String, Int> = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
).flatMapIndexed { index, name -> listOf(name to index + 1, name.take(3) to index + 1) }.toMap() +
    ("sept" to 9)

private val DAY_OF_MONTH = Regex("""(\d{1,2})(?:st|nd|rd|th)?[.,!?)]*""")

private val AMOUNT = Regex("""(?:php|p|₱)?(\d[\d,]*(?:\.\d*)?|\.\d+)(k)?""", RegexOption.IGNORE_CASE)
private val CURRENCY = setOf("p", "php", "₱")
private val PESOS = setOf("peso", "pesos", "php")

fun readLine(text: String, accounts: List<AccountRow>, today: LocalDate): ReadLine {
    val words = splitWords(text).map(::Word)

    // Names first, so that a number in one is never an amount.
    val named = takeAccounts(words, accounts)
    val categories = accounts
        .filter { it.kind == AccountKind.EXPENSE || it.kind == AccountKind.INCOME }
        .filter { places(words, it.name).isNotEmpty() }
    val date = takeDate(words, today)
    val card = named.any { it.account.kind == AccountKind.CREDIT_CARD }
    val (action, salary) = takeAction(words, card)
    val (amounts, note) = takeAmounts(words)

    return ReadLine(text, action, date, amounts, named, categories, note, salary)
}

/** Where [name] is written among the words that are still free. */
private fun places(words: List<Word>, name: String): List<IntRange> {
    val wanted = splitWords(name).map(::plainWord).filter { it.isNotEmpty() }
    if (wanted.isEmpty()) return emptyList()
    return (0..words.size - wanted.size)
        .filter { start -> wanted.indices.all { !words[start + it].used && words[start + it].plain == wanted[it] } }
        .map { it until it + wanted.size }
}

// The longest name first, so that "MariBank Credit" is never read as "MariBank".
private fun takeAccounts(words: List<Word>, accounts: List<AccountRow>): List<NamedAccount> {
    val found = mutableListOf<Pair<IntRange, AccountRow>>()
    accounts
        .filter { it.kind.isMoney || it.kind == AccountKind.CREDIT_CARD }
        .sortedWith(
            compareByDescending<AccountRow> { splitWords(it.name).size }
                .thenByDescending { plainWord(it.name).length },
        )
        .forEach { account ->
            places(words, account.name).forEach { place ->
                // An earlier place of the same name may overlap this one.
                if (place.none { words[it].used }) {
                    place.forEach { words[it].used = true }
                    found += place to account
                }
            }
        }

    return found.sortedBy { it.first.first }.map { (place, account) ->
        var side: Side? = null
        var before = place.first - 1
        while (before >= 0 && !words[before].used && words[before].plain in ACCOUNT_WORDS) {
            // "galing sa" is from, so "from" wins over "sa".
            if (words[before].plain in FROM_WORDS) side = Side.FROM
            if (words[before].plain in TO_WORDS && side == null) side = Side.TO
            words[before].used = true
            before--
        }
        NamedAccount(account, side)
    }
}

/** The first day named. A weekday or a date such as "Sep 5" means the latest one, never the future. */
private fun takeDate(words: List<Word>, today: LocalDate): LocalDate? {
    for (index in words.indices) {
        val word = words[index]
        if (word.used) continue
        var length = 1
        val date = when (word.plain) {
            "today", "kanina" -> today
            "yesterday", "kahapon" -> today.minusDays(1)
            in WEEKDAYS -> today.with(TemporalAdjusters.previousOrSame(WEEKDAYS.getValue(word.plain)))
            in MONTHS -> {
                length = 2
                // Without a day after it, "may" is only the Tagalog word.
                val next = words.getOrNull(index + 1)?.takeIf { !it.used }
                val day = next?.let { DAY_OF_MONTH.matchEntire(it.raw) }?.groupValues?.get(1)?.toInt()
                day?.let { latest(MONTHS.getValue(word.plain), it, today) }
            }
            else -> null
        } ?: continue

        repeat(length) { words[index + it].used = true }
        val before = words.getOrNull(index - 1)
        if (before != null && !before.used && before.plain in DATE_WORDS) before.used = true
        return date
    }
    return null
}

// Goes back years for Feb 29. Null if the month never has that day.
private fun latest(month: Int, day: Int, today: LocalDate): LocalDate? = (today.year downTo today.year - 8)
    .filter { YearMonth.of(it, month).isValidDay(day) }
    .map { LocalDate.of(it, month, day) }
    .firstOrNull { it <= today }

/** The action, and whether it was a salary. Only the words of that action leave the note. */
private fun takeAction(words: List<Word>, card: Boolean): Pair<Action?, Boolean> {
    val free = words.filter { !it.used }
    fun any(set: Set<String>) = free.any { it.plain in set }
    fun take(set: Set<String>) = free.filter { it.plain in set }.forEach { it.used = true }

    return when {
        any(UTANG_WORDS) || any(setOf(UTANG)) && !(card && any(PAID_WORDS)) -> Action.UTANG to false
        any(TRANSFER_WORDS) -> Action.TRANSFER.also { take(TRANSFER_WORDS) } to false
        any(RECEIVED_WORDS) -> {
            val salary = any(SALARY_WORDS)
            take(RECEIVED_WORDS + SALARY_WORDS)
            Action.INCOME to salary
        }
        any(PAID_WORDS) -> Action.PAID.also { take(if (card) PAID_WORDS + UTANG else PAID_WORDS) } to false
        any(SPENT_WORDS) -> Action.SPENT.also { take(SPENT_WORDS) } to false
        any(SALARY_WORDS) -> Action.INCOME.also { take(SALARY_WORDS) } to true
        else -> null to false
    }
}

// "7-eleven", "1.5L" and "3pm" are words, not amounts.
private fun amountOf(raw: String): Long? {
    val typed = raw.trimStart('(', '"', '\'').trimEnd('.', ',', '!', '?', ':', ')', '"', '\'')
    val (number, thousands) = AMOUNT.matchEntire(typed)?.destructured ?: return null
    val centavos = parseCentavos(number) ?: return null
    return if (thousands.isEmpty()) centavos else centavos * 1_000
}

/** The possible amounts, and the note. With one amount it is not in the note; with several, all stay. */
private fun takeAmounts(words: List<Word>): Pair<List<Amount>, String> {
    val numbers = words.indices.mapNotNull { index ->
        val word = words[index]
        if (word.used) null else amountOf(word.raw)?.let { index to it }
    }

    // A number, with a "P" before it or "pesos" after it.
    fun whole(index: Int): List<Int> = listOfNotNull(
        (index - 1).takeIf { words.getOrNull(it)?.let { word -> !word.used && word.raw.lowercase() in CURRENCY } == true },
        index,
        (index + 1).takeIf { words.getOrNull(it)?.let { word -> !word.used && word.plain in PESOS } == true },
    )

    fun note(without: List<Int>): String = words
        .filterIndexed { index, word -> !word.used && index !in without }
        .dropWhile { it.plain.isEmpty() || it.plain in NOTE_EDGES }
        .dropLastWhile { it.plain.isEmpty() || it.plain in NOTE_EDGES }
        .joinToString(" ") { it.raw }
        .trimEnd('.', ',', ':')

    val amounts = numbers.map { (index, centavos) -> Amount(centavos, note(whole(index))) }
    return amounts to (amounts.singleOrNull()?.note ?: note(emptyList()))
}
