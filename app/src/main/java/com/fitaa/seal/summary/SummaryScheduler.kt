package com.fitaa.seal.summary

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.fitaa.seal.AppPrefs
import com.fitaa.seal.MainActivity
import com.fitaa.seal.data.Allocation
import com.fitaa.seal.data.CashFlow
import com.fitaa.seal.data.DailyTotals
import com.fitaa.seal.data.DatabaseProvider
import com.fitaa.seal.data.FlowScope
import com.fitaa.seal.data.NetWorthMath
import com.fitaa.seal.data.Period
import com.fitaa.seal.data.Periods
import com.fitaa.seal.data.ProfileType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** One inexact alarm a day. Inexact needs no special permission, so it can arrive a few minutes late. */
object SummaryScheduler {
    private const val REQUEST = 4001

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, REQUEST, Intent(ctx, SummaryReceiver::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun arm(ctx: Context, now: Long = System.currentTimeMillis()) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val at = EndOfDay.nextTrigger(now, ZoneId.systemDefault())
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending(ctx))
    }

    fun cancel(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java)?.cancel(pending(ctx))
    }

    /** Matches the alarm to the setting. Safe to call as often as you like. */
    fun ensure(ctx: Context) {
        if (AppPrefs.summaryEnabled(ctx)) arm(ctx) else cancel(ctx)
    }
}

class SummaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (!AppPrefs.summaryEnabled(app)) return
        SummaryScheduler.arm(app) // tomorrow first, so a failure below never stops the next one
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                SummaryNotifier.post(app)
            } catch (t: Throwable) {
                Log.e("SealSummary", "summary failed", t)
            } finally {
                pending.finish()
            }
        }
    }
}

object SummaryNotifier {
    private const val CHANNEL_ID = "seal_summary"

    /** Builds today's till summary and posts it. Returns a short result line. */
    @SuppressLint("MissingPermission") // areNotificationsEnabled() covers POST_NOTIFICATIONS
    suspend fun post(ctx: Context): String = withContext(Dispatchers.IO) {
        val db = DatabaseProvider.get(ctx)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val (start, end) = Periods.range(Period.TODAY, today, zone)
        val profiles = db.profileDao().getAll().filter { it.type != ProfileType.TEST }
        val till = profiles.firstOrNull { it.type == ProfileType.TILL } ?: return@withContext "No till profile yet."
        val types = profiles.associate { it.id to it.type }
        val codes = db.reportDao().transferCodes().toSet()
        val rows = db.transactionDao().betweenAll(start, end)
        val day = DailyTotals.compute(rows.filter { it.profileId == till.id }, codes)
        val profit = CashFlow.compute(rows, types, codes, FlowScope.TILL).surplus
        val suggested = Allocation.suggestedForDay(profit, till.savingsPercent, till.reinvestPercent)
        val done = db.allocationDao().findSetAside(till.id, today.toString()) != null
        val notice = EndOfDay.compose(day.moneyIn, day.payments, suggested, done, till.savingsPercent + till.reinvestPercent > 0)

        val nm = NotificationManagerCompat.from(ctx)
        if (!nm.areNotificationsEnabled()) return@withContext "Notifications are off for Seal."
        ctx.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Daily summary", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(notice.title)
            .setContentText(notice.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notice.body))
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(3000, n)

        val personal = CashFlow.compute(rows, types, codes, FlowScope.PERSONAL)
        show(ctx, nm, 3001, FlowSummary.daily(personal), open)

        // Last month, once. Sent at the first 8 PM summary that has not reported it yet.
        val last = YearMonth.from(today).minusMonths(1)
        val prefs = ctx.getSharedPreferences("seal_summary", Context.MODE_PRIVATE)
        if (prefs.getString("month_sent", null) != last.toString()) {
            val (from, to) = FlowSummary.monthRange(last, zone)
            val month = CashFlow.compute(db.transactionDao().betweenAll(from, to), types, codes, FlowScope.COMBINED)
            val items = db.extrasDao().netWorthItems()
            val worth = if (items.isEmpty()) null else NetWorthMath.totals(items)
            show(ctx, nm, 3002, FlowSummary.monthly(last, month, worth), open)
            prefs.edit().putString("month_sent", last.toString()).apply()
        }
        "Summary sent."
    }

    @SuppressLint("MissingPermission")
    private fun show(ctx: Context, nm: NotificationManagerCompat, id: Int, notice: SummaryNotice, open: PendingIntent) {
        val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(notice.title)
            .setContentText(notice.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(notice.body))
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        nm.notify(id, n)
    }
}
