package com.fitaa.seal.sms

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fitaa.seal.MainActivity

/** Posts "KSh 500 from Jane R." Only the live receiver calls this, never the inbox scan. */
object PaymentNotifier {
    private const val TAG = "SealNotify"
    private const val CHANNEL_ID = "seal_payments"

    @SuppressLint("MissingPermission") // areNotificationsEnabled() covers POST_NOTIFICATIONS
    fun notifyReceived(context: Context, rowId: Long, amount: Double, name: String?) {
        try {
            val nm = NotificationManagerCompat.from(context)
            if (!nm.areNotificationsEnabled()) return
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Payments", NotificationManager.IMPORTANCE_DEFAULT)
            )
            val open = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(PaymentNotice.text(amount, name))
                .setContentText("Till payment")
                .setAutoCancel(true)
                .setContentIntent(open)
                .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .build()
            nm.notify(2000 + (rowId % 1_000_000L).toInt(), n)
        } catch (t: Throwable) {
            Log.e(TAG, "payment notification failed", t)
        }
    }
}
