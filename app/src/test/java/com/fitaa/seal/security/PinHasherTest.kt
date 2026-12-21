package com.fitaa.seal.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test fun formatRules() {
        assertTrue(PinHasher.isValidFormat("1234"))
        assertTrue(PinHasher.isValidFormat("123456"))
        assertEquals(false, PinHasher.isValidFormat("123"))
        assertEquals(false, PinHasher.isValidFormat("1234567"))
        assertEquals(false, PinHasher.isValidFormat("12a4"))
        assertEquals(false, PinHasher.isValidFormat(""))
    }

    @Test fun correctPinVerifiesAndWrongPinDoesNot() {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash("4821", salt)
        assertTrue(PinHasher.verify("4821", salt, hash))
        assertEquals(false, PinHasher.verify("4822", salt, hash))
    }

    @Test fun differentSaltsGiveDifferentHashes() {
        val h1 = PinHasher.hash("4821", PinHasher.newSalt())
        val h2 = PinHasher.hash("4821", PinHasher.newSalt())
        assertEquals(false, h1.contentEquals(h2))
    }

    @Test fun hashIsNotThePin() {
        val hash = PinHasher.hash("4821", PinHasher.newSalt())
        assertEquals(32, hash.size)
        assertEquals(false, String(hash, Charsets.ISO_8859_1).contains("4821"))
    }

    @Test fun lockoutGrowsAndIsCapped() {
        assertEquals(0L, LockoutPolicy.lockMillis(1))
        assertEquals(0L, LockoutPolicy.lockMillis(4))
        assertEquals(30_000L, LockoutPolicy.lockMillis(5))
        assertEquals(60_000L, LockoutPolicy.lockMillis(6))
        assertEquals(300_000L, LockoutPolicy.lockMillis(14))
        assertEquals(300_000L, LockoutPolicy.lockMillis(500))
    }
}
