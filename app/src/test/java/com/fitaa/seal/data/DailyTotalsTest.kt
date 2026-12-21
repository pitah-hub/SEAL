package com.fitaa.seal.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class DailyTotalsTest {
    private fun tx(amount: Double, ts: Long, type: TransactionType = TransactionType.TILL_RECEIVED,
                   status: TransactionStatus = TransactionStatus.NONE) = Transaction(
        profileId = 1, code = "C$ts", type = type, amount = amount,
        date = "", time = "", rawMessage = "", status = status, timestamp = ts
    )

    @Test fun sumsOnlyTillPaymentsThatWereNotReversed() {
        val rows = listOf(
            tx(5.0, 100), tx(10.0, 300),
            tx(500.0, 200, status = TransactionStatus.CONFIRMED),            // reversed: not income
            tx(40.0, 250, type = TransactionType.REVERSAL_CONFIRMED)          // not a payment received
        )
        val t = DailyTotals.compute(rows)
        assertTrue(abs(t.moneyIn - 15.0) < 1e-9)
        assertEquals(2, t.payments)
        assertEquals(300L, t.lastAt)
    }

    @Test fun emptyDayIsZero() {
        val t = DailyTotals.compute(emptyList())
        assertEquals(0.0, t.moneyIn, 0.0)
        assertEquals(0, t.payments)
        assertNull(t.lastAt)
    }

    @Test fun formatsMoneyWithCommasAndTwoDecimals() {
        assertEquals("KSh 5.00", DailyTotals.ksh(5.0))
        assertEquals("KSh 1,250.50", DailyTotals.ksh(1250.5))
        assertEquals("KSh 12,345,678.00", DailyTotals.ksh(12345678.0))
    }
}
