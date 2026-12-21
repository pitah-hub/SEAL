package com.fitaa.seal.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceCheckTest {
    private val delta = 0.001
    private val day = BalanceCheck.DAY_MS

    private fun tx(
        code: String,
        ts: Long,
        amount: Double,
        balance: Double?,
        cost: Double? = 0.0,
        type: TransactionType = TransactionType.TILL_RECEIVED,
        id: Long = 0
    ) = Transaction(
        id = id,
        profileId = 1,
        code = code,
        type = type,
        amount = amount,
        date = "1/1/26",
        time = "1:00 PM",
        balanceAfter = balance,
        cost = cost,
        rawMessage = "",
        timestamp = ts
    )

    @Test
    fun clean_chain_has_no_gaps() {
        val rows = listOf(
            tx("A", 1000, 5.0, 7000.0),
            tx("B", 2000, 100.0, 7100.0),
            tx("C", 3000, 50.0, 7150.0)
        )
        assertEquals(2, BalanceCheck.links(rows).size)
        assertTrue(BalanceCheck.verify(rows).isEmpty())
    }

    @Test
    fun a_missing_text_shows_one_gap_and_does_not_cascade() {
        val rows = listOf(
            tx("A", 1000, 5.0, 7000.0),
            tx("B", 2000, 100.0, 7100.0),
            tx("C", 3000, 50.0, 7000.0), // 7100 + 50 should be 7150
            tx("D", 4000, 10.0, 7010.0)  // consistent with C's balance again
        )
        val gaps = BalanceCheck.verify(rows)
        assertEquals(1, gaps.size)
        assertEquals("C", gaps[0].code)
        assertEquals(7150.0, gaps[0].expected, delta)
        assertEquals(7000.0, gaps[0].actual, delta)
        assertEquals(-150.0, gaps[0].difference, delta)
    }

    @Test
    fun fee_is_taken_off_by_default() {
        val rows = listOf(
            tx("A", 1000, 5.0, 7000.0),
            tx("B", 2000, 1000.0, 7994.5, cost = 5.5)
        )
        assertTrue(BalanceCheck.verify(rows).isEmpty())
        val flipped = BalanceCheck.verify(rows, costDeducted = false)
        assertEquals(1, flipped.size)
        assertEquals(-5.5, flipped[0].difference, delta)
    }

    @Test
    fun unsorted_input_is_ordered_by_time() {
        val a = tx("A", 1000, 5.0, 7000.0)
        val b = tx("B", 2000, 100.0, 7100.0)
        val c = tx("C", 3000, 50.0, 7150.0)
        assertTrue(BalanceCheck.verify(listOf(c, a, b)).isEmpty())
    }

    @Test
    fun same_timestamp_rows_are_ordered_by_the_balance_chain() {
        val first = tx("A", 1000, 10.0, 1000.0, id = 1)
        val x = tx("X", 2000, 100.0, 1100.0, id = 5) // really first of the pair
        val y = tx("Y", 2000, 50.0, 1150.0, id = 4)  // really second, but has the lower id
        assertTrue(BalanceCheck.verify(listOf(first, x, y)).isEmpty())
    }

    @Test
    fun rows_without_a_balance_or_of_other_types_are_ignored() {
        val rows = listOf(
            tx("A", 1000, 5.0, 7000.0),
            tx("N", 1500, 20.0, null),
            tx("R", 1600, 30.0, 1.0, type = TransactionType.REVERSAL_CONFIRMED),
            tx("B", 2000, 100.0, 7100.0)
        )
        assertTrue(BalanceCheck.verify(rows).isEmpty())
        assertEquals(1, BalanceCheck.links(rows).size)
    }

    @Test
    fun half_a_cent_is_tolerated_but_two_cents_is_a_gap() {
        val ok = listOf(tx("A", 1000, 5.0, 7000.0), tx("B", 2000, 100.0, 7100.005))
        val bad = listOf(tx("A", 1000, 5.0, 7000.0), tx("B", 2000, 100.0, 7100.02))
        assertTrue(BalanceCheck.verify(ok).isEmpty())
        assertEquals(1, BalanceCheck.verify(bad).size)
    }

    @Test
    fun status_is_mismatch_when_a_gap_is_inside_the_last_7_days() {
        val now = 100 * day
        val rows = listOf(
            tx("A", now - 3 * day, 5.0, 1000.0),
            tx("B", now - 2 * day, 100.0, 5000.0)
        )
        val s = BalanceCheck.status(rows, now)
        assertEquals(BalanceState.MISMATCH, s.state)
        assertEquals(1, s.gaps.size)
        assertEquals(1, s.checked)
        assertEquals("Mismatch 1", s.label)
    }

    @Test
    fun status_ignores_gaps_older_than_7_days() {
        val now = 100 * day
        val rows = listOf(
            tx("A", now - 20 * day, 5.0, 1000.0),
            tx("B", now - 19 * day, 100.0, 5000.0), // old gap
            tx("C", now - 1 * day, 10.0, 5010.0)    // clean, recent
        )
        val s = BalanceCheck.status(rows, now)
        assertEquals(BalanceState.RECONCILED, s.state)
        assertEquals(1, s.checked)
        assertEquals("Reconciled", s.label)
    }

    @Test
    fun status_is_no_data_when_nothing_can_be_checked_recently() {
        val now = 100 * day
        assertEquals(BalanceState.NO_DATA, BalanceCheck.status(emptyList(), now).state)
        assertEquals(BalanceState.NO_DATA, BalanceCheck.status(listOf(tx("A", now - day, 5.0, 100.0)), now).state)
        val old = listOf(tx("A", now - 30 * day, 5.0, 100.0), tx("B", now - 29 * day, 5.0, 105.0))
        assertEquals(BalanceState.NO_DATA, BalanceCheck.status(old, now).state)
    }
}
