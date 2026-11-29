package com.wateen.android.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import com.wateen.android.WateenApp
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.tr
import java.time.LocalDate
import kotlinx.coroutines.launch
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Daily local reminders (UNCalendarNotificationTrigger on the iPhone): the
 * wind-down reminder 30 minutes before bedtime. Each fire posts and books the
 * next day, so the time follows changes to the alarm or sleep need.
 */
object Reminders {
    const val WIND_DOWN = "wateen.winddown"

    private val ctx get() = WateenApp.ctx
    private val am get() = ctx.getSystemService(AlarmManager::class.java)

    private fun intent(id: String) = PendingIntent.getBroadcast(ctx, id.hashCode(),
        Intent(ctx, ReminderReceiver::class.java).putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Minutes after midnight for the wind-down reminder: bedtime (wake − need − 15 min to fall asleep) − 30 min. */
    fun windDownMinutes(): Int {
        val wake = SleepPlanner.wakeMinutes()
        var m = (wake - (S.sleepNeed * 60).toInt() - 15 - 30) % 1440
        if (m < 0) m += 1440
        return m
    }

    fun syncWindDown() {
        val am = am ?: return
        am.cancel(intent(WIND_DOWN))
        if (!S.windDownReminder) return
        val m = windDownMinutes()
        val now = ZonedDateTime.now(Fmt.zone)
        var at = ZonedDateTime.of(LocalDate.now(Fmt.zone), LocalTime.of(m / 60, m % 60), Fmt.zone)
        if (!at.isAfter(now)) at = at.plusDays(1)
        // Inexact is fine for a nudge, and needs no exact-alarm permission.
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toInstant().toEpochMilli(), intent(WIND_DOWN))
    }

    fun fire(id: String) {
        when (id) {
            WIND_DOWN -> {
                Notifications.post(WIND_DOWN, tr("Time to wind down"),
                    tr("Lights low, screens away. Bed in 30 minutes for %@ of sleep before you wake.", Fmt.durationHours(S.sleepNeed)))
                syncWindDown()
            }
        }
    }

    fun syncAll() { syncWindDown(); DailyReport.schedule() }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        if (id == DailyReport.ALARM_ID) {
            // Keeps the process alive while the report uploads.
            val pending = goAsync()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                try { DailyReport.fire() } finally { pending.finish() }
            }
        } else Reminders.fire(id)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) { if (intent.action == Intent.ACTION_BOOT_COMPLETED) Reminders.syncAll() }
}

/** Asks for notification permission (Android 13+); calls back with the answer. */
@Composable
fun rememberNotificationAsk(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return { if (Notifications.allowed) onResult(true) else launcher.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
}
