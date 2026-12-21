package com.fitaa.seal.data

import java.time.Instant
import java.time.ZoneId

/** Everything the Rules and Dashboard screens need about allocation, computed in one place. */
data class AllocationUi(
    val till: Profile? = null,
    val dayKey: String = "",
    val todayProfit: Double = 0.0,
    val last30Profit: Double = 0.0,
    val allTimeProfit: Double = 0.0,
    val totals: AllocationTotals = AllocationTotals(0.0, 0.0, 0.0),
    val todaySetAside: SetAside? = null,
    val pending: RuleChange? = null,
    val balance: BalanceStatus = BalanceStatus(BalanceState.NO_DATA, emptyList(), 0)
)

object AllocationSummary {
    fun build(
        profiles: List<Profile>,
        rows: List<Transaction>,
        transferCodes: Set<String>,
        setAsides: List<SetAside>,
        pending: RuleChange?,
        now: Long,
        zone: ZoneId
    ): AllocationUi {
        val till = profiles.firstOrNull { it.type == ProfileType.TILL } ?: return AllocationUi()
        val types = profiles.associate { it.id to it.type }
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val (dayStart, dayEnd) = Periods.range(Period.TODAY, today, zone)
        val (monthStart, _) = Periods.range(Period.LAST_30_DAYS, today, zone)

        fun profit(list: List<Transaction>): Double =
            CashFlow.compute(list, types, transferCodes, FlowScope.TILL).surplus

        val dayKey = today.toString()
        val tillSetAsides = setAsides.filter { it.profileId == till.id }
        val allTime = profit(rows)
        return AllocationUi(
            till = till,
            dayKey = dayKey,
            todayProfit = profit(rows.filter { it.timestamp in dayStart until dayEnd }),
            last30Profit = profit(rows.filter { it.timestamp >= monthStart }),
            allTimeProfit = allTime,
            totals = Allocation.totals(tillSetAsides, allTime),
            todaySetAside = tillSetAsides.firstOrNull { it.dayKey == dayKey },
            pending = pending?.takeIf { it.profileId == till.id },
            balance = BalanceCheck.status(rows.filter { it.profileId == till.id }, now)
        )
    }
}
