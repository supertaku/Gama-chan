package com.supertaku.gamachan.receipt

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Every shop, person, number and amount here is made up.

private val TODAY: LocalDate = LocalDate.of(2026, 12, 30)

/**
 * Lines as a reader would find them: one row under another, and "|" where a row is in two pieces far apart.
 * [tilt] is how far the paper drops for each pixel to the right.
 */
private fun paper(vararg rows: String, tilt: Float = 0f): List<PrintedText> = rows.flatMapIndexed { row, text ->
    text.split('|').mapIndexed { piece, part ->
        val x = if (piece == 0) 200f else 800f
        PrintedText(part, x, 40f * row + 20f + tilt * x, width = 20f * part.length, height = 30f, slope = tilt)
    }
}

private fun read(vararg rows: String, today: LocalDate = TODAY): Receipt =
    requireNotNull(understand(paper(*rows), today)) { "Nothing was made of it" }

private fun day(month: Int, day: Int, year: Int = 2026): LocalDate = LocalDate.of(year, month, day)

class UnderstandTest {

    // ---- Printed receipts --------------------------------------------------------------------------------------

    private val supermarket = arrayOf(
        "ACME GROCERY",
        "12 Sample St., Brgy. Demo, Sample City",
        "VAT REG TIN 000-111-222-000",
        "Tel. No. 0900 000 0000",
        "SALES INVOICE 000123",
        "12/28/2026 14:05",
        "RICE 5KG|289.00V",
        "EGGS 1 DOZ|108.50V",
        "SOAP BAR|52.00V",
        "SUBTOTAL|449.50",
        "TOTAL|449.50",
        "CASH|500.00",
        "CHANGE|50.50",
        "VATABLE SALES|401.34",
        "VAT AMOUNT|48.16",
        "TOTAL ITEMS|3",
        "PTU No. FP000000-000-0000000",
        "Date Issued: 01/15/2025",
        "Valid until 01/14/2030",
    )

    @Test
    fun aSupermarketReceipt() {
        assertEquals(Receipt(listOf(449_50), listOf(day(12, 28)), "ACME GROCERY"), read(*supermarket))
    }

    @Test
    fun theAmountDueAfterADiscountWinsOverTheTotalBeforeIt() {
        val receipt = read(
            "SAMPLE BURGER HOUSE",
            "Date: Dec 29, 2026",
            "2 BURGER MEAL|500.00",
            "TOTAL|500.00",
            "LESS SC DISCOUNT|100.00",
            "AMOUNT DUE|400.00",
            "CASH|1,000.00",
            "CHANGE|600.00",
        )
        assertEquals(listOf(400_00L), receipt.amounts)
        assertEquals(listOf(day(12, 29)), receipt.dates)
        assertEquals("SAMPLE BURGER HOUSE", receipt.store)
    }

    @Test
    fun aTotalAboveADiscountIsNotTakenWhenTheAmountDueIsLost() {
        val receipt = read("SAMPLE BURGER HOUSE", "TOTAL|500.00", "LESS SC DISCOUNT|100.00", "AMOUNT DUE")
        assertEquals(emptyList<Long>(), receipt.amounts)
    }

    @Test
    fun aPharmacyWithTheTaxWithinItsTotal() {
        val receipt = read(
            "*** SAMPLE PHARMACY ***",
            "2nd Floor, Demo Bldg., Sample Avenue",
            "OFFICIAL RECEIPT",
            "29-DEC-26",
            "VITAMIN C 30S|256.50",
            "COUGH SYRUP|100.00",
            "Total Sales (VAT Inclusive)|356.50",
            "VAT-Exempt Sales|0.00",
            "GCASH|356.50",
        )
        assertEquals(Receipt(listOf(356_50), listOf(day(12, 29)), "SAMPLE PHARMACY"), receipt)
    }

    @Test
    fun aFuelSlipWithOnlyAnAmount() {
        val receipt = read(
            "DEMO FUEL STATION",
            "Sample Highway, Demo Province",
            "2026-12-27 08:41",
            "PRODUCT|DIESEL",
            "LITERS|22.222",
            "PRICE/L|45.00",
            "AMOUNT|1,000.00",
        )
        assertEquals(Receipt(listOf(1_000_00), listOf(day(12, 27)), "DEMO FUEL STATION"), receipt)
    }

    @Test
    fun aTaxiFareWithNoCents() {
        val receipt = read("SAMPLE TAXI CO", "PLATE ABC 1234", "12-30-26", "TOTAL FARE|185")
        assertEquals(listOf(185_00L), receipt.amounts)
    }

    @Test
    fun aBareNumberByTotalIsNotTakenOnTrust() {
        assertEquals(emptyList<Long>(), read("ACME GROCERY", "SOAP|52.00", "TOTAL|1").amounts)
    }

    @Test
    fun aFadedReceiptWithTheLetterOForZeros() {
        val receipt = read("ACME GR0CERY", "T0TAL|1,2O0.0O", "CASH|1,500.00")
        assertEquals(listOf(1_200_00L), receipt.amounts)
    }

    @Test
    fun aTotalReadWrongInAnotherWayIsLeftEmpty() {
        for (broken in listOf("1,2S0.00", "1.200.00", "200,00", "1, 200.00")) {
            val receipt = read("ACME GROCERY", "TOTAL|$broken", "CASH|1,500.00", "CHANGE|300.00")
            assertEquals(broken, emptyList<Long>(), receipt.amounts)
        }
    }

    @Test
    fun aReceiptCutOffBeforeItsTotal() {
        val receipt = read("ACME GROCERY", "12/28/2026", "RICE 5KG|289.00", "EGGS 1 DOZ|108.50")
        assertEquals(Receipt(emptyList(), listOf(day(12, 28)), "ACME GROCERY"), receipt)
    }

    @Test
    fun aReceiptCutOffAtTheTopHasNoShop() {
        val receipt = read("RICE 5KG|289.00", "TOTAL|289.00", "CASH|300.00")
        assertEquals("", receipt.store)
        assertEquals(listOf(289_00L), receipt.amounts)
    }

    @Test
    fun twoTotalsThatDifferAreBothOffered() {
        val receipt = read("ACME GROCERY", "TOTAL|449.50", "TOTAL|401.34")
        assertEquals(listOf(449_50L, 401_34L), receipt.amounts)
    }

    @Test
    fun theSameTotalPrintedTwiceIsOneAmount() {
        assertEquals(listOf(449_50L), read("ACME GROCERY", "TOTAL|449.50", "TOTAL|₱449.50").amounts)
    }

    @Test
    fun theAmountMayBeAPieceOfItsOwnOrOnTheRowUnder() {
        assertEquals(listOf(320_00L), read("SAMPLE CAFE", "GRAND TOTAL|P 320.00").amounts)
        assertEquals(listOf(320_00L), read("SAMPLE CAFE", "GRAND TOTAL", "PHP 320.00").amounts)
    }

    @Test
    fun aHeadingOverThePricesIsNotATotal() {
        assertEquals(emptyList<Long>(), read("SAMPLE CAFE", "AMOUNT", "35.00", "45.00").amounts)
    }

    @Test
    fun numbersThatAreNotMoneyAreNeverTheTotal() {
        val receipt = read(
            "ACME GROCERY",
            "TIN 000-111-222-000",
            "Phone 0900 000 0000",
            "Invoice No. 0000451",
            "POINTS EARNED TOTAL|12.50",
            "TOTAL QTY|3.00",
            "TOTAL SAVINGS|20.00",
        )
        assertEquals(emptyList<Long>(), receipt.amounts)
    }

    @Test
    fun aTiltedPhotoKeepsItsRowsTogether() {
        // Over the 600 pixels between a label and its amount, this drops more than a row.
        val lines = paper(
            "ACME GROCERY STORE",
            "RICE FIVE KILOS|289.00",
            "SUBTOTAL AMOUNT|289.00",
            "TOTAL AMOUNT DUE|289.00",
            "CASH TENDERED|500.00",
            tilt = 0.1f,
        )
        assertEquals("TOTAL AMOUNT DUE 289.00", rows(lines)[3])
        assertEquals(listOf(289_00L), understand(lines, TODAY)?.amounts)
    }

    @Test
    fun whatIsNoReceiptAtAllGivesNothing() {
        assertNull(understand(emptyList(), TODAY))
        assertNull(understand(paper("HAPPY BIRTHDAY", "from all of us", "see you soon"), TODAY))
        assertNull(understand(paper("Meeting on Dec 29, 2026", "Room 4"), TODAY))
    }

    // ---- Dates --------------------------------------------------------------------------------------------------

    private fun dates(vararg rows: String, today: LocalDate = TODAY) =
        read("SAMPLE CAFE", *rows, "TOTAL|100.00", today = today).dates

    @Test
    fun theUsualWaysADateIsWritten() {
        val written = listOf(
            "12/29/2026", "12-29-26", "12.29.2026", "29/12/2026", "2026-12-29", "2026/12/29", "Dec 29, 2026",
            "December 29 2026", "DEC 29 2026 14:05", "29 Dec 2026", "29-DEC-26", "29DEC2026", "Date: 12/29/26 2:15 PM",
        )
        for (text in written) assertEquals(text, listOf(day(12, 29)), dates(text))
    }

    @Test
    fun aDateThatCouldBeTwoDaysIsBothMonthFirstFirst() {
        assertEquals(listOf(day(3, 4), day(4, 3)), dates("03/04/2026"))
    }

    @Test
    fun aDayStillToComeSettlesWhichItIs() {
        assertEquals(listOf(day(3, 4)), dates("03/04/2026", today = day(3, 15)))
    }

    @Test
    fun theSameDayWrittenInWordsSettlesWhichItIs() {
        assertEquals(listOf(day(4, 3)), dates("03/04/2026", "3 April 2026"))
    }

    @Test
    fun noDateIsTakenFromTheFutureFromLongAgoOrFromTheTillsPermit() {
        assertEquals(emptyList<LocalDate>(), dates("01/15/2027"))
        assertEquals(emptyList<LocalDate>(), dates("12/29/2019"))
        assertEquals(emptyList<LocalDate>(), dates("Date Issued: 12/01/2026"))
        assertEquals(emptyList<LocalDate>(), dates("Accreditation Date", "12/01/2026"))
        assertEquals(emptyList<LocalDate>(), dates("No. 12 of 29"))
    }

    // ---- The shop -----------------------------------------------------------------------------------------------

    @Test
    fun theShopIsTheNameAtTheTopNotItsAddress() {
        assertEquals("St. Demo Drugstore", read("St. Demo Drugstore", "TOTAL|100.00").store)
        assertEquals("City Sample Bakery", read("City Sample Bakery", "TOTAL|100.00").store)
        assertEquals("7-DEMO MART", read("WELCOME", "7-DEMO MART", "TOTAL|100.00").store)
        val addressed = read("123 Sample Road", "Brgy. Demo, Sample City", "DEMO HARDWARE", "TOTAL|100.00")
        assertEquals("DEMO HARDWARE", addressed.store)
    }

    // ---- Screenshots --------------------------------------------------------------------------------------------

    @Test
    fun aWalletPaymentToAPerson() {
        val receipt = read(
            "GCash",
            "Express Send",
            "JU•N D.",
            "+63 900 000 0000",
            "Sent via GCash",
            "Amount|500.00",
            "Total Amount Sent|₱500.00",
            "Ref No. 0000 000 000000",
            "Dec 30, 2026 2:15 PM",
        )
        assertEquals(Receipt(listOf(500_00), listOf(day(12, 30)), wallet = "gcash"), receipt)
    }

    @Test
    fun aWalletPaymentToAShop() {
        val receipt = read(
            "Maya",
            "Payment successful",
            "Paid to",
            "Demo Water Station",
            "Amount|₱120.00",
            "Available balance|₱880.00",
            "29 Dec 2026, 09:30",
        )
        assertEquals(Receipt(listOf(120_00), listOf(day(12, 29)), "Demo Water Station", wallet = "maya"), receipt)
    }

    @Test
    fun aTransferWithItsFeeIsAllThatLeft() {
        val receipt = read(
            "Transaction successful",
            "Sent via GCash",
            "To|Sample Bank",
            "Amount|PHP 1,000.00",
            "Fee|PHP 15.00",
            "Total|PHP 1,015.00",
        )
        assertEquals(listOf(1_015_00L), receipt.amounts)
        assertEquals(15_00L, receipt.fee)
        assertEquals("Sample Bank", receipt.store)
        assertEquals("gcash", receipt.wallet)
    }

    @Test
    fun aBankTransferWithoutATotalAddsTheFee() {
        val receipt = read(
            "Transfer successful",
            "InstaPay",
            "Transfer amount",
            "PHP 2,000.00",
            "Service fee|PHP 25.00",
            "Reference number|000000000000",
        )
        assertEquals(listOf(2_025_00L), receipt.amounts)
        assertEquals(25_00L, receipt.fee)
        assertNull(receipt.wallet)
    }

    @Test
    fun aFreeTransferHasNoFee() {
        val receipt = read("Transfer successful", "Amount|₱300.00", "Fee|Free")
        assertEquals(listOf(300_00L), receipt.amounts)
        assertEquals(0L, receipt.fee)
    }

    @Test
    fun aTotalThatMayOrMayNotHoldTheFeeIsAsked() {
        val receipt = read("Transfer successful", "Amount|₱300.00", "Fee|₱15.00", "Total|₱300.00")
        assertEquals(listOf(300_00L, 315_00L), receipt.amounts)
        assertEquals(0L, receipt.fee)
    }

    @Test
    fun aSentenceThatSaysWhatWasSent() {
        val receipt = read("You have sent PHP 250.00 to DEMO PERSON 0900 000 0000", "Ref. No. 000000000")
        assertEquals(listOf(250_00L), receipt.amounts)
        assertEquals("DEMO PERSON", receipt.store)
    }
}
