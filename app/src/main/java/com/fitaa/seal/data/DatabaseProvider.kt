package com.fitaa.seal.data

import android.content.Context
import android.util.Base64
import android.util.Log
import androidx.room.Room
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import java.security.SecureRandom

/**
 * Single door to the encrypted database.
 * Nothing here runs until someone calls get(), and get() is suspend + IO-dispatched,
 * so it can never block the main thread. Callers must decide the message type FIRST
 * and only then ask for the database.
 */
object DatabaseProvider {
    private const val TAG = "SealDb"
    private const val DB_NAME = "seal.db"
    private const val PREFS_FILE = "seal_secure_prefs"
    private const val KEY_PASSPHRASE = "db_passphrase"

    private val lock = Mutex()

    @Volatile
    private var instance: AppDatabase? = null

    suspend fun get(context: Context): AppDatabase {
        instance?.let { return it }
        return lock.withLock {
            instance ?: withContext(Dispatchers.IO) { build(context.applicationContext) }
                .also { instance = it }
        }
    }

    private fun build(appContext: Context): AppDatabase {
        try {
            System.loadLibrary("sqlcipher")
            val passphrase = loadOrCreatePassphrase(appContext)
            val factory = SupportOpenHelperFactory(passphrase) // zeroes its copy after use
            val db = Room.databaseBuilder(appContext, AppDatabase::class.java, DB_NAME)
                .openHelperFactory(factory)
                .build()
            Log.d(TAG, "AppDatabase object built (file actually opens on first query)")
            return db
        } catch (t: Throwable) {
            Log.e(TAG, "DatabaseProvider.build failed", t)
            throw t
        }
    }

    @Suppress("DEPRECATION")
    private fun loadOrCreatePassphrase(ctx: Context): ByteArray {
        val masterKey = MasterKey.Builder(ctx)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val prefs = EncryptedSharedPreferences.create(
            ctx,
            PREFS_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

        val stored = prefs.getString(KEY_PASSPHRASE, null)
        if (stored != null) return Base64.decode(stored, Base64.NO_WRAP)

        // A database file with no passphrase can never be opened. Fail loudly, never
        // quietly mint a new key over an existing file.
        check(!ctx.getDatabasePath(DB_NAME).exists()) {
            "seal.db exists but its passphrase is missing. Uninstall the app to reset."
        }

        val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
        // commit(), not apply(): the key must be on disk before the database is created
        prefs.edit().putString(KEY_PASSPHRASE, Base64.encodeToString(bytes, Base64.NO_WRAP)).commit()
        return bytes
    }
}