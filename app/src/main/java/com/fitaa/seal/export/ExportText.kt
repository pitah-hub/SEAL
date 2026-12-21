package com.fitaa.seal.export

import com.fitaa.seal.data.CashFlow
import com.fitaa.seal.data.CashFlowResult
import com.fitaa.seal.data.FlowScope
import com.fitaa.seal.data.Period
import com.fitaa.seal.data.Periods
import com.fitaa.seal.data.ProfileType
import com.fitaa.seal.data.Transaction
import com.fitaa.seal.data.TransactionStatus
import com.fitaa.seal.data.TxDescribe
import com.fitaa.seal.data.TxSource
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class CashFlowLine(val period: String, val scope: String, val result: CashFlowResult)

/** Text for CSV and PDF exports. Pure, so every column is tested. */
object ExportText {
    private val CSV_DANGER = setOf('=', '+', '-', '@', '\t', '\r')
    private val HHMM = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private const val LEDGER_FORMAT = "%-10s %-8s %-10s %-26s %13s %8s"

    /** Quotes a field when needed, and defuses text a spreadsheet would run as a formula. */
    fun csvField(s: String?): String {
        if (s.isNullOrEmpty()) return ""
        val safe = if (s[0] in CSV_DANGER) "'$s" else s
        val needsQuotes = safe.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"" + safe.replace("\"", "\"\"") + "\"" else safe
    }

    fun amount(x: Double): String = String.format(Locale.US, "%.2f", x)
    fun money(x: Double): String = String.format(Locale.US, "%,.2f", x)

    private fun fit(s: String, n: Int): String = if (s.length <= n) s else s.take(n - 1) + "."

    private fun whenParts(t: Transaction, zone: ZoneId): Pair<String, String> =
        if (t.timestamp > 0L) {
            val z = Instant.ofEpochMilli(t.timestamp).atZone(zone)
            z.toLocalDate().toString() to z.format(HHMM)
        } else {
            t.date to t.time
        }

    private fun isOwn(t: Transaction, codes: Set<String>) = t.source == TxSource.SMS && t.code in codes

    fun ledgerCsv(
        rows: List<Transaction>,
        profileNames: Map<Long, String>,
        transferCodes: Set<String>,
        zone: ZoneId
    ): String {
        val sb = StringBuilder()
        sb.append("Date,Time,Code,Type,Direction,Amount (KES),Fee (KES),Balance after (KES),")
        sb.append("Counterparty,Category,Profile,Own transfer,Reversed,Note\n")
        for (t in rows.sortedBy { it.timestamp }) {
            val (d, tm) = whenParts(t, zone)
            val fields = listOf(
                csvField(d),
                csvField(tm),
                csvField(t.code),
                t.type.name,
                CashFlow.direction(t.type).name,
                amount(t.amount),
                t.cost?.let { amount(it) } ?: "",
                t.balanceAfter?.let { amount(it) } ?: "",
                csvField(t.counterpartyName),
                TxDescribe.categoryLabel(t),
                csvField(profileNames[t.profileId]),
                if (isOwn(t, transferCodes)) "yes" else "no",
                if (t.status == TransactionStatus.CONFIRMED) "yes" else "no",
                csvField(t.note)
            )
            sb.append(fields.joinToString(",")).append('\n')
        }
        return sb.toString()
    }

    fun ledgerLine(t: Transaction, transferCodes: Set<String>, zone: ZoneId): String {
        val (d, tm) = whenParts(t, zone)
        val own = isOwn(t, transferCodes)
        val sign = when (CashFlow.direction(t.type)) {
            CashFlow.Direction.IN -> "+"
            CashFlow.Direction.OUT -> "-"
            CashFlow.Direction.NEUTRAL -> ""
        }
        val title = if (own) "Own transfer (not counted)" else TxDescribe.title(t)
        val amt = if (own) "-" else sign + money(t.amount)
        val fee = t.cost?.let { money(it) } ?: ""
        val code = if (t.source == TxSource.MANUAL) "manual" else t.code
        return String.format(Locale.US, LEDGER_FORMAT, fit(d, 10), fit(tm, 8), fit(code, 10), fit(title, 26), amt, fee)
    }

    fun ledgerLines(
        rows: List<Transaction>,
        transferCodes: Set<String>,
        zone: ZoneId,
        heading: String,
        maxRows: Int
    ): List<String> {
        val shown = rows.sortedByDescending { it.timestamp }.take(maxRows).sortedBy { it.timestamp }
        val out = ArrayList<String>()
        out.add(heading)
        if (rows.size > shown.size) {
            out.add("Showing the latest ${shown.size} of ${rows.size} rows. The CSV has everything.")
        }
        out.add("")
        out.add(String.format(Locale.US, LEDGER_FORMAT, "Date", "Time", "Code", "Description", "Amount", "Fee"))
        out.add("-".repeat(80))
        for (t in shown) out.add(ledgerLine(t, transferCodes, zone))
        if (shown.isEmpty()) out.add("No transactions in this range.")
        return out
    }

    fun cashFlowTable(
        rows: List<Transaction>,
        profileTypes: Map<Long, ProfileType>,
        transferCodes: Set<String>,
        today: LocalDate,
        zone: ZoneId
    ): List<CashFlowLine> {
        val out = ArrayList<CashFlowLine>()
        for (p in Period.values()) {
            val (s, e) = Periods.range(p, today, zone)
            val slice = rows.filter { it.timestamp >= s && it.timestamp < e }
            for (sc in FlowScope.values()) {
                out.add(CashFlowLine(p.label, sc.label, CashFlow.compute(slice, profileTypes, transferCodes, sc)))
            }
        }
        return out
    }

    fun cashFlowCsv(table: List<CashFlowLine>): String {
        val sb = StringBuilder()
        sb.append("Period,View,Money in,Essential,Debt servicing,Discretionary,Untagged,Fees,Money out,Surplus,Own transfers left out\n")
        for (l in table) {
            val r = l.result
            sb.append(
                listOf(
                    csvField(l.period), csvField(l.scope),
                    amount(r.moneyIn), amount(r.essential), amount(r.debtServicing),
                    amount(r.discretionary), amount(r.untagged), amount(r.fees),
                    amount(r.moneyOut), amount(r.surplus), r.transferRows.toString()
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }

    fun cashFlowLines(table: List<CashFlowLine>, heading: String): List<String> {
        val out = ArrayList<String>()
        out.add(heading)
        out.add("Own transfers between your lines are left out. Untagged spending is shown separately.")
        out.add("")
        var last = ""
        for (l in table) {
            if (l.period != last) {
                if (last.isNotEmpty()) out.add("")
                out.add(l.period.uppercase())
                last = l.period
            }
            val r = l.result
            out.add(
                String.format(
                    Locale.US, "  %-9s in %14s   out %14s   net %14s",
                    l.scope, money(r.moneyIn), money(r.moneyOut), money(r.surplus)
                )
            )
            out.add(
                "    essential ${money(r.essential)}, debt ${money(r.debtServicing)}, fun ${money(r.discretionary)}, " +
                    "untagged ${money(r.untagged)}, fees ${money(r.fees)}"
            )
        }
        return out
    }

    fun pages(lines: List<String>, perPage: Int): List<List<String>> {
        require(perPage >= 1)
        return if (lines.isEmpty()) listOf(emptyList()) else lines.chunked(perPage)
    }

    fun fileName(slug: String, ext: String, date: LocalDate): String = "seal-$slug-$date.$ext"
}
