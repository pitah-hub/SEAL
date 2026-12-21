package com.fitaa.seal.summary

import com.fitaa.seal.data.AllocationAmounts
import com.fitaa.seal.sms.PaymentNotice
import java.time.Instant
import java.time.ZoneId

data class SummaryNotice(val title: String, val body: String)

object EndOfDay {
    const val HOUR = 20

    /** Today at 20:00 local time, or tomorrow at 20:00 when that moment has already passed. */
    fun nextTrigger(now: Long, zone: ZoneId, hour: Int = HOUR): Long {
        val nowAt = Instant.ofEpochMilli(now).atZone(zone)
        var at = nowAt.toLocalDate().atTime(hour, 0).atZone(zone)
        if (!at.isAfter(nowAt)) at = at.toLocalDate().plusDays(1).atTime(hour, 0).atZone(zone)
        return at.toInstant().toEpochMilli()
    }

    fun compose(
        moneyIn: Double,
        payments: Int,
        suggested: AllocationAmounts,
        alreadySetAside: Boolean,
        percentsSet: Boolean
    ): SummaryNotice {
        val first = if (payments == 0) {
            "No till payments today."
        } else {
            "${PaymentNotice.amountText(moneyIn)} from $payments payment${if (payments == 1) "" else "s"}."
        }
        val second = when {
            alreadySetAside -> "Today's set-aside is confirmed."
            !percentsSet -> "Set your savings and reinvestment percentages in Rules."
            suggested.total <= 0.0 -> "Nothing to set aside today."
            else -> "Suggested set-aside: ${PaymentNotice.amountText(suggested.total)}. Open Seal to confirm."
        }
        return SummaryNotice("Today at your till", "$first $second")
    }
}
