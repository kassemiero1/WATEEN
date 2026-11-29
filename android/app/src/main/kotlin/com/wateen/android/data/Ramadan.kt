package com.wateen.android.data

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.wateen.android.MainActivity
import com.wateen.android.R
import com.wateen.android.WateenApp
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.HijriDate
import com.wateen.android.l10n.tr
import com.wateen.core.ramadan.FastingDay
import com.wateen.core.sky.Coordinates
import com.wateen.core.sky.SunTimes
import java.time.Instant

/**
 * Ramadan mode (RamadanViews.swift): on automatically during Ramadan (from
 * the Hijri date), or forced on or off in Settings. The person sets when
 * suhoor ends and when iftar is; iftar defaults to sunset in Riyadh.
 */
object RamadanSchedule {
    val riyadh = Coordinates(24.7136, 46.6753)

    fun isActive(nowMs: Long = System.currentTimeMillis()): Boolean = when (S.ramadanMode) {
        RamadanMode.ON -> true
        RamadanMode.OFF -> false
        RamadanMode.AUTOMATIC -> {
            val adj = S.hijriAdjustment
            if (!HijriDate(nowMs, adj).isRamadan) false
            else {
                // After iftar on the last day the next morning is Eid: no suhoor countdown.
                val d = day(nowMs)
                d.state == FastingDay.State.FASTING || HijriDate(d.fastStartMs, adj).isRamadan
            }
        }
    }

    val suhoorEnd: Int get() = S.suhoorEnd.takeIf { it >= 0 } ?: (4 * 60 + 50)

    /** Saved iftar, or sunset in Riyadh that day. */
    fun iftar(onMs: Long = System.currentTimeMillis()): Int {
        S.iftarTime.takeIf { it >= 0 }?.let { return it }
        val d = Instant.ofEpochMilli(onMs).atZone(Fmt.zone).toLocalDate()
        val sunset = SunTimes(riyadh, d.year, d.monthValue, d.dayOfMonth).sunset ?: return 17 * 60 + 45
        val z = Instant.ofEpochMilli(sunset.millis).atZone(Fmt.zone)
        return z.hour * 60 + z.minute
    }

    fun day(nowMs: Long = System.currentTimeMillis()) = FastingDay(nowMs, suhoorEnd, iftar(nowMs), Fmt.zone)
}

/**
 * The fasting countdown on the lock screen (the iPhone's Live Activity): an
 * ongoing notification with a live countdown to iftar or to the end of suhoor.
 */
object LockScreenCountdown {
    private const val ID = 7301
    private val nm get() = WateenApp.ctx.getSystemService(NotificationManager::class.java)

    val enabled: Boolean get() = Notifications.allowed
    fun isRunning(): Boolean = nm?.activeNotifications?.any { it.id == ID } == true

    fun startFasting(day: FastingDay): Boolean {
        if (!enabled) return false
        val ctx = WateenApp.ctx
        val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val fasting = day.state == FastingDay.State.FASTING
        val n = NotificationCompat.Builder(ctx, Notifications.CHANNEL_GENERAL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(tr(if (fasting) "Iftar" else "Suhoor ends"))
            .setContentText(if (fasting) tr("Fasting since %@", Fmt.time(day.fastStartMs)) else tr("Eat and drink before %@", Fmt.time(day.fastStartMs)))
            .setUsesChronometer(true).setChronometerCountDown(true).setWhen(day.nextChangeMs)
            .setTimeoutAfter(maxOf(0, day.nextChangeMs - System.currentTimeMillis()))
            .setOngoing(true).setOnlyAlertOnce(true).setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .build()
        nm?.notify(ID, n)
        return true
    }

    fun stop() { nm?.cancel(ID) }
}
