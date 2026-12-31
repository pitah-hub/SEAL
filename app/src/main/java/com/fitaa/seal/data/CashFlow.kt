package com.fitaa.seal.data

import java.time.LocalDate
import java.time.ZoneId

enum class FlowScope(val label: String) { TILL("Till"), PERSONAL("Personal"), COMBINED("Combined") }

enum class Period(val label: String) {
    TODAY("Today"), LAST_7_DAYS("7 days"), LAST_30_DAYS("30 days"), THIS_MONTH("This month")
}

data class CashFlowResult(
    val moneyIn: Double,
    val essential: Double,
    val debtServicing: Double,
    val discretionary: Double,
    val untagged: Double,
    val fees: Double,
    val transferRows: Int
) {
    val moneyOut: Double get() = essential + debtServicing + discretionary + untagged + fees
    val surplus: Double get() = moneyIn - moneyOut
}

data class PayeeTotal(val key: String, val name: String, val total: Double, val count: Int)

/**
 * CASH FLOW in plain words: money that moved during a period.
 *   surplus = money in - money out.
 * It answers "what happened this month". It is NOT net worth (what you own minus what you owe).
 * Pure functions, so every rule below is unit-tested.
 */
object CashFlow {
    enum class Direction { IN, OUT, NEUTRAL }

    fun direction(type: TransactionType): Direction = when (type) {
        TransactionType.TILL_RECEIVED,
        TransactionType.PERSONAL_RECEIVED,
        TransactionType.MANUAL_INCOME -> Direction.IN

        TransactionType.SENT_TO_PERSON,
        TransactionType.PAYBILL_PAYMENT,
        TransactionType.TILL_PAYMENT_MADE,
        TransactionType.AIRTIME_PURCHASE,
        TransactionType.MANUAL_EXPENSE,
        TransactionType.WITHDRAWAL -> Direction.OUT

        // Borrowing on Fuliza and moving money between your own accounts are not income or spending.
        TransactionType.FULIZA_DRAW,
        TransactionType.FULIZA_REPAY,
        TransactionType.MSHWARI_TO_MPESA,
        TransactionType.REVERSAL_CONFIRMED -> Direction.NEUTRAL
    }

    private fun inScope(scope: FlowScope, type: ProfileType): Boolean = when (scope) {
        FlowScope.TILL -> type == ProfileType.TILL
        FlowScope.PERSONAL -> type == ProfileType.PERSONAL
        FlowScope.COMBINED -> type == ProfileType.TILL || type == ProfileType.PERSONAL
    }

    fun compute(
        rows: List<Transaction>,
        profileTypes: Map<Long, ProfileType>,
        transferCodes: Set<String>,
        scope: FlowScope
    ): CashFlowResult {
        var moneyIn = 0.0
        var essential = 0.0
        var debt = 0.0
        var discretionary = 0.0
        var untagged = 0.0
        var fees = 0.0
        var transfers = 0

        for (t in rows) {
            val pt = profileTypes[t.profileId] ?: continue
            if (!inScope(scope, pt)) continue
            if (t.status == TransactionStatus.CONFIRMED) continue // reversed away

            // Fuliza's access fee is a cost of borrowing. Every other fee is a plain fee.
            val cost = t.cost ?: 0.0
            if (t.type == TransactionType.FULIZA_DRAW) debt += cost else fees += cost

            // Same code on two of YOUR profiles = you paid yourself. Only the fee is real.
            if (t.source == TxSource.SMS && t.code in transferCodes) {
                transfers++
                continue
            }

            when (direction(t.type)) {
                Direction.IN -> moneyIn += t.amount
                Direction.OUT -> when (t.category) {
                    Category.ESSENTIAL -> essential += t.amount
                    Category.DEBT_SERVICING -> debt += t.amount
                    Category.DISCRETIONARY -> discretionary += t.amount
                    else -> untagged += t.amount
                }
                Direction.NEUTRAL -> Unit
            }
        }
        return CashFlowResult(moneyIn, essential, debt, discretionary, untagged, fees, transfers)
    }

    /** Spending not tagged yet, grouped by payee, biggest first. This is the "tag me" list. */
    fun untaggedPayees(
        rows: List<Transaction>,
        profileTypes: Map<Long, ProfileType>,
        transferCodes: Set<String>,
        scope: FlowScope,
        top: Int
    ): List<PayeeTotal> {
        val spent = rows.filter {
            val pt = profileTypes[it.profileId]
            pt != null && inScope(scope, pt) &&
                it.status != TransactionStatus.CONFIRMED &&
                direction(it.type) == Direction.OUT &&
                (it.category == null || it.category == Category.INCOME) &&
                it.payeeKey != null &&
                !(it.source == TxSource.SMS && it.code in transferCodes)
        }
        return spent.groupBy { it.payeeKey!! }
            .map { (key, list) ->
                PayeeTotal(key, list.firstNotNullOfOrNull { it.counterpartyName } ?: key, list.sumOf { it.amount }, list.size)
            }
            .sortedByDescending { it.total }
            .take(top)
    }
}

object Periods {
    /** [start, end) in epoch millis. End is the start of tomorrow, so "today" includes right now. */
    fun range(period: Period, today: LocalDate, zone: ZoneId): Pair<Long, Long> {
        val startDate = when (period) {
            Period.TODAY -> today
            Period.LAST_7_DAYS -> today.minusDays(6)
            Period.LAST_30_DAYS -> today.minusDays(29)
            Period.THIS_MONTH -> today.withDayOfMonth(1)
        }
        val start = startDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return start to end
    }
}
