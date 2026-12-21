package com.fitaa.seal.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PayeeKeyTest {
    @Test fun sentToPersonUsesThePhoneNumber() {
        assertEquals("0700000001", PayeeKey.of(MessageType.SENT_TO_PERSON, "JANE  DOE", "0700000001"))
        assertEquals("jane doe", PayeeKey.of(MessageType.SENT_TO_PERSON, "JANE  DOE", null))
    }

    @Test fun paybillKeepsTheAccountSoRentAndFeesStaySeparate() {
        assertEquals("family bank pesa pap|1234567", PayeeKey.of(MessageType.PAYBILL_PAYMENT, "Family Bank Pesa Pap", "1234567"))
        assertEquals(false, PayeeKey.of(MessageType.PAYBILL_PAYMENT, "Family Bank Pesa Pap", "1234567") ==
            PayeeKey.of(MessageType.PAYBILL_PAYMENT, "Family Bank Pesa Pap", "7654321"))
    }

    @Test fun tillAirtimeAndFuliza() {
        assertEquals("acme test shop", PayeeKey.of(MessageType.TILL_PAYMENT_MADE, "ACME TEST SHOP", null))
        assertEquals("airtime", PayeeKey.of(MessageType.AIRTIME_PURCHASE, null, null))
        assertEquals("fuliza", PayeeKey.of(MessageType.FULIZA_NOTICE, null, null))
    }

    @Test fun receivedMoneyHasNoPayeeKey() {
        assertNull(PayeeKey.of(MessageType.PERSONAL_RECEIVED, "JANE ROE", "0700000002"))
        assertNull(PayeeKey.of(MessageType.TILL_RECEIVED, "JANE ROE", "254700000003"))
    }
}
