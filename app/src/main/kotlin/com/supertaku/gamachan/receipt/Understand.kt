package com.supertaku.gamachan.receipt

import com.supertaku.gamachan.setup.parseCentavos
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.min

// Rules only: what a receipt or a payment screenshot says, worked out from its lines and where they are.
// Nothing here saves anything. An amount or a date that is not certain is left for the owner.

/** What could be made of a picture. */
data class Receipt(
    /** In centavos. One when it is plain, several when the owner has to say which, none when there is no telling. */
    val amounts: List<Long> = emptyList(),
    /** One when it is plain, two when the written date could be either, none when none was found. */
    val dates: List<LocalDate> = emptyList(),
    /** The shop, or who was paid. Empty when it could not be told. */
    val store: String = "",
    /** The fee of a payment or transfer, already counted in the amount. Zero when there is none or it is unclear. */
    val fee: Long = 0,
    /** "gcash" or "maya" when the picture is that wallet's own screen. */
    val wallet: String? = null,
)

private const val MOST_CHOICES = 3
private const val NOTE_LIMIT = 100

/** Null when the picture holds nothing that looks like a receipt or a payment. */
fun understand(lines: List<PrintedText>, today: LocalDate): Receipt? {
    val rows = rows(lines).map(::Row)
    if (rows.isEmpty()) return null
    val dates = dates(rows, today)

    if (isScreenshot(rows)) {
        val paid = paid(rows)
        return Receipt(paid.amounts, dates, recipient(rows), paid.fee, wallet(rows))
    }
    val amounts = totals(rows)
    val anyMoney = rows.any { row -> row.tier != null || row.money.any { it.looksLikeMoney } }
    if (amounts.isEmpty() && !anyMoney) return null
    return Receipt(amounts, dates, storeName(rows))
}

// ---- Rows ------------------------------------------------------------------------------------------------------

/**
 * The text row by row, from the top, each from left to right. A label and its amount are often found as two
 * pieces far apart, and a photo held askew drops one end of a row below the start of the next.
 */
internal fun rows(lines: List<PrintedText>): List<String> {
    val kept = lines.filter { it.text.isNotBlank() }
    // The tilt of the paper, taken from the lines long enough to show it.
    val slopes = kept.filter { it.width > 4 * it.height }.map { it.slope }.sorted()
    val slope = if (slopes.isEmpty()) 0f else slopes[slopes.size / 2]

    class Placed(val line: PrintedText) {
        val y = line.y - slope * line.x
    }

    val rows = mutableListOf<MutableList<Placed>>()
    for (piece in kept.map(::Placed).sortedBy { it.y }) {
        val row = rows.lastOrNull()
        val same = row != null &&
            abs(piece.y - row.map { it.y }.average()) < 0.6 * min(piece.line.height, row.minOf { it.line.height })
        if (same) row?.add(piece) else rows += mutableListOf(piece)
    }
    return rows.map { row -> row.sortedBy { it.line.x }.joinToString(" ") { it.line.text.trim() } }
}

// ---- Amounts on a row ------------------------------------------------------------------------------------------

private class Money(
    val centavos: Long,
    /** It has cents, a peso sign or a thousands comma, so it is not a count or a number of something. */
    val looksLikeMoney: Boolean,
    val negative: Boolean,
)

// "1,250. 00" and "1250 .00" are one number.
private val SPLIT_CENTS = Regex("""(\d) ?\. ?(\d{2})(?![\d.])""")
private val BETWEEN_WORDS = Regex("""[\s:=]+""")
private val SIGN = Regex("""^[(\-−]?((?:[Pp][Hh][Pp]|[₱£]|P(?=\d))?)[\-−]?""")

// Some tills mark an item as taxed or not with a letter after its price.
private val NUMBER = Regex("""((?:\d{1,3}(?:,\d{3})+|\d+)(\.\d{2})?)(?:[VTXN*]{1,2}|[Pp][Hh][Pp])?\)?""")

// The letter O can only be a zero here: the number starts with a digit and has two places after its point.
private val O_FOR_ZERO = Regex("""\d[\dOo,]*\.[\dOo]{2}(?:[VTXN*]{1,2})?""")

// Meant to be an amount, but read wrong in a way that cannot be undone for certain, such as "1,2S0.00".
private val BROKEN = Regex("""[\dOoIlSsBZ.,]*\d[\dOoIlSsBZ.,]*[.,][\dOoIlSsBZ]{2}(?:[VTXN*]{1,2})?""")
private val THOUSANDS_CUT = Regex("""\d{1,3},""")
private val AFTER_A_CUT = Regex("""\d{3}(?:\.\d{2})?""")
private val PESO_WORDS = setOf("p", "php", "₱", "£")

private val ZERO_IN_WORD = Regex("""(?<=[a-z])0|0(?=[a-z])""")
private val NOT_LETTERS = Regex("""[^a-z]+""")
private val VAT_INCLUDED = Regex("""\b(vat (inc|incl|included|inclusive)|(inc|incl|inclusive) (of )?vat)\b""")

/** Which label of a total a row carries, the surest first. */
private enum class Tier { DUE, TOTAL, AMOUNT }

private val DUE_LABELS = arrayOf(
    "grand total", "amount due", "total due", "amount payable", "amount to pay", "net total", "balance due",
)

// A row with one of these is not the total, whatever else it says.
private val NOT_TOTALS = arrayOf(
    "subtotal", "sub total", "vatable", "vat", "tax", "less", "discount", "discounts", "disc", "change", "cash",
    "tendered", "tender", "points", "point", "qty", "quantity", "savings", "saved",
)
private val COUNTS = arrayOf("item", "items", "pc", "pcs", "piece", "pieces")

private class Row(val text: String) {
    /** The letters only, in small letters, for finding labels. A zero read inside a word is an O. */
    val words = text.lowercase().replace(ZERO_IN_WORD, "o").replace(NOT_LETTERS, " ").trim()

    val money = mutableListOf<Money>()

    /** Something on it was meant to be an amount and cannot be read. */
    var garbled = false
        private set

    /** Nothing but an amount, as under a label that takes a row to itself. */
    var onlyAmount = false
        private set

    init {
        val tokens = text.replace(SPLIT_CENTS, "$1.$2").split(BETWEEN_WORDS).filter { it.isNotEmpty() }
        var others = 0
        tokens.forEachIndexed { index, token ->
            var typed = token.trim('*', '"', '\'', '|')
            if (typed.length > 3 && typed.endsWith(".") && typed[typed.length - 4] == '.') typed = typed.dropLast(1)
            if (typed.lowercase() in PESO_WORDS) return@forEachIndexed

            val sign = SIGN.find(typed)?.value.orEmpty()
            var rest = typed.drop(sign.length)
            if (O_FOR_ZERO.matches(rest)) rest = rest.replace('O', '0').replace('o', '0')
            val number = NUMBER.matchEntire(rest)
            val centavos = number?.let { parseCentavos(it.groupValues[1]) }
            if (number != null && centavos != null) {
                val pesos = sign.any { it in "₱£Pp" } || tokens.getOrNull(index - 1)?.lowercase() in PESO_WORDS
                money += Money(
                    centavos,
                    looksLikeMoney = pesos || number.groupValues[2].isNotEmpty() || ',' in number.groupValues[1],
                    negative = sign.any { it in "-−(" },
                )
            } else {
                others++
                val cut = THOUSANDS_CUT.matches(rest) && tokens.getOrNull(index + 1)?.let(AFTER_A_CUT::matches) == true
                if (BROKEN.matches(rest) || cut) garbled = true
            }
        }
        // A garbled amount counts as one: what is under a label is then known to be unreadable.
        onlyAmount = if (garbled) others <= 1 && money.isEmpty() else others == 0 && money.isNotEmpty()
    }

    /** Whether one of these words or runs of words is on the row. */
    fun says(vararg phrases: String): Boolean = phrases.any { " $words ".contains(" $it ") }

    val tier: Tier? by lazy {
        val said = words.replace(VAT_INCLUDED, "")
        val without = " $said "
        fun has(phrases: Array<out String>) = phrases.any { without.contains(" $it ") }
        when {
            has(NOT_TOTALS) || has(arrayOf("balance")) && !has(arrayOf("balance due")) -> null
            has(DUE_LABELS) -> Tier.DUE
            has(arrayOf("total")) -> Tier.TOTAL
            has(arrayOf("amount", "fare")) -> Tier.AMOUNT
            else -> null
        }
    }

    /** The amounts that could be meant. A number with no cents or peso sign counts only with [whole]. */
    fun values(whole: Boolean): List<Long> {
        val usable = money.filter { !it.negative && it.centavos > 0 }
        val sure = usable.filter { it.looksLikeMoney }
        return (if (sure.isNotEmpty() || !whole) sure else usable).map { it.centavos }.distinct()
    }
}

private class Found(val values: List<Long> = emptyList(), val unreadable: Boolean = false)

// On the row of the label, or else alone on the row under it.
private fun amountAt(rows: List<Row>, index: Int, underToo: Boolean, whole: Boolean): Found {
    val row = rows[index]
    if (row.garbled) return Found(unreadable = true)
    val here = row.values(whole)
    if (here.isNotEmpty() || !underToo || row.money.isNotEmpty()) return Found(here)
    val under = rows.getOrNull(index + 1)?.takeIf { it.onlyAmount } ?: return Found()
    return if (under.garbled) Found(unreadable = true) else Found(under.values(whole))
}

// The total of a printed receipt.
private fun totals(rows: List<Row>): List<Long> {
    for (tier in Tier.entries) {
        val labelled = rows.indices.filter { rows[it].tier == tier }
        if (labelled.isEmpty()) continue
        val found = labelled.map { index ->
            val row = rows[index]
            // A taxi may print "TOTAL FARE 150" with no cents. Elsewhere a bare number is too often a count.
            val whole = (tier == Tier.DUE || row.says("fare")) && !row.says(*COUNTS)
            // A heading over a column of prices also says "amount".
            amountAt(rows, index, underToo = tier != Tier.AMOUNT, whole = whole)
        }
        val values = found.flatMap { it.values }.distinct()
        if (values.isNotEmpty()) return values.take(MOST_CHOICES)
        if (found.any { it.unreadable }) return emptyList()
        // "AMOUNT DUE" with its figure lost: a total above a discount is not what was paid.
        if (tier == Tier.DUE && rows.any { it.says("less", "discount", "disc") }) return emptyList()
    }
    return emptyList()
}

// ---- Payment and transfer screenshots --------------------------------------------------------------------------

private val DONE_PHRASES = arrayOf(
    "express send", "sent via", "you have sent", "you have paid", "you sent", "you paid", "successfully sent",
    "successfully paid", "successfully transferred", "transfer successful", "successful transfer",
    "transaction successful", "payment successful", "money sent",
)

private fun isScreenshot(rows: List<Row>): Boolean = rows.any { it.says(*DONE_PHRASES) } ||
    rows.any { it.says("instapay", "pesonet") } && rows.any { it.says("ref", "reference") }

private class Paid(val amounts: List<Long> = emptyList(), val fee: Long = 0)

// What left the account, and how much of it was the fee.
private fun paid(rows: List<Row>): Paid {
    val usable = rows.indices.filter {
        !rows[it].says("balance", "points", "ref", "reference", "earned", "reward", "rewards", "cashback", "limit")
    }
    val totalRows = usable.filter { rows[it].says("total") && !rows[it].says("total fee", "total fees") }
    val feeRows = usable.filter { it !in totalRows && rows[it].says("fee", "fees", "charge") }
    val amountRows = usable.filter {
        it !in totalRows && it !in feeRows && rows[it].says("amount", "paid", "sent")
    }
    fun read(indices: List<Int>) = indices.map { amountAt(rows, it, underToo = true, whole = false) }

    val totals = read(totalRows)
    val amounts = read(amountRows)
    val fees = read(feeRows)
    val total = totals.flatMap { it.values }.distinct()
    val amount = amounts.flatMap { it.values }.distinct()
    val fee = fees.flatMap { it.values }.distinct().singleOrNull() ?: 0L

    return when {
        total.size == 1 -> {
            val all = total.single()
            val part = amount.singleOrNull()
            when {
                // The total leaves the fee out, or the fee was not taken: the owner says which left.
                fee > 0 && part == all -> Paid(listOf(all, Math.addExact(all, fee)))
                fee > all || part != null && fee > 0 && part + fee != all -> Paid(total)
                else -> Paid(total, fee)
            }
        }
        total.size > 1 -> Paid(total.take(MOST_CHOICES))
        // Without a total, a fee that cannot be read leaves what left the account unknown.
        fees.any { it.unreadable } || (totals + amounts).any { it.unreadable } -> Paid()
        amount.size == 1 -> Paid(listOf(Math.addExact(amount.single(), fee)), fee)
        amount.size > 1 -> Paid(amount.take(MOST_CHOICES))
        else -> {
            val alone = usable.filter { it !in feeRows }.flatMap { rows[it].values(whole = false) }.distinct()
            when (alone.size) {
                1 -> Paid(listOf(Math.addExact(alone.single(), fee)), fee)
                else -> Paid(alone.take(MOST_CHOICES))
            }
        }
    }
}

private fun wallet(rows: List<Row>): String? {
    val top = rows.take(3)
    val gcash = rows.any { it.says("express send", "via gcash", "from gcash", "gcash wallet") } ||
        top.any { it.words == "gcash" }
    val maya = rows.any { it.says("via maya", "via paymaya", "from maya", "with maya", "maya wallet") } ||
        top.any { it.words == "maya" || it.words == "paymaya" }
    return if (gcash == maya) null else if (gcash) "gcash" else "maya"
}

private val TO_LABEL = Regex(
    """^\s*(?:paid to|sent to|send to|transferred to|transfer to|(?:to )?account name|to|""" +
        """merchant(?: name)?|recipient(?: name)?|biller(?: name)?)\b[\s:]*(.*)$""",
    RegexOption.IGNORE_CASE,
)
private val SENT_TO = Regex("""\b(?:sent|paid|transferred)\b.*?\bto\s+(.+)$""", RegexOption.IGNORE_CASE)
private val PHONE_ON = Regex("""[+\d][\d\s\-]{6,}.*$""")

private fun Row.isName(candidate: String): Boolean {
    val letters = candidate.count { it.isLetter() }
    return letters >= 2 && candidate.count { it.isDigit() } <= letters && money.none { it.looksLikeMoney }
}

// Who was paid, when the screen says so in so many words.
private fun recipient(rows: List<Row>): String {
    rows.forEachIndexed { index, row ->
        val labelled = TO_LABEL.find(row.text)
        val named = labelled?.groupValues?.get(1) ?: SENT_TO.find(row.text)?.groupValues?.get(1) ?: return@forEachIndexed
        val here = named.replace(PHONE_ON, "").tidied()
        // The amount may be on the same row, before the name.
        if (here.count { it.isLetter() } >= 2 && here.count { it.isDigit() } == 0) return here
        if (labelled != null && named.isBlank()) {
            val under = rows.getOrNull(index + 1)
            if (under != null && under.isName(under.text)) return under.text.tidied()
        }
    }
    return ""
}

// ---- The shop --------------------------------------------------------------------------------------------------

private const val TOP_ROWS = 6

// These say where, not who. Some also begin names, such as "St. Jude" or "City Bakery", so a first word is let be.
private val ADDRESS_WORDS = setOf(
    "st", "street", "ave", "avenue", "road", "rd", "blvd", "boulevard", "brgy", "bgy", "barangay", "city", "bldg",
    "building", "floor", "flr", "highway", "hwy", "purok", "subd", "subdivision", "village", "province", "manila",
    "corner", "cor",
)
private val ADDRESS_START =
    Regex("""^\s*(?:\d+\s|#|(?:unit|blk|block|lot|brgy|bgy|barangay)\b)""", RegexOption.IGNORE_CASE)
private val HEADINGS = arrayOf(
    "tin", "vat", "tel", "phone", "mobile", "invoice", "receipt", "welcome", "thank", "date", "time", "cashier",
    "terminal", "pos", "serial", "permit", "accred", "accreditation", "owned", "operated", "proprietor", "order",
    "table", "qty", "item", "items", "description", "price", "amount", "total", "official", "sales",
)

private fun String.tidied(): String = trim { it.isWhitespace() || it in "*=-#~_|:," }.take(NOTE_LIMIT)

// The first row near the top that can be a name.
private fun storeName(rows: List<Row>): String = rows.take(TOP_ROWS).firstOrNull { row ->
    val letters = row.text.count { it.isLetter() }
    letters >= 3 && row.text.count { it.isDigit() } * 3 <= letters &&
        row.money.none { it.looksLikeMoney } &&
        !ADDRESS_START.containsMatchIn(row.text) &&
        row.words.split(' ').drop(1).none { it in ADDRESS_WORDS } &&
        !row.says(*HEADINGS)
}?.text?.tidied().orEmpty()

// ---- The date --------------------------------------------------------------------------------------------------

private const val OLDEST_YEARS = 2L

private const val MONTH_NAMES = "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|" +
    "sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)(?![a-z])"
private val YEAR_FIRST = Regex("""(?<!\d)(20\d\d)[-/.](\d{1,2})[-/.](\d{1,2})(?!\d)""")

// With dots the year has four digits, or a version number would pass.
private val NUMBERS = Regex("""(?<![\d.\-/])(\d{1,2})([-/.])(\d{1,2})\2(\d{4}|(?<!\.\d{1,2}\.)\d{2})(?!\d|[.\-/]\d)""")
private val MONTH_DAY = Regex(
    """(?<![a-z])$MONTH_NAMES\.?[\s\-]*(\d{1,2})(?:st|nd|rd|th)?(?!\d)\s*,?[\s\-]*'?(\d{4}|\d{2})(?![\d:])""",
    RegexOption.IGNORE_CASE,
)
private val DAY_MONTH = Regex(
    """(?<!\d)(\d{1,2})[\s\-]*$MONTH_NAMES\.?[\s,\-]*'?(\d{4}|\d{2})(?![\d:])""",
    RegexOption.IGNORE_CASE,
)

// The dates of the till's permit are printed on every receipt, and are not the day of the purchase.
private val OTHER_DATES = arrayOf(
    "permit", "accred", "accredited", "accreditation", "valid", "validity", "issued", "issuance", "expiry",
    "expiration", "expires", "ptu", "birth", "since", "until",
)

private fun month(name: String): Int =
    listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        .indexOf(name.take(3).lowercase()) + 1

private fun date(year: String, month: Int, day: Int): LocalDate? {
    val full = if (year.length == 2) 2000 + year.toInt() else year.toInt()
    return runCatching { LocalDate.of(full, month, day) }.getOrNull()
}

// What the first date written on a row could be. The month comes first here, as is usual in the Philippines.
private fun written(text: String): List<LocalDate> {
    val found = mutableListOf<Pair<Int, List<LocalDate?>>>()
    YEAR_FIRST.find(text)?.let {
        val (year, month, day) = it.destructured
        found += it.range.first to listOf(date(year, month.toInt(), day.toInt()))
    }
    NUMBERS.find(text)?.let {
        val (first, _, second, year) = it.destructured
        val a = first.toInt()
        val b = second.toInt()
        found += it.range.first to listOf(date(year, a, b), date(year, b, a))
    }
    MONTH_DAY.find(text)?.let {
        val (name, day, year) = it.destructured
        found += it.range.first to listOf(date(year, month(name), day.toInt()))
    }
    DAY_MONTH.find(text)?.let {
        val (day, name, year) = it.destructured
        found += it.range.first to listOf(date(year, month(name), day.toInt()))
    }
    return found.minByOrNull { it.first }?.second?.filterNotNull()?.distinct().orEmpty()
}

// Never a day to come, nor one so old that it is surely something else.
private fun dates(rows: List<Row>, today: LocalDate): List<LocalDate> {
    val oldest = today.minusYears(OLDEST_YEARS)
    val written = rows.map { written(it.text) }
    val found = rows.indices.mapNotNull { index ->
        val row = rows[index]
        // "Date issued" may have its date on the row under it.
        val above = rows.getOrNull(index - 1)
        if (row.says(*OTHER_DATES) || above != null && above.says(*OTHER_DATES) && written[index - 1].isEmpty()) {
            return@mapNotNull null
        }
        val choices = written[index].filter { it in oldest..today }
        if (choices.isEmpty()) null else row to choices
    }
    val best = (found.firstOrNull { it.first.says("date") } ?: found.firstOrNull())?.second ?: return emptyList()
    // The same day written plainly elsewhere settles which it is.
    val plain = found.mapNotNull { it.second.singleOrNull() }.firstOrNull { it in best }
    return if (plain != null) listOf(plain) else best
}
