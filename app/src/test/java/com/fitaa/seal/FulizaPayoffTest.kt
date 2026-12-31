package com.fitaa.seal

import com.fitaa.seal.data.FulizaPayoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FulizaPayoffTest {
    @Test fun partPayment() =
        assertEquals(FulizaPayoff.Result(2000.0, 1000.0, 0.0), FulizaPayoff.apply(3000.0, 2000.0, 2000.0))

    @Test fun neverPaysMoreThanOwed() =
        assertEquals(FulizaPayoff.Result(500.0, 0.0, 1500.0), FulizaPayoff.apply(500.0, 2000.0, 900.0))

    @Test fun nothingToPay() = assertNull(FulizaPayoff.apply(0.0, 100.0, 50.0))
}
