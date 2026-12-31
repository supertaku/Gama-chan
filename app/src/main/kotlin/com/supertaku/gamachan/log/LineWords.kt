package com.supertaku.gamachan.log

import com.supertaku.gamachan.data.person
import java.time.DayOfWeek

// The words that the entry line understands, in English and Filipino. What is done with them is in LineReader.

internal val LEND_WORDS = setOf(
    "lent", "lend", "pahiram", "nagpahiram", "pinahiram", "pinahiraman", "pautang", "nagpautang", "pinautang",
    "pinautangan",
)
internal val BORROW_WORDS =
    setOf("borrow", "borrowed", "umutang", "nangutang", "inutang", "humiram", "hiniram", "nanghiram")

// Either side says these. "utang" is also what a card debt is called, so paying one by name is a card payment.
internal const val UTANG = "utang"
internal val EITHER_WORDS = setOf(UTANG, "hiram")
internal val REPAY_WORDS = setOf("repaid", "repay")
internal val COLLECT_WORDS = setOf("collected", "nakolekta", "kinolekta", "siningil")
internal val LOAN_WORDS = LEND_WORDS + BORROW_WORDS + EITHER_WORDS

// With "ako", these say that it was done to the speaker.
internal val DONE_TO_ME = setOf("pinahiram", "pinahiraman", "pinautang", "pinautangan", "inutang", "hiniram")
internal val ME_WORDS = setOf("me", "akin", "sakin", "saakin")

// May stand before the loan word without saying who did it.
internal val BEFORE_ACTION = setOf("i", "ako", "ko", "nag", "na", "ng", "sa", "ang", "po", "just", "also", "nga", "pa")

internal val NOT_NAMES = BEFORE_ACTION + ME_WORDS + LOAN_WORDS + setOf(
    "a", "an", "the", "my", "some", "of", "for", "at", "on", "and", "to", "from", "with", "kay", "si", "ni", "mo",
    "him", "her", "them", "his", "their", "kanya", "kanila", "siya", "sila", "money", "pera", "cash", "back",
    "again", "ulit", "lang", "yung", "p", "php", "peso", "pesos",
)

// A name goes on after these.
internal val TITLES = setOf(
    "ate", "kuya", "tita", "tito", "lola", "lolo", "nanay", "tatay", "mama", "papa", "ninong", "ninang", "sir",
    "maam", "mang", "aling",
)

// The word before a new name, the surest first.
internal val NAME_MARKERS = listOf(setOf("kay"), setOf("si", "ni"), setOf("to", "from"))

// Left over at an end of a loan's note once the person and the loan word are out.
internal val LOAN_EDGES = setOf("i", "ako", "ko", "nag", "may", "kay", "si", "ni", "to", "from", "kanya", "me", "sakin")

internal const val NAME_LIMIT = 40
internal val TRANSFER_WORDS =
    setOf("transfer", "transferred", "lipat", "nilipat", "ilipat", "naglipat", "maglipat", "nagtransfer")
// Not "withdrawal": a "withdrawal fee" is money spent.
internal val WITHDRAW_WORDS = setOf("withdraw", "withdrew", "withdrawn", "nagwithdraw", "magwithdraw", "winithdraw")
internal val REFUND_WORDS = setOf("refund", "refunded", "narefund", "nirefund", "irefund")
internal val RECEIVED_WORDS = setOf("received", "receive", "natanggap", "nareceive")
internal val PAID_WORDS = setOf("paid", "bayad", "nagbayad", "binayad", "binayaran", "bayaran")

// These mean something only beside a card: elsewhere "down payment" or "overtime pay" is just the item.
// A down payment is money spent even beside a card.
internal val PAY_WORDS = setOf("pay", "payment")
internal val FEE_WORDS = setOf("fee", "charge")
internal val SPENT_WORDS = setOf("spent", "spend", "gastos", "gumastos", "nagastos", "ginastos")
internal val SALARY_WORDS = setOf("salary", "sweldo", "suweldo", "sahod")

// After a + or -, these say what the money is, as a category does.
internal val EXPENSE_NAMES = setOf("expense", "expenses", "gastos", "gastusin")
internal val INCOME_NAMES = setOf("income", "kita")

internal val FROM_WORDS = setOf("from", "galing", "mula")
internal val TO_WORDS = setOf("to", "into", "sa", "papunta", "papuntang")

// Removed only when they sit right before an account.
internal val ACCOUNT_WORDS = FROM_WORDS + TO_WORDS +
    setOf("using", "via", "gamit", "with", "on", "thru", "through", "ng", "my", "the", "yung", "ang")

internal val DATE_WORDS = setOf("on", "last", "noong", "nung", "nong")
internal val NOTE_EDGES = setOf("on", "for", "sa", "ng", "of", "at", "na")

internal val WEEKDAYS = mapOf(
    "monday" to DayOfWeek.MONDAY, "lunes" to DayOfWeek.MONDAY,
    "tuesday" to DayOfWeek.TUESDAY, "martes" to DayOfWeek.TUESDAY,
    "wednesday" to DayOfWeek.WEDNESDAY, "miyerkules" to DayOfWeek.WEDNESDAY,
    "thursday" to DayOfWeek.THURSDAY, "huwebes" to DayOfWeek.THURSDAY,
    "friday" to DayOfWeek.FRIDAY, "biyernes" to DayOfWeek.FRIDAY,
    "saturday" to DayOfWeek.SATURDAY, "sabado" to DayOfWeek.SATURDAY,
    "sunday" to DayOfWeek.SUNDAY, "linggo" to DayOfWeek.SUNDAY,
)

internal val MONTHS: Map<String, Int> = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
).flatMapIndexed { index, name -> listOf(name to index + 1, name.take(3) to index + 1) }.toMap() +
    ("sept" to 9)

internal val DAY_OF_MONTH = Regex("""(\d{1,2})(?:st|nd|rd|th)?[.,!?)]*""")

internal val AMOUNT = Regex("""(?:php|p|₱)?(\d[\d,]*(?:\.\d*)?|\.\d+)(k)?(?:php)?""", RegexOption.IGNORE_CASE)
internal val CURRENCY = setOf("p", "php", "₱")
internal val PESOS = setOf("peso", "pesos", "php")
