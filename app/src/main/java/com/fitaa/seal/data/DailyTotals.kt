package com.fitaa.seal.data

import java.util.Locale

data class DayTotals(val moneyIn: Double, val payments: Int, val lastAt: Long?, val ownTransfers: Int = 0)

/** Pure: today's rows in, today's numbers out. */
object DailyTotals {
    /**
     * Money in = till payments received that were not reversed and were not YOU paying
     * your own till (the same code also sits on your personal profile).
     */
    fun compute(rows: List<Transaction>, transferCodes: Set<String> = emptySet()): DayTotals {
        val received = rows.filter {
            it.type == TransactionType.TILL_RECEIVED && it.status != TransactionStatus.CONFIRMED
        }
        val counted = received.filter { it.code !in transferCodes }
        return DayTotals(
            moneyIn = counted.sumOf { it.amount },
            payments = counted.size,
            lastAt = counted.maxOfOrNull { it.timestamp },
            ownTransfers = received.size - counted.size
        )
    }

    fun ksh(amount: Double): String = "KSh " + String.format(Locale.US, "%,.2f", amount)
}
