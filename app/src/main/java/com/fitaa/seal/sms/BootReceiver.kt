package com.fitaa.seal.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.fitaa.seal.AppPrefs
import com.fitaa.seal.summary.SummaryScheduler

/** After a restart: bring the listener back unless it was stopped on purpose, and re-arm the daily summary. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext
        try {
            if (AppPrefs.listenerEnabled(app)) {
                ListenerService.start(app)
                Log.d(TAG, "boot completed, listener start requested")
            } else {
                Log.d(TAG, "boot completed, listener was stopped on purpose")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "could not start the listener after boot", t)
        }
        try {
            SummaryScheduler.ensure(app)
        } catch (t: Throwable) {
            Log.e(TAG, "could not re-arm the daily summary", t)
        }
    }

    private companion object {
        const val TAG = "SealBoot"
    }
}
