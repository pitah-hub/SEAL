package com.fitaa.seal.sms

import com.fitaa.seal.sms.SenderGate.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test

class SenderGateTest {
    @Test fun mpesaInAnyFormatIsAllowed() {
        assertEquals(Verdict.ALLOWED, SenderGate.check("MPESA", false))
        assertEquals(Verdict.ALLOWED, SenderGate.check("mpesa", false))
        assertEquals(Verdict.ALLOWED, SenderGate.check("M-PESA", true))
    }

    @Test fun reversalNoticesComeFromTheirOwnSender() {
        assertEquals(Verdict.ALLOWED, SenderGate.check("REVERSAL", false))
        assertEquals(Verdict.ALLOWED, SenderGate.check("Reversal", true))
    }

    @Test fun otherSendersAreIgnored() {
        assertEquals(Verdict.IGNORED, SenderGate.check("Okoa Jahazi", false))
        assertEquals(Verdict.IGNORED, SenderGate.check("Safaricom", false))
        assertEquals(Verdict.IGNORED, SenderGate.check("SAFARICOM", true))
        assertEquals(Verdict.IGNORED, SenderGate.check("LUDO_AI", true))
        assertEquals(Verdict.IGNORED, SenderGate.check(null, true))
        assertEquals(Verdict.IGNORED, SenderGate.check("  ", true))
    }

    @Test fun testLinesOnlyPassInDebugBuilds() {
        assertEquals(Verdict.ALLOWED_DEBUG_ONLY, SenderGate.check("+254103476958", true))
        assertEquals(Verdict.ALLOWED_DEBUG_ONLY, SenderGate.check("+254110280346", true))
        assertEquals(Verdict.IGNORED, SenderGate.check("+254103476958", false))
        assertEquals(Verdict.IGNORED, SenderGate.check("+254110280346", false))
    }
}
