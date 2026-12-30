package com.fitaa.seal.summary

import com.fitaa.seal.data.CashFlowResult
import com.fitaa.seal.data.NetWorthTotals
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.YearMonth

class FlowSummaryTest {
    private val flow = CashFlowResult(1000.0, 1200.0, 0.0, 0.0, 0.0, 10.0, 0)

    @Test fun dailyShowsNegativeNet() =
        assertEquals("In KSh 1,000.00. Out KSh 1,210.00. Net -KSh 210.00.", FlowSummary.daily(flow).body)

    @Test fun monthlyIncludesNetWorth() {
        val n = FlowSummary.monthly(YearMonth.of(2026, 12), flow, NetWorthTotals(5000.0, 3000.0))
        assertEquals("December 2026 cash flow", n.title)
        assertEquals(true, n.body.endsWith("Net worth now KSh 2,000.00."))
    }
}
