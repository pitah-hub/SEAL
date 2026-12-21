package com.fitaa.seal.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AllocationTest {
    private val delta = 0.001

    private fun sa(day: String, saved: Double, reinvested: Double, id: Long = 0, at: Long = 1L, profile: Long = 1L) =
        SetAside(id = id, profileId = profile, dayKey = day, saved = saved, reinvested = reinvested, confirmedAt = at)

    @Test
    fun suggestion_is_percent_of_positive_profit() {
        val s = Allocation.suggestedForDay(1000.0, 30, 20)
        assertEquals(300.0, s.saved, delta)
        assertEquals(200.0, s.reinvested, delta)
        assertEquals(500.0, s.total, delta)
    }

    @Test
    fun losing_day_suggests_nothing() {
        val s = Allocation.suggestedForDay(-250.0, 30, 20)
        assertEquals(0.0, s.saved, delta)
        assertEquals(0.0, s.reinvested, delta)
    }

    @Test
    fun zero_percent_suggests_nothing() {
        val s = Allocation.suggestedForDay(1000.0, 0, 0)
        assertEquals(0.0, s.total, delta)
    }

    @Test
    fun suggestion_rounds_to_cents() {
        val s = Allocation.suggestedForDay(333.33, 33, 0)
        assertEquals(110.0, s.saved, delta)
    }

    @Test
    fun totals_and_free_cash() {
        val list = listOf(sa("2026-12-01", 300.0, 200.0), sa("2026-12-02", 100.0, 50.0))
        val t = Allocation.totals(list, 5000.0)
        assertEquals(400.0, t.saved, delta)
        assertEquals(250.0, t.reinvested, delta)
        assertEquals(4350.0, t.freeCash, delta)
    }

    @Test
    fun free_cash_can_be_negative_when_profit_is_lower_than_set_asides() {
        val t = Allocation.totals(listOf(sa("2026-12-01", 300.0, 200.0)), 100.0)
        assertEquals(-400.0, t.freeCash, delta)
    }

    @Test
    fun no_set_asides_means_free_cash_is_all_profit() {
        val t = Allocation.totals(emptyList(), 1234.5)
        assertEquals(0.0, t.saved, delta)
        assertEquals(1234.5, t.freeCash, delta)
    }

    @Test
    fun monthly_estimate_uses_positive_profit_only() {
        assertEquals(3000.0, Allocation.monthlyEstimate(10_000.0, 30), delta)
        assertEquals(0.0, Allocation.monthlyEstimate(-10_000.0, 30), delta)
    }

    @Test
    fun projection_adds_one_month_to_current_totals() {
        val t = AllocationTotals(saved = 400.0, reinvested = 250.0, freeCash = 4350.0)
        val p = Allocation.projected(t, 10_000.0, 30, 20)
        assertEquals(3400.0, p.savings, delta)
        assertEquals(2250.0, p.reinvested, delta)
        assertEquals(9350.0, p.freeCash, delta)
    }

    @Test
    fun share_is_clamped_between_zero_and_one() {
        assertEquals(0f, Allocation.share(10.0, 0.0), 0.0001f)
        assertEquals(0f, Allocation.share(-5.0, 100.0), 0.0001f)
        assertEquals(0.25f, Allocation.share(25.0, 100.0), 0.0001f)
        assertEquals(1f, Allocation.share(500.0, 100.0), 0.0001f)
    }

    @Test
    fun confirming_the_same_day_twice_does_not_double_count() {
        val once = SetAsideBook.upsert(emptyList(), sa("2026-12-15", 300.0, 200.0))
        val twice = SetAsideBook.upsert(once, sa("2026-12-15", 300.0, 200.0))
        assertEquals(1, twice.size)
        val t = Allocation.totals(twice, 1000.0)
        assertEquals(300.0, t.saved, delta)
        assertEquals(200.0, t.reinvested, delta)
    }

    @Test
    fun reconfirming_a_day_replaces_the_amounts_and_keeps_the_row_id() {
        val first = SetAsideBook.upsert(emptyList(), sa("2026-12-15", 300.0, 200.0, id = 7))
        val second = SetAsideBook.upsert(first, sa("2026-12-15", 450.0, 300.0, id = 0, at = 99L))
        assertEquals(1, second.size)
        assertEquals(7L, second[0].id)
        assertEquals(450.0, second[0].saved, delta)
        assertEquals(99L, second[0].confirmedAt)
    }

    @Test
    fun a_different_day_or_profile_adds_a_new_row() {
        val a = SetAsideBook.upsert(emptyList(), sa("2026-12-15", 1.0, 1.0))
        val b = SetAsideBook.upsert(a, sa("2026-12-16", 1.0, 1.0))
        val c = SetAsideBook.upsert(b, sa("2026-12-16", 1.0, 1.0, profile = 2L))
        assertEquals(3, c.size)
        assertTrue(c.map { it.dayKey to it.profileId }.toSet().size == 3)
    }

    @Test
    fun merge_with_no_existing_row_gets_a_fresh_id() {
        assertEquals(0L, SetAsideBook.merge(null, sa("2026-12-15", 1.0, 1.0, id = 55)).id)
    }
}
