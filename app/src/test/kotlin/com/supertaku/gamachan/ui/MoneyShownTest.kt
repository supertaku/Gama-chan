package com.supertaku.gamachan.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Looks through the source for screens that write money without [formatPesos] or [compactPesos], which cover
 * it up when amounts are hidden. A failure means a new place: let it use one of those two. Only what fills a
 * field, or shows what is being typed into a form, is added to the lists here.
 */
class MoneyShownTest {

    // Unit tests run in the folder of the module.
    private val main = File("src/main")
    private val sources = File(main, "kotlin/com/supertaku/gamachan")

    /** Every source file without its comments and imports, by its path under the package. */
    private val code: Map<String, String> = sources.walk()
        .filter { it.extension == "kt" }
        .associate { file ->
            file.relativeTo(sources).invariantSeparatorsPath to file.readText()
                .replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
                .lines()
                .filterNot { it.startsWith("import ") }
                .joinToString("\n") { it.substringBefore("//") }
        }

    private fun uses(pattern: String): Map<String, Int> = code
        .mapValues { Regex(pattern).findAll(it.value).count() }
        .filterValues { it > 0 }

    private fun files(pattern: String): Set<String> = uses(pattern).keys

    @Test
    fun amountsAreUncoveredOnlyWhereTheyAreBeingTyped() {
        assertEquals(
            mapOf(
                "budgets/BudgetsSection.kt" to 1,
                "entry/InstallmentFields.kt" to 9,
                // Made up, for the demos.
                "guide/MoneyMap.kt" to 1,
                "log/ConfirmScreen.kt" to 3,
                "plan/InstallmentForm.kt" to 1,
                "plan/MoneySheet.kt" to 1,
                "plan/PaySheet.kt" to 1,
                // The fee on a photo's card, which is part of the amount still being checked.
                "receipt/PhotoNotes.kt" to 1,
                "ui/Money.kt" to 2,
            ),
            uses("""\bformatTypedPesos\b"""),
        )
    }

    @Test
    fun amountsWithoutASignOnlyFillFields() {
        assertEquals(
            mapOf(
                "budgets/Budgets.kt" to 1,
                "entry/EntryDraft.kt" to 6,
                "OpenForm.kt" to 1,
                "goals/GoalForms.kt" to 1,
                "goals/Goals.kt" to 3,
                "loans/Loans.kt" to 1,
                "log/LogCard.kt" to 2,
                "plan/BillMoney.kt" to 1,
                "plan/Drafts.kt" to 6,
                "plan/Offers.kt" to 1,
                "plan/PayGoals.kt" to 2,
                "plan/Unused.kt" to 1,
                "receipt/ReceiptCard.kt" to 4,
                "settings/SettingsDrafts.kt" to 2,
                "ui/Money.kt" to 2,
            ),
            uses("""\bplainAmount\b"""),
        )
    }

    @Test
    fun noScreenWritesMoneyByItself() {
        // The readers of typed text and of receipts take the sign off; they write nothing.
        assertEquals(
            setOf("log/LineWords.kt", "receipt/Understand.kt", "setup/PayDraft.kt", "ui/Money.kt"),
            files("""₱|\\u20B1"""),
        )
        assertEquals(setOf("ui/Money.kt"), files("""NumberFormat|DecimalFormat|%,d|%\.2f|/ 100\b"""))
        // The exported files hold the real amounts, hidden or not.
        assertEquals(setOf("files/Export.kt"), files("""\bBigDecimal\b"""))
    }

    @Test
    fun theBareSignIsOnlyBesideFields() {
        assertEquals(
            setOf(
                "accounts/AccountScreen.kt",
                "count/CountScreen.kt",
                "entry/EntryScreen.kt",
                // The picture of a coin.
                "home/SafeToSpendCard.kt",
                "plan/PaySheet.kt",
                "plan/PlanForms.kt",
            ),
            files("""\bpeso_prefix\b"""),
        )
    }

    @Test
    fun noTextHasAnAmountWrittenIntoIt() {
        val signs = File(main, "res").walk()
            .filter { it.extension == "xml" }
            .flatMap { file -> file.readLines().filter { "₱" in it }.map { it.trim() } }
            .toList()
        assertEquals(listOf("<string name=\"peso_prefix\">₱</string>"), signs)
    }

    @Test
    fun aPlusIsMoneyInAndNotTheAddButton() {
        val named = File(main, "res").walk()
            .filter { it.extension == "xml" }
            .flatMap { it.readLines() }
            .filter { Regex("""(?i)\b(the|tap|with) \+""").containsMatchIn(it) && "+ I lent" !in it }
            .toList()
        assertEquals(emptyList<String>(), named)
    }
}
