package com.fitaa.seal.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class NetWorthMathTest {
    private fun item(kind: NetWorthKind, v: Double) = NetWorthItem(name = kind.label, kind = kind, value = v)
    private fun near(label: String, expected: Double, actual: Double) =
        assertTrue("$label expected $expected but was $actual", abs(expected - actual) < 1e-9)

    private val items = listOf(
        item(NetWorthKind.MPESA_WALLET, 1000.0),
        item(NetWorthKind.SAVINGS, 14000.0),
        item(NetWorthKind.CRYPTO, 5000.0),
        item(NetWorthKind.OWED_TO_ME, 700.0),
        item(NetWorthKind.FULIZA, 47.42),
        item(NetWorthKind.LOAN, 3000.0)
    )

    @Test fun netWorthIsAssetsMinusLiabilities() {
        val t = NetWorthMath.totals(items)
        near("assets", 20700.0, t.assets)
        near("liabilities", 3047.42, t.liabilities)
        near("net", 17652.58, t.net)
    }

    @Test fun onlyLiquidAssetsCountForTheLiquidityStat() {
        near("liquid", 15000.0, NetWorthMath.liquidAssets(items))   // wallet + savings, not crypto or money owed to me
        near("months", 3.0, NetWorthMath.monthsOfEssentials(15000.0, 5000.0)!!)
        assertNull(NetWorthMath.monthsOfEssentials(15000.0, 0.0))
    }

    @Test fun explainSplitsTheChangeIntoSurplusAndTheRest() {
        val prev = NetWorthSnapshot(takenAt = 1, assets = 10000.0, liabilities = 2000.0)   // net 8000
        val e = NetWorthMath.explain(prev, currentNet = 9500.0, surplus = 1000.0)
        near("change", 1500.0, e.change)
        near("surplus", 1000.0, e.surplus)
        near("unexplained", 500.0, e.unexplained)
        assertTrue(NetWorthMath.describe(e).contains("+KSh 1,500.00"))
        assertTrue(NetWorthMath.describe(e).contains("+KSh 500.00"))
    }

    @Test fun negativeChangesAreSignedProperly() {
        val prev = NetWorthSnapshot(takenAt = 1, assets = 10000.0, liabilities = 0.0)
        val e = NetWorthMath.explain(prev, currentNet = 9000.0, surplus = 200.0)
        assertTrue(NetWorthMath.describe(e).contains("-KSh 1,000.00"))
    }

    private fun tx(type: TransactionType, balance: Double? = null, other: Double? = null, ts: Long = 5) = Transaction(
        profileId = 1, code = "C", type = type, amount = 1.0, date = "", time = "", rawMessage = "",
        balanceAfter = balance, otherBalance = other, timestamp = ts
    )

    @Test fun suggestionsComeFromSmsBalancesAndSkipMissingOnes() {
        val s = NetWorthMath.suggestions(
            wallet = tx(TransactionType.PERSONAL_RECEIVED, balance = 172.58),
            till = null,
            mshwari = tx(TransactionType.MSHWARI_TO_MPESA, other = 14000.5),
            fuliza = tx(TransactionType.FULIZA_DRAW, other = 47.42)
        )
        assertEquals(listOf(NetWorthKind.MPESA_WALLET, NetWorthKind.SAVINGS, NetWorthKind.FULIZA), s.map { it.kind })
        near("wallet", 172.58, s[0].value)
        assertNull(s[0].caveat)
        assertTrue(s[2].caveat!!.contains("repaid"))
    }
}
