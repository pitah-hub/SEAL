package com.fitaa.seal.summary

import com.fitaa.seal.data.CashFlowResult
import com.fitaa.seal.data.DailyTotals
import com.fitaa.seal.data.NetWorthTotals
import java.time.YearMonth
import java.time.ZoneId

/** Pure text for the personal and monthly notifications. */
object FlowSummary {
    private fun ksh(x: Double) = (if (x < 0) "-" else "") + DailyTotals.ksh(kotlin.math.abs(x))

    /** [start, end) of a calendar month in epoch millis. */
    fun monthRange(month: YearMonth, zone: ZoneId): Pair<Long, Long> =
        month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli() to
            month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun daily(f: CashFlowResult) = SummaryNotice(
        "Today on your personal line",
        "In ${ksh(f.moneyIn)}. Out ${ksh(f.moneyOut)}. Net ${ksh(f.surplus)}."
    )

    /** netWorth is what is recorded now, not at month end. null = nothing recorded. */
    fun monthly(month: YearMonth, f: CashFlowResult, netWorth: NetWorthTotals?): SummaryNotice {
        val name = month.month.name.lowercase().replaceFirstChar { it.uppercase() }
        val worth = netWorth?.let { "Net worth now ${ksh(it.net)}." } ?: "No net worth items recorded."
        return SummaryNotice(
            "$name ${month.year} cash flow",
            "Income ${ksh(f.moneyIn)}. Outflow ${ksh(f.moneyOut)}. Net ${ksh(f.surplus)}. $worth"
        )
    }
}
