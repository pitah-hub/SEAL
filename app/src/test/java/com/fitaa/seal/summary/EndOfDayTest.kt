package com.fitaa.seal.summary

import com.fitaa.seal.data.AllocationAmounts
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class EndOfDayTest {
    private val zone = ZoneId.of("Africa/Nairobi")
    private fun at(day: Int, hour: Int, minute: Int = 0, second: Int = 0) =
        ZonedDateTime.of(2026, 12, day, hour, minute, second, 0, zone).toInstant().toEpochMilli()

    @Test fun beforeEightFiresToday() {
        assertEquals(at(15, 20), EndOfDay.nextTrigger(at(15, 13, 0), zone))
        assertEquals(at(15, 20), EndOfDay.nextTrigger(at(15, 19, 59, 59), zone))
    }

    @Test fun atOrAfterEightFiresTomorrow() {
        assertEquals(at(16, 20), EndOfDay.nextTrigger(at(15, 20, 0, 0), zone))
        assertEquals(at(16, 20), EndOfDay.nextTrigger(at(15, 21, 30), zone))
    }

    @Test fun monthEndRollsOver() {
        assertEquals(
            ZonedDateTime.of(2027, 1, 1, 20, 0, 0, 0, zone).toInstant().toEpochMilli(),
            EndOfDay.nextTrigger(at(31, 22), zone)
        )
    }

    @Test fun summaryWithPaymentsAndASuggestion() {
        val n = EndOfDay.compose(1200.0, 7, AllocationAmounts(300.0, 60.0, 360.0), alreadySetAside = false, percentsSet = true)
        assertEquals("Today at your till", n.title)
        assertEquals("KSh 1,200 from 7 payments. Suggested set-aside: KSh 360. Open Seal to confirm.", n.body)
    }

    @Test fun onePaymentIsSingular() {
        val n = EndOfDay.compose(5.0, 1, AllocationAmounts(0.0, 0.0, 0.0), alreadySetAside = true, percentsSet = true)
        assertEquals("KSh 5 from 1 payment. Today's set-aside is confirmed.", n.body)
    }

    @Test fun noPaymentsAndNothingToSetAside() {
        val n = EndOfDay.compose(0.0, 0, AllocationAmounts(0.0, 0.0, 0.0), alreadySetAside = false, percentsSet = true)
        assertEquals("No till payments today. Nothing to set aside today.", n.body)
    }

    @Test fun missingPercentagesPointToRules() {
        val n = EndOfDay.compose(100.0, 2, AllocationAmounts(0.0, 0.0, 0.0), alreadySetAside = false, percentsSet = false)
        assertEquals("KSh 100 from 2 payments. Set your savings and reinvestment percentages in Rules.", n.body)
    }
}
