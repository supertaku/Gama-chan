package com.supertaku.gamachan.files

import com.supertaku.gamachan.data.BACKUP_TABLES
import com.supertaku.gamachan.data.COUNTED_TABLES
import com.supertaku.gamachan.data.Contents
import java.time.LocalDate
import java.time.LocalDateTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExportTest {

    private val day = LocalDate.of(2026, 12, 30).toEpochDay()

    private fun contents(vararg entries: Map<String, Any?>) = Contents(
        BACKUP_TABLES.associate { it.name to emptyList<Map<String, Any?>>() } +
            ("accounts" to listOf(account(1, "Cash"), account(2, "=HYPERLINK(\"x\")"), account(3, "Food"))) +
            ("transactions" to entries.toList()),
        COUNTED_TABLES.associateWith { 0L },
    )

    private fun account(id: Long, name: String) = mapOf("id" to id, "name" to name)

    private fun entry(
        id: Long,
        type: String,
        account: Long,
        other: Long?,
        amount: Long,
        note: String? = null,
        extra: Long? = null,
        extraCategory: Long? = null,
    ) = mapOf(
        "id" to id, "date" to day, "type" to type, "accountId" to account, "otherId" to other, "amount" to amount,
        "extra" to extra, "extraCategoryId" to extraCategory, "months" to null, "firstMonth" to null,
        "endedOn" to null, "note" to note,
    )

    private fun lines(contents: Contents): List<String> {
        val text = String(contents.toCsv(), Charsets.UTF_8)
        assertEquals('\uFEFF', text.first())
        return text.drop(1).split("\r\n").filter { it.isNotEmpty() }
    }

    @Test
    fun wordsCannotRunAsFormulasAndAmountsStayNumbers() {
        val csv = lines(
            contents(
                entry(1, "expense", 1, 3, 1_250_50, note = "=1+1"),
                entry(2, "balance_correction", 1, null, -20_05, note = "-10% off, \"sale\""),
                entry(3, "expense", 2, 3, 5, note = "@home"),
                entry(4, "expense", 1, 3, 100_00, note = "+1 rice"),
            ),
        )

        assertEquals(
            "2026-12-30,\"Expense\",\"Cash\",\"Food\",1250.50,,\"\",,\"\",,\"'=1+1\"",
            csv[1],
        )
        // A negative amount is a number, and keeps its minus sign. Words that start with one are guarded.
        assertEquals(
            "2026-12-30,\"Balance correction\",\"Cash\",\"\",-20.05,,\"\",,\"\",,\"'-10% off, \"\"sale\"\"\"",
            csv[2],
        )
        assertEquals("2026-12-30,\"Expense\",\"'=HYPERLINK(\"\"x\"\")\",\"Food\",0.05,,\"\",,\"\",,\"'@home\"", csv[3])
        assertEquals("2026-12-30,\"Expense\",\"Cash\",\"Food\",100.00,,\"\",,\"\",,\"'+1 rice\"", csv[4])
    }

    @Test
    fun aFeeIsShownWithItsCategoryAndNoFeeWithNone() {
        val csv = lines(
            contents(
                entry(1, "transfer", 1, 1, 100_00, extra = 15_00, extraCategory = -4),
                entry(2, "transfer", 1, 1, 100_00, extra = 0, extraCategory = -4),
            ),
        )

        assertEquals("2026-12-30,\"Transfer\",\"Cash\",\"Cash\",100.00,15.00,\"Fees\",,\"\",,\"\"", csv[1])
        assertEquals("2026-12-30,\"Transfer\",\"Cash\",\"Cash\",100.00,0.00,\"\",,\"\",,\"\"", csv[2])
    }

    @Test
    fun aFeeGoesByTheNameTheOwnerGaveIt() {
        val plain = contents(entry(1, "transfer", 1, 1, 100_00, extra = 15_00, extraCategory = -4))
        val csv = lines(Contents(plain.tables + ("settings" to listOf(mapOf("feesName" to "Bank fees"))), plain.counters))

        assertEquals("2026-12-30,\"Transfer\",\"Cash\",\"Cash\",100.00,15.00,\"Bank fees\",,\"\",,\"\"", csv[1])
    }

    @Test
    fun theJsonHoldsEveryTable() {
        val backup = Backup(LocalDateTime.of(2026, 12, 30, 14, 5), contents(entry(1, "expense", 1, 3, 1_00)))
        val json = JSONObject(String(backup.toExportJson(), Charsets.UTF_8))

        val tables = json.getJSONObject("tables")
        BACKUP_TABLES.forEach { assertEquals(it.name, true, tables.has(it.name)) }
        assertEquals(1, json.getInt("entries"))
        assertEquals(true, json.getString("note").contains("centavos"))
    }
}
