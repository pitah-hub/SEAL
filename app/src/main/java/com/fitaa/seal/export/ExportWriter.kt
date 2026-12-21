package com.fitaa.seal.export

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.fitaa.seal.data.AppDatabase
import com.fitaa.seal.data.Period
import com.fitaa.seal.data.Periods
import com.fitaa.seal.data.ProfileType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

enum class ExportRange(val label: String) { LAST_30("30 days"), THIS_MONTH("This month"), ALL("All time") }

enum class ExportKind(val label: String, val slug: String, val ext: String) {
    LEDGER_CSV("Ledger CSV", "ledger", "csv"),
    LEDGER_PDF("Ledger PDF", "ledger", "pdf"),
    CASH_CSV("Cash flow CSV", "cashflow", "csv"),
    CASH_PDF("Cash flow PDF", "cashflow", "pdf")
}

object ExportWriter {
    private const val PDF_ROWS = 1500
    private const val LINES_PER_PAGE = 56

    suspend fun write(ctx: Context, db: AppDatabase, uri: Uri, kind: ExportKind, range: ExportRange): String =
        withContext(Dispatchers.IO) {
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val profiles = db.profileDao().getAll().filter { it.type != ProfileType.TEST }
            val types = profiles.associate { it.id to it.type }
            val names = profiles.associate { it.id to (it.businessName ?: it.type.name) }
            val codes = db.reportDao().transferCodes().toSet()
            val endOfToday = Periods.range(Period.TODAY, today, zone).second

            val isLedger = kind == ExportKind.LEDGER_CSV || kind == ExportKind.LEDGER_PDF
            val start: Long
            val end: Long
            if (isLedger) {
                start = when (range) {
                    ExportRange.ALL -> 0L
                    ExportRange.LAST_30 -> Periods.range(Period.LAST_30_DAYS, today, zone).first
                    ExportRange.THIS_MONTH -> Periods.range(Period.THIS_MONTH, today, zone).first
                }
                end = if (range == ExportRange.ALL) Long.MAX_VALUE else endOfToday
            } else {
                start = Period.values().minOf { Periods.range(it, today, zone).first }
                end = endOfToday
            }
            val rows = db.transactionDao().betweenAll(start, end)

            when (kind) {
                ExportKind.LEDGER_CSV -> {
                    writeText(ctx, uri, ExportText.ledgerCsv(rows, names, codes, zone))
                    "Saved ${rows.size} rows."
                }
                ExportKind.LEDGER_PDF -> {
                    val heading = "Seal ledger: ${range.label}, made $today"
                    writePdf(ctx, uri, ExportText.ledgerLines(rows, codes, zone, heading, PDF_ROWS))
                    "Saved a PDF of ${minOf(rows.size, PDF_ROWS)} rows."
                }
                ExportKind.CASH_CSV -> {
                    writeText(ctx, uri, ExportText.cashFlowCsv(ExportText.cashFlowTable(rows, types, codes, today, zone)))
                    "Saved the cash flow table."
                }
                ExportKind.CASH_PDF -> {
                    val table = ExportText.cashFlowTable(rows, types, codes, today, zone)
                    writePdf(ctx, uri, ExportText.cashFlowLines(table, "Seal cash flow, made $today"))
                    "Saved the cash flow PDF."
                }
            }
        }

    private fun writeText(ctx: Context, uri: Uri, text: String) {
        val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Could not open the file")
        // The byte order mark makes Excel read names with accents correctly.
        out.use { it.write(("\uFEFF" + text).toByteArray(Charsets.UTF_8)) }
    }

    private fun writePdf(ctx: Context, uri: Uri, lines: List<String>) {
        val pages = ExportText.pages(lines, LINES_PER_PAGE)
        val doc = PdfDocument()
        try {
            val paint = Paint().apply {
                typeface = Typeface.MONOSPACE
                textSize = 8f
                color = Color.BLACK
            }
            pages.forEachIndexed { index, pageLines ->
                val info = PdfDocument.PageInfo.Builder(595, 842, index + 1).create()
                val page = doc.startPage(info)
                var y = 50f
                for (line in pageLines) {
                    page.canvas.drawText(line, 40f, y, paint)
                    y += 13f
                }
                page.canvas.drawText("Seal   page ${index + 1} of ${pages.size}", 40f, 810f, paint)
                doc.finishPage(page)
            }
            val out = ctx.contentResolver.openOutputStream(uri, "wt") ?: error("Could not open the file")
            out.use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
    }
}
