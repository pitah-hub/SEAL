package com.fitaa.seal.sms

import com.fitaa.seal.data.ProfileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IngestPlannerTest {
    // real till shape with fake name, phone and code
    private val till = "TEST000011 Confirmed.on 8/12/26 at 6:18 PMKSH5.00 received from 254700000003 JANE ROE TEST. New Account balance is KSH7000.00. Transaction cost, KSH0.00.  Receiving payments of Ksh 500 & below in your Lipa na M-PESA till is now FREE!"
    private val brokenTill = "received from nothing useful New Account balance"
    private val personal = "TEST000001 Confirmed.You have received Ksh100.00 from KCB 1 501901 on 11/3/26 at 9:21 AM New M-PESA balance is Ksh100.00."

    private val profileIds = mapOf(
        ProfileType.TILL to listOf(7L),
        ProfileType.PERSONAL to listOf(8L)
    )

    @Test fun onlyUnknownAndTillReceivedNeedTheDatabase() {
        assertTrue(IngestPlanner.needsDatabase(MessageType.UNKNOWN))
        assertTrue(IngestPlanner.needsDatabase(MessageType.TILL_RECEIVED))
        for (t in MessageType.entries) {
            if (t != MessageType.UNKNOWN && t != MessageType.TILL_RECEIVED && IngestPlanner.targetProfileType(t) == null) {
                assertEquals("$t", false, IngestPlanner.needsDatabase(t))
            }
        }
    }

    @Test fun unknownIsQuarantined() {
        assertEquals(IngestPlan.Quarantine("no matching rule"), IngestPlanner.plan(MessageType.UNKNOWN, "hello", emptyMap()))
    }

    @Test fun tillWithExactlyOneTillProfileIsSaved() {
        val plan = IngestPlanner.plan(MessageType.TILL_RECEIVED, till, profileIds)
        assertTrue("plan was $plan", plan is IngestPlan.Save)
        plan as IngestPlan.Save
        assertEquals(7L, plan.profileId)
        assertEquals("TEST000011", plan.parsed.code)
    }

    @Test fun tillWithNoProfileIsQuarantined() {
        assertEquals(IngestPlan.Quarantine("no till profile yet"), IngestPlanner.plan(MessageType.TILL_RECEIVED, till, emptyMap()))
    }

    @Test fun tillWithSeveralProfilesIsQuarantined() {
        val multi = mapOf(ProfileType.TILL to listOf(1L, 2L))
        assertEquals(
            IngestPlan.Quarantine("several till profiles, cannot tell which one"),
            IngestPlanner.plan(MessageType.TILL_RECEIVED, till, multi)
        )
    }

    @Test fun tillMissingFieldsIsQuarantinedNotDropped() {
        val plan = IngestPlanner.plan(MessageType.TILL_RECEIVED, brokenTill, profileIds)
        assertEquals(IngestPlan.Quarantine("TILL_RECEIVED recognised but a required field was missing"), plan)
    }

    @Test fun otherTypesAreLogOnly() {
        // REVERSAL_FAILED is not a transaction type, so it should be LogOnly
        assertEquals(IngestPlan.LogOnly(MessageType.REVERSAL_FAILED), IngestPlanner.plan(MessageType.REVERSAL_FAILED, "x", profileIds))
    }
}
