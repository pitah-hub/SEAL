package com.fitaa.seal.sms

import com.fitaa.seal.data.ParsingRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeachRuleTest {
    // real till shape with fake name, phone and code (same sample as IngestPlannerTest)
    private val till = "TEST000011 Confirmed.on 8/12/26 at 6:18 PMKSH5.00 received from 254700000003 JANE ROE TEST. New Account balance is KSH7000.00. Transaction cost, KSH0.00.  Receiving payments of Ksh 500 & below in your Lipa na M-PESA till is now FREE!"

    // Neutral text, not an M-Pesa message. It only proves the logic.
    private val unknownA = "Notice: your widget subscription renewed today. Thank you for staying."
    private val unknownB = "Notice: your widget subscription will renew next week."

    private val type = MessageType.AIRTIME_PURCHASE

    @Test fun aGoodRuleIsAccepted() {
        assertNull(TeachRule.validate(type, listOf("widget subscription"), unknownA))
        assertNull(TeachRule.validate(type, listOf("widget subscription", "Thank you for staying"), unknownA))
    }

    @Test fun phraseCountMustBeOneToThree() {
        assertNotNull(TeachRule.validate(type, emptyList(), unknownA))
        val four = listOf("widget subscription", "renewed today", "Thank you for", "your widget")
        assertNotNull(TeachRule.validate(type, four, unknownA))
    }

    @Test fun unknownTypeAndDuplicatePhrasesAreRejected() {
        assertNotNull(TeachRule.validate(MessageType.UNKNOWN, listOf("widget subscription"), unknownA))
        assertNotNull(TeachRule.validate(type, listOf("widget subscription", "widget subscription"), unknownA))
    }

    @Test fun shortAndSingleWordPhrasesAreRejected() {
        assertNotNull(TeachRule.validate(type, listOf("a b c d"), unknownA))      // 7 characters
        assertNotNull(TeachRule.validate(type, listOf("subscription"), unknownA)) // one word
        assertNotNull(TeachRule.validate(MessageType.TILL_RECEIVED, listOf("Confirmed.on"), till))
    }

    @Test fun aPhraseMustBeInTheMessage() {
        assertNotNull(TeachRule.validate(type, listOf("something else entirely"), unknownA))
    }

    @Test fun changingPartsAreRejected() {
        val bad = listOf(
            "received from 254700000003",
            "Ksh 500 & below in your",
            "TEST000011 Confirmed.on",
            "8/12/26 at 6:18 PM"
        )
        for (p in bad) {
            val msg = TeachRule.validate(MessageType.TILL_RECEIVED, listOf(p), till)
            assertNotNull(p, msg)
            assertTrue(p, msg!!.contains("changes between messages"))
        }
    }

    @Test fun anExistingRuleIsNotTaughtTwice() {
        val existing = listOf(SignalRule(type, listOf("widget subscription")))
        assertNotNull(TeachRule.validate(type, listOf("widget subscription"), unknownA, existing))
        assertNull(TeachRule.validate(MessageType.PAYBILL_PAYMENT, listOf("widget subscription"), unknownA, existing))
    }

    @Test fun suggestionsAreRealFixedWordingFromTheMessage() {
        val s = TeachRule.suggest(till)
        assertTrue(s.isNotEmpty())
        assertTrue("received from" in s)
        for (p in s) {
            assertTrue(p, till.contains(p))
            assertTrue(p, p.length >= TeachRule.MIN_PHRASE_CHARS)
            assertFalse(p, TeachRule.containsVariablePart(p))
            assertTrue(p, p.trim().split(Regex("""\s+""")).size >= 2)
        }
    }

    @Test fun impactCountsNewlyRecognisedWaitingMessages() {
        val rule = SignalRule(type, listOf("widget subscription"))
        val i = TeachRule.impact(rule, waiting = listOf(unknownA, unknownB, till), stored = listOf(till))
        assertEquals(2, i.matchesWaiting)
        assertEquals(0, i.conflicts)
        assertNull(TeachRule.refusal(i))
    }

    @Test fun aRuleThatMatchesAlreadyFiledMessagesOfAnotherTypeIsRefused() {
        val rule = SignalRule(MessageType.PERSONAL_RECEIVED, listOf("New Account balance is"))
        val i = TeachRule.impact(rule, waiting = listOf(unknownA), stored = listOf(till))
        assertEquals(1, i.conflicts)
        assertEquals(listOf(MessageType.TILL_RECEIVED), i.conflictTypes)
        assertTrue(TeachRule.refusal(i)!!.contains("till received"))
    }

    @Test fun matchingTheSameTypeIsNotAConflict() {
        val rule = SignalRule(MessageType.TILL_RECEIVED, listOf("Receiving payments of"))
        val i = TeachRule.impact(rule, waiting = listOf(unknownA), stored = listOf(till))
        assertEquals(0, i.conflicts)
        assertEquals(0, i.matchesWaiting)
        assertNotNull(TeachRule.refusal(i)) // matches nothing waiting
    }

    @Test fun phrasesRoundTripThroughStorage() {
        val phrases = listOf("widget subscription", "Thank you for staying")
        assertEquals(phrases, TeachRule.decode(TeachRule.encode(phrases)))
        assertEquals(listOf("a b"), TeachRule.decode(TeachRule.encode(listOf("  a b  ", "  "))))
    }

    @Test fun rowsBecomeRulesAndBadRowsAreSkipped() {
        val good = TeachRule.toRow(type, listOf("widget subscription"))
        assertEquals("{}", good.fieldPattern)
        assertEquals(type.name, good.messageType)
        val rows = listOf(
            good,
            good.copy(isActive = false),
            good.copy(messageType = "NOT_A_TYPE"),
            good.copy(messageType = "UNKNOWN"),
            ParsingRule(messageType = type.name, signalPhrase = "", fieldPattern = "{}")
        )
        val rules = TeachRule.toSignalRules(rows)
        assertEquals(1, rules.size)
        assertEquals(SignalRule(type, listOf("widget subscription")), rules[0])
    }

    @Test fun builtInRulesAlwaysWinOverTaughtOnes() {
        val taught = listOf(SignalRule(MessageType.PERSONAL_RECEIVED, listOf("Receiving payments")))
        assertEquals(MessageType.TILL_RECEIVED, TeachRule.classifyAll(till, taught))
    }

    @Test fun aTaughtRuleRecognisesWhatBuiltInsCannot() {
        val taught = listOf(SignalRule(type, listOf("widget subscription")))
        assertEquals(MessageType.UNKNOWN, SmsParser.classify(unknownA))
        assertEquals(type, TeachRule.classifyAll(unknownA, taught))
        assertEquals(MessageType.UNKNOWN, TeachRule.classifyAll("nothing relevant here at all", taught))
    }
}
