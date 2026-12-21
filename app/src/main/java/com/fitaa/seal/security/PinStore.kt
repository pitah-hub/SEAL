package com.fitaa.seal.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import java.util.Base64

sealed class VerifyResult {
    object Ok : VerifyResult()
    object NoPin : VerifyResult()
    data class Wrong(val failures: Int, val lockedForMs: Long) : VerifyResult()
    data class LockedOut(val msLeft: Long) : VerifyResult()
}

/**
 * Stores a salted PBKDF2 hash of the PIN (never the PIN) in the same Keystore-backed
 * encrypted file as the DB passphrase. All functions are BLOCKING: call from Dispatchers.IO.
 * There is no PIN recovery in v1: forgetting it means reinstalling (and rescanning the inbox).
 */
object PinStore {
    private const val PREFS_FILE = "seal_secure_prefs"
    private const val K_SALT = "pin_salt"
    private const val K_HASH = "pin_hash"
    private const val K_LEN = "pin_len"
    private const val K_FAILS = "pin_fails"
    private const val K_LOCKED_UNTIL = "pin_locked_until"

    @Suppress("DEPRECATION")
    private fun prefs(ctx: Context) = EncryptedSharedPreferences.create(
        ctx,
        PREFS_FILE,
        MasterKey.Builder(ctx).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun hasPin(ctx: Context): Boolean = prefs(ctx).contains(K_HASH)

    fun setPin(ctx: Context, pin: String) {
        val salt = PinHasher.newSalt()
        val hash = PinHasher.hash(pin, salt)
        prefs(ctx).edit()
            .putString(K_SALT, Base64.getEncoder().encodeToString(salt))
            .putString(K_HASH, Base64.getEncoder().encodeToString(hash))
            .putInt(K_FAILS, 0)
            .putLong(K_LOCKED_UNTIL, 0L)
            .putInt(K_LEN, pin.length)
            .commit()
    }

    /** null for a PIN set before this was stored: the keypad then needs its OK key. */
    fun pinLength(ctx: Context): Int? = prefs(ctx).getInt(K_LEN, 0).takeIf { it in 4..6 }

    fun verify(ctx: Context, pin: String): VerifyResult {
        val p = prefs(ctx)
        val now = System.currentTimeMillis()
        val lockedUntil = p.getLong(K_LOCKED_UNTIL, 0L)
        if (now < lockedUntil) return VerifyResult.LockedOut(lockedUntil - now)

        val saltText = p.getString(K_SALT, null) ?: return VerifyResult.NoPin
        val hashText = p.getString(K_HASH, null) ?: return VerifyResult.NoPin
        val ok = PinHasher.verify(
            pin,
            Base64.getDecoder().decode(saltText),
            Base64.getDecoder().decode(hashText)
        )
        if (ok) {
            p.edit().putInt(K_FAILS, 0).putLong(K_LOCKED_UNTIL, 0L).commit()
            return VerifyResult.Ok
        }
        val fails = p.getInt(K_FAILS, 0) + 1
        val lock = LockoutPolicy.lockMillis(fails)
        p.edit().putInt(K_FAILS, fails).putLong(K_LOCKED_UNTIL, if (lock > 0) now + lock else 0L).commit()
        return VerifyResult.Wrong(fails, lock)
    }
}
