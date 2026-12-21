package com.fitaa.seal.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * Regression suite built from REAL M-Pesa message shapes. Names, phone numbers,
 * account numbers and codes are replaced with fake values, the wording, spacing
 * and punctuation are untouched. Add every new real sample here.
 */
class FieldsTest {

    // 1. personal received, from a bank/paybill-style sender
    private val received1 = "TEST000001 Confirmed.You have received Ksh100.00 from KCB 1 501901 on 11/3/26 at 9:21 AM New M-PESA balance is Ksh100.00.  Separate personal and business funds through Pochi la Biashara on *334#."
    // 2. sent to a person (double space inside the name is real)
    private val sent2 = "TEST000002 Confirmed. Ksh80.00 sent to JANE  DOE 0700000001 on 3/3/26 at 8:14 AM. New M-PESA balance is Ksh172.58. Transaction cost, Ksh0.00.  Amount you can transact within the day is 499,920.00. Earn interest daily on Ziidi MMF,Dial *334#"
    // 3. paid at a till as the customer (period after the name, no space before "New")
    private val paid3 = "TEST000003 Confirmed. Ksh20.00 paid to ACME TEST SHOP. on 3/3/26 at 6:03 PM.New M-PESA balance is Ksh102.58. Transaction cost, Ksh0.00. Amount you can transact within the day is 499,850.00. Save frequent Tills for quick payment on M-PESA app https://bit.ly/mpesalnk"
    // 4. Fuliza notice: no transaction date or time, only a due date
    private val fuliza4 = "TEST000004 Confirmed. Fuliza M-Pesa amount is Ksh 20.00. Access Fee charged Ksh 0.20. Total Fuliza M-Pesa outstanding amount is Ksh47.42 due on 01/04/26. To check daily charges, Dial *234*0#OK Select Query Charges"
    // 5. personal received from a person
    private val received5 = "TEST000005 Confirmed.You have received Ksh50.00 from JANE  ROE 0700000002 on 11/2/26 at 9:18 PM  New M-PESA balance is Ksh50.00. Earn interest daily on Ziidi MMF,Dial *334#"
    // 6 and 9. paybill payments
    private val paybill6 = "TEST000006 Confirmed. Ksh25.00 sent to Family Bank Pesa Pap for account 1234567 on 10/2/26 at 8:21 AM New M-PESA balance is Ksh0.00. Transaction cost, Ksh0.00.Amount you can transact within the day is 499,975.00. Save frequent paybills for quick payment on M-PESA app https://bit.ly/mpesalnk"
    private val paybill9 = "TEST000009 Confirmed. Ksh30.00 sent to Family Bank Pesa Pap for account 1234567 on 18/3/26 at 5:53 PM New M-PESA balance is Ksh0.00. Transaction cost, Ksh0.00.Amount you can transact within the day is 499,935.00. Save frequent paybills for"
    // 7. M-Shwari transfer (stray dot in "Ksh.0.00", comma in the M-Shwari balance)
    private val mshwari7 = "TEST000007 Confirmed.Ksh30.00 transferred from M-Shwari account on 6/2/26 at 8:42 AM. M-Shwari balance is Ksh14,000.50 .M-PESA balance is Ksh30.00 .Transaction cost Ksh.0.00"
    // 8. airtime (lowercase "confirmed", no space before "New")
    private val airtime8 = "TEST000008 confirmed.You bought Ksh5.00 of airtime on 17/3/26 at 1:30 PM.New M-PESA balance is Ksh0.00. Transaction cost, Ksh0.00. Amount you can transact within the day is 499,995.00. Start Investing today with Ziidi MMF & earn daily. Dial *334#."
    // SYNTHETIC: sample 2 edited so amounts are over 1,000 (commas). Not a real message.
    private val synthetic = "TEST000010 Confirmed. Ksh1,250.00 sent to JANE  DOE 0700000001 on 3/3/26 at 8:14 AM. New M-PESA balance is Ksh2,172.58. Transaction cost, Ksh7.00."
    // 10. REAL TILL-RECEIVED shape: "Confirmed.on" and "PMKSH5.00" are glued, phone has no "+",
    //     name ends with a period, balance has no thousands comma, promo mentions "Ksh 500"
    private val till10 = "TEST000011 Confirmed.on 8/12/26 at 6:18 PMKSH5.00 received from 254700000003 JANE ROE TEST. New Account balance is KSH7000.00. Transaction cost, KSH0.00.  Receiving payments of Ksh 500 & below in your Lipa na M-PESA till is now FREE!"
    // 11. REAL reversal-failed notice (Safaricom no longer reverses KES 10 and below)
    private val reversalFailed11 = "Dear customer, reversal request of TEST000011 has failed. We are no longer processing reversal of KES 10 and below."
    // a non-M-Pesa text (sender LUDO_AI in the real log)
    private val junk = "Win big today! Open the app to claim your free bonus coins before they expire tonight."

    private fun near(label: String, expected: Double, actual: Double?) =
        assertTrue("$label expected $expected but was $actual", actual != null && abs(expected - actual) < 1e-9)

    @Test fun classifiesEverySample() {
        assertEquals(MessageType.PERSONAL_RECEIVED, SmsParser.classify(received1))
        assertEquals(MessageType.SENT_TO_PERSON, SmsParser.classify(sent2))
        assertEquals(MessageType.TILL_PAYMENT_MADE, SmsParser.classify(paid3))
        assertEquals(MessageType.FULIZA_NOTICE, SmsParser.classify(fuliza4))
        assertEquals(MessageType.PERSONAL_RECEIVED, SmsParser.classify(received5))
        assertEquals(MessageType.PAYBILL_PAYMENT, SmsParser.classify(paybill6))
        assertEquals(MessageType.MSHWARI_TRANSFER, SmsParser.classify(mshwari7))
        assertEquals(MessageType.AIRTIME_PURCHASE, SmsParser.classify(airtime8))
        assertEquals(MessageType.PAYBILL_PAYMENT, SmsParser.classify(paybill9))
        assertEquals(MessageType.UNKNOWN, SmsParser.classify(junk))
        assertEquals(MessageType.TILL_RECEIVED, SmsParser.classify(till10))
        assertEquals(MessageType.REVERSAL_FAILED, SmsParser.classify(reversalFailed11))
    }

    @Test fun tillReceivedRealShape() {
        val t = MessageType.TILL_RECEIVED
        assertEquals("TEST000011", Fields.code(till10))
        assertEquals("8/12/26", Fields.date(till10))
        assertEquals("6:18 PM", Fields.time(till10)) // not "6:18 PMK..."
        near("amount", 5.0, Fields.amount(t, till10)) // the "Ksh 500" in the promo is ignored
        near("balance", 7000.0, Fields.balance(t, till10))
        near("cost", 0.0, Fields.cost(till10))
        assertEquals(Counterparty("JANE ROE TEST", "254700000003"), Fields.counterparty(t, till10))
    }

    @Test fun parseTillReceived() {
        val p = SmsParser.parse(MessageType.TILL_RECEIVED, till10)!!
        assertEquals("TEST000011", p.code)
        assertEquals("JANE ROE TEST", p.counterpartyName)
        assertEquals("254700000003", p.counterpartyPhone)
        assertEquals("8/12/26", p.date)
        assertEquals("6:18 PM", p.time)
        near("amount", 5.0, p.amount)
        near("balance", 7000.0, p.balanceAfter)
        assertNull(p.originalCode)
    }

    @Test fun parseReversalFailedPointsBackToOriginal() {
        val p = SmsParser.parse(MessageType.REVERSAL_FAILED, reversalFailed11)!!
        assertEquals("TEST000011", p.originalCode)
        assertNull(p.code)
        assertNull(p.amount)
    }

    @Test fun parseAcceptsSupportedSamplesAndRejectsOthers() {
        assertEquals(
            MessageType.PERSONAL_RECEIVED,
            SmsParser.parse(MessageType.PERSONAL_RECEIVED, received1)?.type
        )
        assertNull(SmsParser.parse(MessageType.REVERSAL_CONFIRMED, "anything"))
        assertNull(SmsParser.parse(MessageType.TILL_RECEIVED, "received from nothing useful New Account balance"))
    }

    @Test fun personalReceivedFromBank() {
        val t = MessageType.PERSONAL_RECEIVED
        assertEquals("TEST000001", Fields.code(received1))
        assertEquals("11/3/26", Fields.date(received1))
        assertEquals("9:21 AM", Fields.time(received1))
        near("amount", 100.0, Fields.amount(t, received1))
        near("balance", 100.0, Fields.balance(t, received1))
        assertNull(Fields.cost(received1))
        assertEquals(Counterparty("KCB 1", "501901"), Fields.counterparty(t, received1))
    }

    @Test fun personalReceivedFromPerson() {
        val t = MessageType.PERSONAL_RECEIVED
        assertEquals("9:18 PM", Fields.time(received5))
        near("amount", 50.0, Fields.amount(t, received5))
        assertEquals(Counterparty("JANE ROE", "0700000002"), Fields.counterparty(t, received5))
    }

    @Test fun sentToPerson() {
        val t = MessageType.SENT_TO_PERSON
        assertEquals("3/3/26", Fields.date(sent2))
        assertEquals("8:14 AM", Fields.time(sent2))
        near("amount", 80.0, Fields.amount(t, sent2))
        near("balance", 172.58, Fields.balance(t, sent2))
        near("cost", 0.0, Fields.cost(sent2))
        assertEquals(Counterparty("JANE DOE", "0700000001"), Fields.counterparty(t, sent2))
    }

    @Test fun paidAtTill() {
        val t = MessageType.TILL_PAYMENT_MADE
        assertEquals("6:03 PM", Fields.time(paid3))
        near("amount", 20.0, Fields.amount(t, paid3))
        near("balance", 102.58, Fields.balance(t, paid3))
        assertEquals(Counterparty("ACME TEST SHOP", null), Fields.counterparty(t, paid3))
    }

    @Test fun paybill() {
        val t = MessageType.PAYBILL_PAYMENT
        near("amount", 25.0, Fields.amount(t, paybill6))
        near("balance", 0.0, Fields.balance(t, paybill6))
        near("cost", 0.0, Fields.cost(paybill6))
        assertEquals("10/2/26", Fields.date(paybill6))
        assertEquals(Counterparty("Family Bank Pesa Pap", "1234567"), Fields.counterparty(t, paybill6))
        assertEquals("5:53 PM", Fields.time(paybill9))
        assertEquals("18/3/26", Fields.date(paybill9))
    }

    @Test fun airtime() {
        val t = MessageType.AIRTIME_PURCHASE
        assertEquals("TEST000008", Fields.code(airtime8))
        assertEquals("17/3/26", Fields.date(airtime8))
        assertEquals("1:30 PM", Fields.time(airtime8))
        near("amount", 5.0, Fields.amount(t, airtime8))
        near("balance", 0.0, Fields.balance(t, airtime8))
    }

    @Test fun dueDateIsNotATransactionDate() {
        assertEquals("TEST000004", Fields.code(fuliza4))
        assertNull(Fields.date(fuliza4))
        assertNull(Fields.time(fuliza4))
    }

    @Test fun strayDotInCost() {
        assertEquals("6/2/26", Fields.date(mshwari7))
        near("cost", 0.0, Fields.cost(mshwari7))
    }

    @Test fun thousandsCommas() {
        val t = MessageType.SENT_TO_PERSON
        near("amount", 1250.0, Fields.amount(t, synthetic))
        near("balance", 2172.58, Fields.balance(t, synthetic))
        near("cost", 7.0, Fields.cost(synthetic))
    }
}
