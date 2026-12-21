package com.fitaa.seal.security

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Pure PIN hashing. No Android, so it is unit-tested on the laptop. */
object PinHasher {
    private const val ITERATIONS = 100_000
    private const val KEY_BITS = 256

    fun isValidFormat(pin: String): Boolean = pin.length in 4..6 && pin.all { it.isDigit() }

    fun newSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(pin: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    fun verify(pin: String, salt: ByteArray, expected: ByteArray): Boolean =
        MessageDigest.isEqual(hash(pin, salt), expected)
}

/** Friction on guessing: 5 free tries, then 30 s, 60 s, 90 s ... capped at 5 minutes. */
object LockoutPolicy {
    const val FREE_ATTEMPTS = 5
    private const val STEP_MS = 30_000L
    private const val CAP_MS = 300_000L

    fun lockMillis(totalFailures: Int): Long {
        if (totalFailures < FREE_ATTEMPTS) return 0L
        return minOf(STEP_MS * (totalFailures - FREE_ATTEMPTS + 1), CAP_MS)
    }
}
