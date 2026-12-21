package com.fitaa.seal.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrictionPolicyTest {
    private fun p(s: Int, r: Int) = Percents(s, r)

    @Test
    fun raising_both_applies_now() {
        assertEquals(FrictionDecision.ApplyNow, FrictionPolicy.decide(p(10, 10), p(20, 15)))
    }

    @Test
    fun raising_one_with_other_unchanged_applies_now() {
        assertEquals(FrictionDecision.ApplyNow, FrictionPolicy.decide(p(10, 10), p(30, 10)))
        assertEquals(FrictionDecision.ApplyNow, FrictionPolicy.decide(p(10, 10), p(10, 40)))
    }

    @Test
    fun first_setup_from_zero_applies_now() {
        assertEquals(FrictionDecision.ApplyNow, FrictionPolicy.decide(p(0, 0), p(30, 20)))
    }

    @Test
    fun lowering_either_requires_wait() {
        assertEquals(FrictionDecision.RequiresWait, FrictionPolicy.decide(p(30, 20), p(25, 20)))
        assertEquals(FrictionDecision.RequiresWait, FrictionPolicy.decide(p(30, 20), p(30, 0)))
    }

    @Test
    fun mixed_raise_and_lower_requires_wait() {
        assertEquals(FrictionDecision.RequiresWait, FrictionPolicy.decide(p(10, 10), p(20, 5)))
    }

    @Test
    fun unchanged_is_no_change() {
        assertEquals(FrictionDecision.NoChange, FrictionPolicy.decide(p(10, 10), p(10, 10)))
    }

    @Test
    fun invalid_values_are_rejected() {
        assertTrue(FrictionPolicy.decide(p(10, 10), p(-1, 10)) is FrictionDecision.Invalid)
        assertTrue(FrictionPolicy.decide(p(10, 10), p(101, 0)) is FrictionDecision.Invalid)
        assertTrue(FrictionPolicy.decide(p(10, 10), p(60, 41)) is FrictionDecision.Invalid)
        assertTrue(FrictionPolicy.decide(p(10, 10), p(10, 101)) is FrictionDecision.Invalid)
    }

    @Test
    fun boundary_values_are_valid() {
        assertEquals(FrictionDecision.ApplyNow, FrictionPolicy.decide(p(10, 10), p(100, 0)))
        assertEquals(FrictionDecision.ApplyNow, FrictionPolicy.decide(p(10, 10), p(60, 40)))
    }

    @Test
    fun reason_needs_ten_real_characters() {
        assertFalse(FrictionPolicy.reasonOk("123456789"))
        assertTrue(FrictionPolicy.reasonOk("1234567890"))
        assertFalse(FrictionPolicy.reasonOk("   short   "))
        assertTrue(FrictionPolicy.reasonOk("  ten chars!  "))
    }

    @Test
    fun cool_off_depends_on_build_type() {
        assertEquals(42_000L, FrictionPolicy.coolOffMillis(true))
        assertEquals(86_400_000L, FrictionPolicy.coolOffMillis(false))
    }

    @Test
    fun confirm_unlocks_exactly_at_effective_time() {
        assertFalse(FrictionPolicy.canConfirm(1000L, 999L))
        assertTrue(FrictionPolicy.canConfirm(1000L, 1000L))
        assertTrue(FrictionPolicy.canConfirm(1000L, 5000L))
    }

    @Test
    fun remaining_never_goes_negative() {
        assertEquals(600L, FrictionPolicy.remainingMillis(1000L, 400L))
        assertEquals(0L, FrictionPolicy.remainingMillis(1000L, 5000L))
    }

    @Test
    fun remaining_time_is_formatted_for_people() {
        assertEquals("0s", FrictionPolicy.formatRemaining(0L))
        assertEquals("42s", FrictionPolicy.formatRemaining(42_000L))
        assertEquals("42s", FrictionPolicy.formatRemaining(41_001L))
        assertEquals("1m 30s", FrictionPolicy.formatRemaining(90_000L))
        assertEquals("23h 59m", FrictionPolicy.formatRemaining(86_399_000L))
        assertEquals("24h", FrictionPolicy.formatRemaining(86_400_000L))
    }
}
