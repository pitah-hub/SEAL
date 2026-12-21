package com.fitaa.seal.data

import kotlin.math.abs

/** One step in the till balance chain: what the balance should be, and what the text said. */
data class BalanceLink(val code: String, val timestamp: Long, val expected: Double, val actual: Double) {
    val difference: Double get() = actual - expected
    val isGap: Boolean get() = abs(difference) > BalanceCheck.TOLERANCE
}

enum class BalanceState { RECONCILED, MISMATCH, NO_DATA }

data class BalanceStatus(val state: BalanceState, val gaps: List<BalanceLink>, val checked: Int) {
    val label: String
        get() = when (state) {
            BalanceState.RECONCILED -> "Reconciled"
            BalanceState.MISMATCH -> "Mismatch ${gaps.size}"
            BalanceState.NO_DATA -> "No data"
        }
}

/**
 * Checks the till's own balance chain: each text's balance should equal the previous balance
 * plus the payment, minus the fee. A difference means a missed text, or money that left the till
 * (a withdrawal or a send, which are not parsed yet). Pass only TILL profile rows.
 */
object BalanceCheck {
    const val TOLERANCE = 0.01
    const val DAY_MS = 86_400_000L

    private fun expectedAfter(prev: Double, t: Transaction, costDeducted: Boolean): Double =
        prev + t.amount - (if (costDeducted) (t.cost ?: 0.0) else 0.0)

    private fun fits(prev: Double, t: Transaction, costDeducted: Boolean): Boolean {
        val balance = t.balanceAfter ?: return false
        return abs(balance - expectedAfter(prev, t, costDeducted)) <= TOLERANCE
    }

    fun links(rows: List<Transaction>, costDeducted: Boolean = true): List<BalanceLink> {
        val chain = rows
            .filter { it.type == TransactionType.TILL_RECEIVED && it.balanceAfter != null }
            .sortedWith(compareBy<Transaction> { it.timestamp }.thenBy { it.id })
        val out = ArrayList<BalanceLink>()
        var prev: Double? = null
        for ((_, group) in chain.groupBy { it.timestamp }) {
            val left = group.toMutableList()
            while (left.isNotEmpty()) {
                val p = prev
                val next = if (p == null) {
                    left.first()
                } else {
                    (left.firstOrNull { fits(p, it, costDeducted) } ?: left.first())
                }
                left.remove(next)
                if (p != null) {
                    out += BalanceLink(next.code, next.timestamp, expectedAfter(p, next, costDeducted), next.balanceAfter!!)
                }
                prev = next.balanceAfter
            }
        }
        return out
    }

    /** Only the links that do not add up. */
    fun verify(rows: List<Transaction>, costDeducted: Boolean = true): List<BalanceLink> =
        links(rows, costDeducted).filter { it.isGap }

    fun status(rows: List<Transaction>, now: Long, windowDays: Int = 7, costDeducted: Boolean = true): BalanceStatus {
        val since = now - windowDays * DAY_MS
        val inWindow = links(rows, costDeducted).filter { it.timestamp >= since }
        val gaps = inWindow.filter { it.isGap }
        val state = when {
            inWindow.isEmpty() -> BalanceState.NO_DATA
            gaps.isEmpty() -> BalanceState.RECONCILED
            else -> BalanceState.MISMATCH
        }
        return BalanceStatus(state, gaps, inWindow.size)
    }
}
