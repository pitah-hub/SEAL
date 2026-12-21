package com.fitaa.seal

import android.content.Context

/** Small non-secret settings. The PIN and database key live in PinStore and DatabaseProvider, not here. */
object AppPrefs {
    private const val FILE = "seal_prefs"
    private fun p(ctx: Context) = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun healthShownAt(ctx: Context): Long = p(ctx).getLong("health_shown_at", 0L)
    fun setHealthShownAt(ctx: Context, v: Long) = p(ctx).edit().putLong("health_shown_at", v).apply()

    fun batteryGuideDone(ctx: Context): Boolean = p(ctx).getBoolean("battery_guide_done", false)
    fun setBatteryGuideDone(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("battery_guide_done", v).apply()

    fun fingerprintEnabled(ctx: Context): Boolean = p(ctx).getBoolean("fingerprint_enabled", false)
    fun setFingerprintEnabled(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("fingerprint_enabled", v).apply()

    // The 8 PM till summary. Off until you switch it on in Settings.
    fun summaryEnabled(ctx: Context): Boolean = p(ctx).getBoolean("summary_enabled", false)
    fun setSummaryEnabled(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("summary_enabled", v).apply()

    // True unless you pressed Stop. The boot receiver only restarts the listener when this is true.
    fun listenerEnabled(ctx: Context): Boolean = p(ctx).getBoolean("listener_enabled", true)
    fun setListenerEnabled(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("listener_enabled", v).apply()

    fun autoScanOnOpen(ctx: Context): Boolean = p(ctx).getBoolean("auto_scan_on_open", true)
    fun setAutoScanOnOpen(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("auto_scan_on_open", v).apply()
}
