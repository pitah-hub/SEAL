package com.fitaa.seal.sms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PaymentNoticeTest {
    @Test fun wholeAmountsHaveNoDecimals() {
        assertEquals("KSh 500", PaymentNotice.amountText(500.0))
        assertEquals("KSh 5", PaymentNotice.amountText(5.0))
        assertEquals("KSh 12,345", PaymentNotice.amountText(12345.0))
    }

    @Test fun fractionalAmountsKeepTwoDecimals() {
        assertEquals("KSh 1,250.50", PaymentNotice.amountText(1250.5))
        assertEquals("KSh 99.99", PaymentNotice.amountText(99.99))
    }

    @Test fun nameIsFirstNamePlusNextInitial() {
        assertEquals("Jane R.", PaymentNotice.shortName("JANE ROE TEST"))
        assertEquals("Jane R.", PaymentNotice.shortName("  jane   roe "))
        assertEquals("Esther W.", PaymentNotice.shortName("ESTHER WANGARI KAMAU"))
    }

    @Test fun singleWordNameHasNoInitial() {
        assertEquals("Esther", PaymentNotice.shortName("ESTHER"))
    }

    @Test fun missingNameGivesNull() {
        assertNull(PaymentNotice.shortName(null))
        assertNull(PaymentNotice.shortName("   "))
    }

    @Test fun fullLine() {
        assertEquals("KSh 500 from Jane R.", PaymentNotice.text(500.0, "JANE ROE TEST"))
        assertEquals("KSh 20", PaymentNotice.text(20.0, null))
    }
}
