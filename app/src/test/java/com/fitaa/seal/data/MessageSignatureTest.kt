package com.fitaa.seal.data

import org.junit.Assert.assertEquals
import org.junit.Test

class MessageSignatureTest {
    @Test fun codeAndNumbersDoNotChangeTheSignature() {
        val a = "TEST000004 Confirmed. Fuliza M-Pesa amount is Ksh 20.00. Access Fee charged Ksh 0.20."
        val b = "TEST000099 Confirmed. Fuliza M-Pesa amount is Ksh 1,350.00. Access Fee charged Ksh 13.50."
        assertEquals(MessageSignature.of(a), MessageSignature.of(b))
        assertEquals("confirmed. fuliza m-pesa amount is", MessageSignature.of(a))
    }

    @Test fun differentWordingGivesDifferentSignatures() {
        val fuliza = "TEST000004 Confirmed. Fuliza M-Pesa amount is Ksh 20.00."
        val mshwari = "TEST000007 Confirmed.Ksh30.00 transferred from M-Shwari account on 6/2/26"
        assertEquals(false, MessageSignature.of(fuliza) == MessageSignature.of(mshwari))
    }

    @Test fun digestRanksBiggestKindFirstAndKeepsASample() {
        val texts = List(5) { "TEST00000$it Confirmed. Fuliza M-Pesa amount is Ksh 20.00." } +
            listOf("Dear customer, your M-PESA balance request failed.")
        val d = MessageSignature.digest(texts, top = 10)
        assertEquals(6, d.totalMessages)
        assertEquals(2, d.totalKinds)
        assertEquals(5, d.top[0].count)
        assertEquals("confirmed. fuliza m-pesa amount is", d.top[0].signature)
        assertEquals(texts[0], d.top[0].sample)
    }

    @Test fun emptyInputIsEmptyDigest() {
        val d = MessageSignature.digest(emptyList())
        assertEquals(0, d.totalMessages)
        assertEquals(0, d.top.size)
    }
}
