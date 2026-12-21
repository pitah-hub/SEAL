package com.fitaa.seal.data

import java.time.LocalDate
import java.time.ZoneId

data class DayPoint(val date: LocalDate, val net: Double)

/** Per-day profit (money in minus money out) for the Daily profit chart. Pure. */
object DailySeries {
    fun lastDays(
        rows: List<Transaction>,
        profileTypes: Map<Long, ProfileType>,
        transferCodes: Set<String>,
        scope: FlowScope,
        today: LocalDate,
        zone: ZoneId,
        days: Int = 7
    ): List<DayPoint> = (days - 1 downTo 0).map { back ->
        val d = today.minusDays(back.toLong())
        val start = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val day = rows.filter { it.timestamp in start until end }
        DayPoint(d, CashFlow.compute(day, profileTypes, transferCodes, scope).surplus)
    }
}
