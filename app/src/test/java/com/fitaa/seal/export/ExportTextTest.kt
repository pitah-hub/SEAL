package com.fitaa.seal.export

import com.fitaa.seal.data.Category
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TransactionType
import com.fitaa.seal.data.TxSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ExportTextTest {
    private val zone = ZoneId.of("Africa/Nairobi")
    private val ts = ZonedDateTime.of(2026, 12, 15, 13, 15, 0, 0, zone).toInstant().toEpochMilli()

    private fun tx(
        code: String = "AB12CD34EF",
        type: TransactionType = TransactionType.TILL_RECEIVED,
        amount: Double = 500.0,
        name: String? = "JANE ROE",
        cost: Double? = 0.0,
        balance: Double? = 7500.0,
        category: Category? = Category.INCOME,
        source: TxSource = TxSource.SMS,
        note: String? = null,
        profileId: Long = 1
    ) = Transaction(
        profileId = profileId, code = code, type = type, amount = amount, counterpartyName = name,
        date = "15/12/26", time = "1:15 PM", balanceAfter = balance, cost = cost, rawMessage = "",
        timestamp = ts, category = category, source = source, note = note
    )

    @Test fun csvFieldQuotesAndDefusesFormulas() {
        assertEquals("plain", ExportText.csvField("plain"))
        assertEquals("", ExportText.csvField(null))
        assertEquals("\"a,b\"", ExportText.csvField("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", ExportText.csvField("say \"hi\""))
        assertEquals("'=SUM(A1)", ExportText.csvField("=SUM(A1)"))
        assertEquals("'@cmd", ExportText.csvField("@cmd"))
        assertEquals("\"line1\nline2\"", ExportText.csvField("line1\nline2"))
    }

    @Test fun ledgerCsvHasTheHeaderAndOneRowPerTransaction() {
        val csv = ExportText.ledgerCsv(listOf(tx()), mapOf(1L to "Till"), emptySet(), zone)
        val lines = csv.lines()
        assertTrue(lines[0].startsWith("Date,Time,Code,Type,Direction,Amount (KES)"))
        assertEquals(
            "2026-12-15,13:15,AB12CD34EF,TILL_RECEIVED,IN,500.00,0.00,7500.00,JANE ROE,INCOME,Till,no,no,",
            lines[1]
        )
        assertEquals("", lines[2])
    }

    @Test fun ownTransfersAndReversalsAreFlagged() {
        val csv = ExportText.ledgerCsv(listOf(tx(code = "SAME000001")), mapOf(1L to "Till"), setOf("SAME000001"), zone)
        assertTrue(csv.lines()[1].contains(",yes,no,"))
    }

    @Test fun rowsComeOutOldestFirstAndMissingNumbersAreBlank() {
        val old = tx(code = "OLD0000001", cost = null, balance = null).copy(timestamp = ts - 86_400_000L)
        val rows = ExportText.ledgerCsv(listOf(tx(), old), mapOf(1L to "Till"), emptySet(), zone).lines()
        assertTrue(rows[1].startsWith("2026-12-14"))
        assertTrue(rows[1].contains("500.00,,,JANE ROE"))
        assertTrue(rows[2].startsWith("2026-12-15"))
    }

    @Test fun hostileTextInANoteCannotBecomeAFormula() {
        val csv = ExportText.ledgerCsv(
            listOf(tx(type = TransactionType.MANUAL_EXPENSE, source = TxSource.MANUAL, note = "=HYPERLINK(\"x\")")),
            mapOf(1L to "Personal"), emptySet(), zone
        )
        assertTrue(csv.lines()[1].endsWith("\"'=HYPERLINK(\"\"x\"\")\""))
    }

    @Test fun pdfLinesStayWithinThePageWidth() {
        val long = tx(type = TransactionType.TILL_PAYMENT_MADE, name = "A VERY LONG SHOP NAME THAT KEEPS GOING AND GOING", amount = 1234567.89)
        val lines = ExportText.ledgerLines(listOf(long, tx(), tx(source = TxSource.MANUAL, type = TransactionType.MANUAL_EXPENSE, note = "x".repeat(80))), emptySet(), zone, "Heading", 100)
        assertTrue(lines.all { it.length <= 100 })
        assertEquals("Heading", lines[0])
    }

    @Test fun pdfLedgerIsCappedAndSaysSo() {
        val rows = (1..10).map { tx(code = "C%09d".format(it)) }
        val lines = ExportText.ledgerLines(rows, emptySet(), zone, "H", 4)
        assertTrue(lines.any { it.startsWith("Showing the latest 4 of 10") })
        assertEquals(4, lines.count { it.contains("Till payment received") })
    }

    @Test fun emptyLedgerSaysSo() {
        assertTrue(ExportText.ledgerLines(emptyList(), emptySet(), zone, "H", 10).any { it.contains("No transactions") })
    }

    @Test fun cashFlowTableHasEveryPeriodAndView() {
        val today = LocalDate.of(2026, 12, 15)
        val table = ExportText.cashFlowTable(listOf(tx()), mapOf(1L to ProfileType.TILL), emptySet(), today, zone)
        assertEquals(12, table.size)
        val todayTill = table.first { it.period == "Today" && it.scope == "Till" }
        assertEquals(500.0, todayTill.result.moneyIn, 0.001)
        assertEquals(0.0, table.first { it.period == "Today" && it.scope == "Personal" }.result.moneyIn, 0.001)
        assertEquals(500.0, table.first { it.period == "This month" && it.scope == "Combined" }.result.moneyIn, 0.001)
    }

    @Test fun cashFlowCsvHasOneRowPerLine() {
        val today = LocalDate.of(2026, 12, 15)
        val table = ExportText.cashFlowTable(listOf(tx()), mapOf(1L to ProfileType.TILL), emptySet(), today, zone)
        val lines = ExportText.cashFlowCsv(table).trimEnd().lines()
        assertEquals(13, lines.size)
        assertEquals("Today,Till,500.00,0.00,0.00,0.00,0.00,0.00,0.00,500.00,0", lines[1])
    }

    @Test fun cashFlowTextGroupsByPeriod() {
        val today = LocalDate.of(2026, 12, 15)
        val table = ExportText.cashFlowTable(listOf(tx()), mapOf(1L to ProfileType.TILL), emptySet(), today, zone)
        val text = ExportText.cashFlowLines(table, "H")
        assertEquals(4, text.count { it == "TODAY" || it == "7 DAYS" || it == "30 DAYS" || it == "THIS MONTH" })
        assertTrue(text.any { it.contains("500.00") })
    }

    @Test fun pagesSplitAndNeverReturnNothing() {
        assertEquals(listOf(2, 2, 1), ExportText.pages(listOf("a", "b", "c", "d", "e"), 2).map { it.size })
        assertEquals(1, ExportText.pages(emptyList(), 5).size)
    }

    @Test fun fileNamesAreDated() {
        assertEquals("seal-ledger-2026-12-16.csv", ExportText.fileName("ledger", "csv", LocalDate.of(2026, 12, 16)))
    }
}
