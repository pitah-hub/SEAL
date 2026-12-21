package com.fitaa.seal.sms

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.provider.Telephony
import android.util.Log
import com.fitaa.seal.data.DatabaseProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Order is the whole point:
 *   1. sender gate   (no DB)
 *   2. classify      (no DB)
 *   3. needsDatabase (no DB)
 *   4. DB, off the main thread, inside goAsync()
 *   5. a saved TILL_RECEIVED row posts the payment notification (live messages only)
 * The message body is never logged.
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
        if (parts.isNullOrEmpty()) {
            Log.w(TAG, "SMS_RECEIVED with no message parts")
            return
        }

        val pid = android.os.Process.myPid()
        val sender = parts[0].originatingAddress
        val receivedAt = parts[0].timestampMillis
        val body = StringBuilder()
        parts.forEach { body.append(it.messageBody ?: "") }
        val text = body.toString()

        // 1. sender gate
        val isDebug = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val verdict = SenderGate.check(sender, isDebug)
        if (verdict == SenderGate.Verdict.IGNORED) {
            // Cheap and DB-free: if an ignored text still looks like M-Pesa, say so loudly.
            val looksLike = SmsParser.classify(text)
            if (looksLike != MessageType.UNKNOWN) {
                Log.w(TAG, "pid=$pid IGNORED sender=$sender but the text looks like $looksLike. Add this sender?")
            } else {
                Log.d(TAG, "pid=$pid IGNORED sender=$sender length=${text.length}")
            }
            return
        }

        // 2. classify
        val type = SmsParser.classify(text)

        // 3. does this type need the database at all?
        if (!IngestPlanner.needsDatabase(type)) {
            Log.d(TAG, "pid=$pid sender=$sender verdict=$verdict type=$type (recognised, not saved yet)")
            return
        }

        // 4. only now touch the database
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val db = DatabaseProvider.get(appContext)
                val result = MessageIngestor.ingest(db, sender, text, type, receivedAt)
                Log.d(TAG, "pid=$pid sender=$sender verdict=$verdict type=$type result=$result")

                // 5. a new till payment, seen live: tell the owner
                if (result is IngestResult.Saved && type == MessageType.TILL_RECEIVED) {
                    val parsed = SmsParser.parse(type, text)
                    val amount = parsed?.amount
                    if (amount != null) {
                        PaymentNotifier.notifyReceived(appContext, result.id, amount, parsed.counterpartyName)
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "pid=$pid ingest FAILED type=$type", t)
            } finally {
                pending?.finish()
            }
        }
    }

    private companion object {
        const val TAG = "SealSms"
    }
}
