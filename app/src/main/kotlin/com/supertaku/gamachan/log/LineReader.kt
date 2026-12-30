package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.AccountRow
import com.supertaku.gamachan.engine.AccountKind
import com.supertaku.gamachan.setup.parseCentavos
import java.io.Serializable
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

// Rules only: nothing here saves anything, and nothing here knows about screens.

/** What a line asks for. Utang is recognised so that it is never saved as spending. */
enum class Action { SPENT, INCOME, TRANSFER, PAID, UTANG, REFUND, WITHDRAW, CASH_IN }

/** The side of a transfer a word such as "from" or "sa" put an account on. */
enum class Side { FROM, TO }

data class NamedAccount(val account: AccountRow, val side: Side?)

/** A number that could be the amount, and the note there is if it is the one. */
data class Amount(val centavos: Long, val note: String)

/** A run of the typed text, from [start] up to but not [end]. */
data class Span(val start: Int, val end: Int) : Serializable

/** What some words were understood as. */
enum class Meaning { AMOUNT, DATE, ACTION, ACCOUNT, CATEGORY }

/** Words that were understood, to be highlighted where they were typed. [category] is the one named. */
data class Mark(val span: Span, val meaning: Meaning, val category: AccountRow? = null)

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
    /** In the order written. No two overlap. */
    val marks: List<Mark>,
    /** The words the owner made plain text. They are in the note and mean nothing. */
    val plainWords: List<String>,
)

/** One entry to a line, or separated by ";". [plain] is where the owner made words plain text. */
fun readLines(
    text: String,
    accounts: List<AccountRow>,
    today: LocalDate,
    plain: List<Span> = emptyList(),
): List<ReadLine> = segments(text).map { (start, line) -> readLine(line, accounts, today, plain, start) }

private val PARTS = Regex("[^\n;]+")

/** The parts of what was typed that are one entry each, and where each starts. */
internal fun segments(text: String): List<Pair<Int, String>> = PARTS.findAll(text)
    .mapNotNull { part ->
        val line = part.value.trim()
        if (line.isEmpty()) null else part.range.first + part.value.indexOf(line) to line
    }
    .toList()

// Commas part two words, except inside a number such as 1,250.
private val BREAKS = Regex("""\s+|(?<!\d),|,(?!\d{3}(?!\d))""")

// The words of one entry, and where each is in it.
private fun placedWords(text: String): List<Pair<Span, String>> = buildList {
    var from = 0
    fun addUpTo(end: Int) {
        if (end > from) add(Span(from, end) to text.substring(from, end))
    }
    BREAKS.findAll(text).forEach { gap ->
        addUpTo(gap.range.first)
        from = gap.range.last + 1
    }
    addUpTo(text.length)
}

/** Where every word of the typed text is. */
internal fun wordSpans(text: String): List<Span> = segments(text).flatMap { (start, line) ->
    placedWords(line).map { (span, _) -> Span(start + span.start, start + span.end) }
}

/** Small letters and digits only, so that "G-Cash," and "gcash" are the same word. */
internal fun plainWord(text: String): String = text.lowercase().filter { it.isLetterOrDigit() }

internal fun splitWords(text: String): List<String> = placedWords(text).map { it.second }

private class Word(val raw: String, val span: Span, /** The owner made it plain text. */ val asText: Boolean) {
    val plain = plainWord(raw)

    /** Taken as an amount, date, action or account, so not part of the note. */
    var used = false

    /** Still to be read. */
    val free get() = !used && !asText
}

private fun mark(words: List<Word>, place: IntRange, meaning: Meaning, category: AccountRow? = null) =
    Mark(Span(words[place.first].span.start, words[place.last].span.end), meaning, category)

private val UTANG_WORDS = setOf(
    "lent", "lend", "pahiram", "nagpahiram", "pinahiram", "pautang", "nagpautang", "pinautang",
    "borrow", "borrowed", "umutang", "nangutang", "inutang", "hiram", "humiram", "hiniram", "nanghiram",
)

// Also what a card debt is called, so paying one by name is still a card payment.
private const val UTANG = "utang"
private val TRANSFER_WORDS =
    setOf("transfer", "transferred", "lipat", "nilipat", "ilipat", "naglipat", "maglipat", "nagtransfer")
// Not "withdrawal": a "withdrawal fee" is money spent.
private val WITHDRAW_WORDS = setOf("withdraw", "withdrew", "withdrawn", "nagwithdraw", "magwithdraw", "winithdraw")
private val REFUND_WORDS = setOf("refund", "refunded", "narefund", "nirefund", "irefund")
private val RECEIVED_WORDS = setOf("received", "receive", "natanggap", "nareceive")
private val PAID_WORDS = setOf("paid", "bayad", "nagbayad", "binayad", "binayaran", "bayaran")

// These mean something only beside a card: elsewhere "down payment" or "overtime pay" is just the item.
// A down payment is money spent even beside a card.
private val PAY_WORDS = setOf("pay", "payment")
private val FEE_WORDS = setOf("fee", "charge")
private val SPENT_WORDS = setOf("spent", "spend", "gastos", "gumastos", "nagastos", "ginastos")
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

private val AMOUNT = Regex("""(?:php|p|₱)?(\d[\d,]*(?:\.\d*)?|\.\d+)(k)?(?:php)?""", RegexOption.IGNORE_CASE)
private val CURRENCY = setOf("p", "php", "₱")
private val PESOS = setOf("peso", "pesos", "php")

/** [start] is where [text] begins in what was typed, which the marks and [plain] count from. */
fun readLine(
    text: String,
    accounts: List<AccountRow>,
    today: LocalDate,
    plain: List<Span> = emptyList(),
    start: Int = 0,
): ReadLine {
    val words = placedWords(text).map { (place, raw) ->
        val span = Span(start + place.start, start + place.end)
        Word(raw, span, asText = plain.any { it.start < span.end && span.start < it.end })
    }
    val marks = mutableListOf<Mark>()

    // "cash in" and "cash out" before the accounts, or their "cash" would be taken as the Cash account.
    val cashIn = takeCash(words, accounts, marks, way = "in")
    val cashOut = !cashIn && takeCash(words, accounts, marks, way = "out")
    // Names before amounts, so that a number in one is never an amount.
    val named = takeAccounts(words, accounts, marks)
    val categories = accounts
        .filter { it.kind == AccountKind.EXPENSE || it.kind == AccountKind.INCOME }
        .map { it to places(words, it.name) }
        .filter { it.second.isNotEmpty() }
    val date = takeDate(words, today, marks)
    val card = named.any { it.account.kind == AccountKind.CREDIT_CARD }
    val (action, salary) = takeAction(words, card, cashIn, cashOut, marks)
    val (amounts, note) = takeAmounts(words, marks)

    // Last, so that a word which is also the action, such as "salary", is marked once.
    categories.forEach { (category, places) ->
        places.forEach { place ->
            val found = mark(words, place, Meaning.CATEGORY, category)
            if (marks.none { it.span.start < found.span.end && found.span.start < it.span.end }) marks += found
        }
    }

    return ReadLine(
        text = text,
        action = action,
        date = date,
        amounts = amounts,
        accounts = named,
        categories = categories.map { it.first },
        note = note,
        salary = salary,
        marks = marks.sortedBy { it.span.start },
        plainWords = words.filter { it.asText }.map { it.raw },
    )
}

/** Where [name] is written among the words that are still free. */
private fun places(words: List<Word>, name: String): List<IntRange> {
    val wanted = splitWords(name).map(::plainWord).filter { it.isNotEmpty() }
    if (wanted.isEmpty()) return emptyList()
    return (0..words.size - wanted.size)
        .filter { start -> wanted.indices.all { words[start + it].free && words[start + it].plain == wanted[it] } }
        .map { it until it + wanted.size }
}

/**
 * "cash in" or "cash-in": money put into an e-wallet or bank. "cash out": money taken out of one. [way] is
 * "in" or "out". The two words also turn up in ordinary lines, so they count only at the start or with such
 * an account named, and never beside "paid", "withdraw" and the like. A "cash out fee" is money spent.
 */
private fun takeCash(words: List<Word>, accounts: List<AccountRow>, marks: MutableList<Mark>, way: String): Boolean {
    // "withdraw cash in BDO" takes money out.
    val others = PAID_WORDS + SPENT_WORDS + WITHDRAW_WORDS + REFUND_WORDS + RECEIVED_WORDS + SALARY_WORDS
    if (words.any { it.free && it.plain in others }) return false

    fun named() = accounts.any {
        (it.kind == AccountKind.BANK || it.kind == AccountKind.EWALLET) && places(words, it.name).isNotEmpty()
    }
    val one = words.indexOfFirst { it.free && it.plain == "cash$way" }
    val two = (0 until words.size - 1).firstOrNull {
        words[it].free && words[it].plain == "cash" && words[it + 1].free && words[it + 1].plain == way
    }
    val place = when {
        one >= 0 -> one..one
        two != null && (two == 0 || named()) -> two..two + 1
        else -> return false
    }
    // "cash out fee 15" is the fee itself.
    if (way == "out" && words.getOrNull(place.last + 1)?.plain in FEE_WORDS) return false
    place.forEach { words[it].used = true }
    marks += mark(words, place, Meaning.ACTION)
    return true
}

// The longest name first, so that "MariBank Credit" is never read as "MariBank".
private fun takeAccounts(
    words: List<Word>,
    accounts: List<AccountRow>,
    marks: MutableList<Mark>,
): List<NamedAccount> {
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
                if (place.all { words[it].free }) {
                    place.forEach { words[it].used = true }
                    marks += mark(words, place, Meaning.ACCOUNT)
                    found += place to account
                }
            }
        }

    return found.sortedBy { it.first.first }.map { (place, account) ->
        var side: Side? = null
        var before = place.first - 1
        while (before >= 0 && words[before].free && words[before].plain in ACCOUNT_WORDS) {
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
private fun takeDate(words: List<Word>, today: LocalDate, marks: MutableList<Mark>): LocalDate? {
    for (index in words.indices) {
        val word = words[index]
        if (!word.free) continue
        var length = 1
        val date = when (word.plain) {
            "today", "kanina" -> today
            "yesterday", "kahapon" -> today.minusDays(1)
            in WEEKDAYS -> today.with(TemporalAdjusters.previousOrSame(WEEKDAYS.getValue(word.plain)))
            in MONTHS -> {
                length = 2
                // Without a day after it, "may" is only the Tagalog word.
                val next = words.getOrNull(index + 1)?.takeIf { it.free }
                val day = next?.let { DAY_OF_MONTH.matchEntire(it.raw) }?.groupValues?.get(1)?.toInt()
                day?.let { latest(MONTHS.getValue(word.plain), it, today) }
            }
            else -> null
        } ?: continue

        repeat(length) { words[index + it].used = true }
        marks += mark(words, index until index + length, Meaning.DATE)
        val before = words.getOrNull(index - 1)
        if (before != null && before.free && before.plain in DATE_WORDS) before.used = true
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
private fun takeAction(
    words: List<Word>,
    card: Boolean,
    cashIn: Boolean,
    cashOut: Boolean,
    marks: MutableList<Mark>,
): Pair<Action?, Boolean> {
    fun any(set: Set<String>) = words.any { it.free && it.plain in set }
    fun highlight(set: Set<String>) = words.indices.filter { words[it].free && words[it].plain in set }
        .onEach { marks += mark(words, it..it, Meaning.ACTION) }
    fun take(set: Set<String>) = highlight(set).forEach { words[it].used = true }

    // "down payment", "down-payment" or "downpayment".
    val downPayment = words.indices.any { index ->
        val word = words[index]
        word.free && (
            word.plain == "downpayment" ||
                word.plain == "down" && words.getOrNull(index + 1)?.let { it.free && it.plain == "payment" } == true
            )
    }
    val paid = if (card && !downPayment) PAID_WORDS + PAY_WORDS else PAID_WORDS

    return when {
        any(UTANG_WORDS) || any(setOf(UTANG)) && !(card && any(paid)) -> {
            // They stay in the note.
            highlight(UTANG_WORDS + UTANG)
            Action.UTANG to false
        }
        cashIn -> Action.CASH_IN.also { take(TRANSFER_WORDS) } to false
        cashOut -> Action.WITHDRAW.also { take(TRANSFER_WORDS) } to false
        any(TRANSFER_WORDS) -> Action.TRANSFER.also { take(TRANSFER_WORDS) } to false
        any(WITHDRAW_WORDS) -> Action.WITHDRAW.also { take(WITHDRAW_WORDS) } to false
        any(REFUND_WORDS) -> Action.REFUND.also { take(REFUND_WORDS + RECEIVED_WORDS) } to false
        any(RECEIVED_WORDS) -> {
            val salary = any(SALARY_WORDS)
            take(RECEIVED_WORDS + SALARY_WORDS)
            Action.INCOME to salary
        }
        // Bought on the card, not paid to it.
        card && downPayment && any(paid) -> Action.SPENT.also { take(paid) } to false
        any(paid) -> Action.PAID.also { take(if (card) paid + UTANG else paid) } to false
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
private fun takeAmounts(words: List<Word>, marks: MutableList<Mark>): Pair<List<Amount>, String> {
    val numbers = words.indices.mapNotNull { index ->
        val word = words[index]
        if (!word.free) null else amountOf(word.raw)?.let { index to it }
    }

    // A number, with a "P" before it or "pesos" after it.
    fun whole(index: Int): IntRange {
        val before = words.getOrNull(index - 1)
        val after = words.getOrNull(index + 1)
        val first = if (before != null && before.free && before.raw.lowercase() in CURRENCY) index - 1 else index
        val last = if (after != null && after.free && after.plain in PESOS) index + 1 else index
        return first..last
    }

    // A word the owner made plain text is kept, even at an end of the note.
    fun Word.atEdge() = !asText && (plain.isEmpty() || plain in NOTE_EDGES)

    fun note(without: IntRange): String = words
        .filterIndexed { index, word -> !word.used && index !in without }
        .dropWhile { it.atEdge() }
        .dropLastWhile { it.atEdge() }
        .joinToString(" ") { it.raw }
        .trimEnd('.', ',', ':')

    val amounts = numbers.map { (index, centavos) ->
        val place = whole(index)
        marks += mark(words, place, Meaning.AMOUNT)
        Amount(centavos, note(place))
    }
    return amounts to (amounts.singleOrNull()?.note ?: note(IntRange.EMPTY))
}
