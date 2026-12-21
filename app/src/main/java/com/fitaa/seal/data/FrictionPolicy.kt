package com.fitaa.seal.data

import kotlin.math.ceil

data class Percents(val savings: Int, val reinvest: Int)

sealed interface FrictionDecision {
    object NoChange : FrictionDecision
    object ApplyNow : FrictionDecision
    object RequiresWait : FrictionDecision
    data class Invalid(val reason: String) : FrictionDecision
}

/** Pure rules for changing the percentages. Raising is free, lowering costs a reason and a wait. */
object FrictionPolicy {
    const val MIN_REASON_CHARS = 10
    const val DEBUG_COOL_OFF_MS = 42_000L
    const val RELEASE_COOL_OFF_MS = 24L * 60 * 60 * 1000

    fun coolOffMillis(debuggable: Boolean): Long =
        if (debuggable) DEBUG_COOL_OFF_MS else RELEASE_COOL_OFF_MS

    /** null means valid, otherwise the message to show. */
    fun validate(p: Percents): String? = when {
        p.savings !in 0..100 || p.reinvest !in 0..100 -> "Each percentage must be between 0 and 100."
        p.savings + p.reinvest > 100 -> "Savings and reinvestment cannot add up to more than 100%."
        else -> null
    }

    fun decide(old: Percents, new: Percents): FrictionDecision {
        val problem = validate(new)
        if (problem != null) return FrictionDecision.Invalid(problem)
        if (new == old) return FrictionDecision.NoChange
        
        // If we are moving to 100% total allocation, it's always an increase in commitment
        // regardless of individual values, so we allow it immediately.
        if (new.savings + new.reinvest == 100) return FrictionDecision.ApplyNow

        val lowering = new.savings < old.savings || new.reinvest < old.reinvest
        return if (lowering) FrictionDecision.RequiresWait else FrictionDecision.ApplyNow
    }

    fun reasonOk(reason: String): Boolean = reason.trim().length >= MIN_REASON_CHARS

    fun canConfirm(effectiveAt: Long, now: Long): Boolean = now >= effectiveAt

    fun remainingMillis(effectiveAt: Long, now: Long): Long = maxOf(0L, effectiveAt - now)

    fun formatRemaining(ms: Long): String {
        val total = ceil(maxOf(0L, ms) / 1000.0).toLong()
        val h = total / 3600
        val m = (total % 3600) / 60
        val s = total % 60
        return when {
            h > 0 && m == 0L -> "${h}h"
            h > 0 -> "${h}h ${m}m"
            m > 0 -> "${m}m ${s}s"
            else -> "${s}s"
        }
    }
}
