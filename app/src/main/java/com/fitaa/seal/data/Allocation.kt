package com.fitaa.seal.data

import kotlin.math.max
import kotlin.math.round

/** One day's suggestion: how much to put in the safe, how much to buy stock with. */
data class AllocationAmounts(val saved: Double, val reinvested: Double, val total: Double)

/** The summary shown in the dashboard and used for projections. */
data class AllocationTotals(val saved: Double, val reinvested: Double, val freeCash: Double)

/** A one-month projection. */
data class AllocationProjected(val savings: Double, val reinvested: Double, val freeCash: Double)

object Allocation {
    fun suggestedForDay(profit: Double, savingsPercent: Int, reinvestPercent: Int): AllocationAmounts {
        if (profit <= 0) return AllocationAmounts(0.0, 0.0, 0.0)
        val s = round(profit * savingsPercent / 100.0 * 100.0) / 100.0
        val r = round(profit * reinvestPercent / 100.0 * 100.0) / 100.0
        return AllocationAmounts(s, r, s + r)
    }

    fun totals(list: List<SetAside>, netProfit: Double): AllocationTotals {
        val s = list.sumOf { it.saved }
        val r = list.sumOf { it.reinvested }
        return AllocationTotals(s, r, netProfit - s - r)
    }

    fun monthlyEstimate(profit: Double, percent: Int): Double =
        max(0.0, profit) * percent / 100.0

    fun projected(current: AllocationTotals, monthlyProfit: Double, savingsPercent: Int, reinvestPercent: Int): AllocationProjected {
        val s = monthlyEstimate(monthlyProfit, savingsPercent)
        val r = monthlyEstimate(monthlyProfit, reinvestPercent)
        return AllocationProjected(
            savings = current.saved + s,
            reinvested = current.reinvested + r,
            freeCash = current.freeCash + (max(0.0, monthlyProfit) - s - r)
        )
    }

    fun share(value: Double, total: Double): Float {
        if (total <= 0.0) return 0f
        return (value / total).toFloat().coerceIn(0f, 1f)
    }
}

object SetAsideBook {
    fun merge(existing: SetAside?, incoming: SetAside): SetAside =
        incoming.copy(id = existing?.id ?: 0L)

    fun upsert(all: List<SetAside>, incoming: SetAside): List<SetAside> {
        val existing = all.firstOrNull { it.profileId == incoming.profileId && it.dayKey == incoming.dayKey }
        val merged = if (existing != null) merge(existing, incoming) else incoming
        return all.filterNot { it.profileId == incoming.profileId && it.dayKey == incoming.dayKey } + merged
    }
}
