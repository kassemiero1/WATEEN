package com.wateen.android.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.wateen.android.R
import com.wateen.android.WateenApp
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.tr
import com.wateen.core.analytics.RecoveryScore
import com.wateen.core.analytics.SleepNight
import com.wateen.core.time.Date

/** Local notifications. Nothing is sent from a server. */
object Notifications {
    const val CHANNEL_GENERAL = "general"
    const val CHANNEL_ALARM = "alarm"

    private val ctx get() = WateenApp.ctx

    fun createChannels() {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_GENERAL, tr("Reminders"), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ALARM, tr("Alarm"), NotificationManager.IMPORTANCE_HIGH))
    }

    val allowed: Boolean get() = ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(id: String, title: String, body: String, channel: String = CHANNEL_GENERAL) {
        if (!allowed) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id.hashCode(), n) }
    }

    /** One notification per wake-up, only for a night Wateen measured this morning. */
    fun recoveryReady(night: SleepNight, recovery: RecoveryScore) {
        if (!S.recoveryReady || night.isImported) return
        val now = Date.now()
        if (!BandStore.calendar.isSameDay(night.outOfBed, now) || now.timeIntervalSince(night.outOfBed) >= 6 * 3600) return
        val stamp = night.outOfBed.t.toString()
        if (Prefs.sp.getString("notify.recoveryReady.last", null) == stamp) return
        Prefs.sp.edit().putString("notify.recoveryReady.last", stamp).apply()
        post("recovery.ready", tr("Recovery ready"), sentence(recovery.score, recovery.level, night.asleepMinutes))
    }

    fun sentence(score: Int, level: RecoveryScore.Level, asleep: Double): String {
        val advice = when (level) {
            RecoveryScore.Level.HIGH -> tr("ready to push")
            RecoveryScore.Level.MEDIUM -> tr("train with care")
            RecoveryScore.Level.LOW -> tr("take it easy")
        }
        return tr("Recovery %lld%%, %@. You slept %@.", score, advice, Fmt.spokenDuration(asleep))
    }
}
