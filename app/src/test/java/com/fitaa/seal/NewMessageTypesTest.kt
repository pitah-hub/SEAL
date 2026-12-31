package com.fitaa.seal

import com.fitaa.seal.sms.MessageType
import com.fitaa.seal.sms.SmsParser
import org.junit.Assert.assertEquals
import org.junit.Test

/** Real wording, with made-up codes, names and numbers. */
class NewMessageTypesTest {
    private fun parse(t: String) = SmsParser.parse(SmsParser.classify(t), t)!!

    @Test fun withdrawal() {
        val p = parse("AAAAAAAAA1 Confirmed. On 16/12/26 at 11:11 AM Give Ksh100.00 cash to Test Agent New M-PESA balance is Ksh50.00. You can now access M-PESA via *334#")
        assertEquals(100.0, p.amount!!, 0.001)
        assertEquals("16/12/26", p.date)
        assertEquals("Test Agent", p.counterpartyName)
    }

    @Test fun fulizaRepayment() {
        val p = parse("AAAAAAAAA2\n Confirmed. Ksh 100.00 from your M-PESA has been used to partially pay your outstanding Fuliza M-PESA. Your available Fuliza M-PESA limit is Ksh 99.35. Your M-PESA balance is 0.00.")
        assertEquals(100.0, p.amount!!, 0.001)
        assertEquals(0.0, p.balanceAfter!!, 0.001)
    }

    @Test fun tillTransfer() {
        val p = parse("AAAAAAAAA3 Confirmed. Ksh50.00 sent to jane test doe 0700000000 on 29/10/26 at 3:30 PM. . New Merchant Account Balance is Ksh335.00. Transaction cost, Ksh0.00.")
        assertEquals(MessageType.TILL_TRANSFER_OUT, p.type)
        assertEquals(335.0, p.balanceAfter!!, 0.001)
    }

    @Test fun errorsAreNotices() = listOf(
        "Failed. Insufficient funds in your M-PESA account as well as Fuliza M-PESA to send KSH100.00.",
        "Failed, you have entered the wrong PIN.",
        "Failed. You do not have sufficient funds in your account to perform this transaction."
    ).forEach { assertEquals(MessageType.NOTICE, SmsParser.classify(it)) }
}
