package com.fitaa.seal.data

data class NetWorthTotals(val assets: Double, val liabilities: Double) {
    val net: Double get() = assets - liabilities
}

data class Suggestion(
    val kind: NetWorthKind,
    val name: String,
    val value: Double,
    val asOf: Long?,
    val caveat: String?
)

data class Explanation(val change: Double, val surplus: Double, val unexplained: Double)

/**
 * NET WORTH in plain words: what you own minus what you owe, RIGHT NOW. A snapshot.
 *   net worth = assets - liabilities
 * Cash flow is a movie (what moved this month). Net worth is a photo (where you stand today).
 * They connect only through the surplus: a surplus should lift net worth by about that much.
 * Whatever is left over is price moves (crypto, stocks) or money you did not log.
 */
object NetWorthMath {
    fun totals(items: List<NetWorthItem>): NetWorthTotals = NetWorthTotals(
        assets = items.filter { it.kind.isAsset }.sumOf { it.value },
        liabilities = items.filter { !it.kind.isAsset }.sumOf { it.value }
    )

    /** Money you could use this week: wallet, till float, cash, bank, savings. */
    fun liquidAssets(items: List<NetWorthItem>): Double =
        items.filter { it.kind.isAsset && it.kind.liquid }.sumOf { it.value }

    /** How many months of essential spending your liquid money would cover. null = no essentials tagged yet. */
    fun monthsOfEssentials(liquid: Double, monthlyEssentials: Double): Double? =
        if (monthlyEssentials <= 0.0) null else liquid / monthlyEssentials

    fun explain(previous: NetWorthSnapshot, currentNet: Double, surplus: Double): Explanation {
        val change = currentNet - (previous.assets - previous.liabilities)
        return Explanation(change, surplus, change - surplus)
    }

    private fun signed(x: Double): String =
        (if (x >= 0) "+" else "-") + DailyTotals.ksh(kotlin.math.abs(x))

    fun describe(e: Explanation): String =
        "Net worth moved ${signed(e.change)} since your last check-in. Your cash-flow surplus over that time was " +
            "${signed(e.surplus)}. The other ${signed(e.unexplained)} comes from things the app cannot see: " +
            "price moves on crypto or stocks, cash you did not log, or values you edited."

    /** Numbers your SMS already carry, offered as one-tap updates. Never applied on their own. */
    fun suggestions(
        wallet: Transaction?,
        till: Transaction?,
        mshwari: Transaction?,
        fuliza: Transaction?
    ): List<Suggestion> = listOfNotNull(
        wallet?.balanceAfter?.let {
            Suggestion(NetWorthKind.MPESA_WALLET, "M-PESA wallet", it, wallet.timestamp, null)
        },
        till?.balanceAfter?.let {
            Suggestion(NetWorthKind.TILL_FLOAT, "Till float", it, till.timestamp, null)
        },
        mshwari?.otherBalance?.let {
            Suggestion(NetWorthKind.SAVINGS, "M-Shwari savings", it, mshwari.timestamp, null)
        },
        fuliza?.otherBalance?.let {
            Suggestion(
                NetWorthKind.FULIZA, "Fuliza outstanding", it, fuliza.timestamp,
                "Fuliza texts show what you owe when you borrow. If you have repaid since, edit it by hand."
            )
        }
    )
}
