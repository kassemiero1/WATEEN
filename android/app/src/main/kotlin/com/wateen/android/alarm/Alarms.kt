package com.wateen.android.alarm

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.wateen.android.MainActivity
import com.wateen.android.R
import com.wateen.android.WateenApp
import com.wateen.android.ble.BandError
import com.wateen.android.ble.BandHub
import com.wateen.android.data.AlarmStrength
import com.wateen.android.data.Prefs
import com.wateen.android.data.S
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AtmosphereGlow
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.android.ui.WateenTheme
import com.wateen.core.band.BandAlarmRecord
import com.wateen.core.band.BandCommand
import com.wateen.core.band.WakeAlarm
import com.wateen.core.time.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

// MARK: - Band alarm (AlarmView.swift BandAlarmSync)

/** Pushes the saved alarm to the band (after edits and on every sync). */
object BandAlarmSync {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun alarm(): WakeAlarm = WakeAlarm(S.alarmMinutes / 60, S.alarmMinutes % 60, (1..7).filter { S.alarmDays and (1 shl it) != 0 }.toSet())

    suspend fun apply(now: Date = Date.now()): String = try {
        if (!S.alarmOn) {
            BandHub.ble.send(BandCommand.DisableAlarm(1))
            "Alarm cleared on the band."
        } else {
            val next = alarm().nextOccurrence(now)
            if (next == null) "No upcoming time." else {
                BandHub.ble.send(BandCommand.SetAlarm(BandAlarmRecord(1, next, AlarmStrength.of(S.alarmStrengthRaw).pattern, 60)))
                "Saved on the band."
            }
        }
    } catch (e: Throwable) { message(e) }

    fun applyLater() { scope.launch { apply() } }

    fun message(e: Throwable): String = when (e) {
        is BandError.NotConnected -> "Saved in Wateen. It goes to the band once it's paired."
        is BandError.Rejected -> tr("The band refused it (code %@).", e.detail.toString())
        is BandError.InvalidCommand -> "That pattern isn't valid for the band."
        is BandError.Timeout -> "The band didn't answer in time."
        is BandError.ListenOnly -> "Benchmark mode is on, so Wateen sends nothing to the band. Use the Whoop app's alarm this month."
        else -> "Couldn't reach the band."
    }
}

// MARK: - Phone alarm with a breathing check (PhoneAlarm.swift)
//
// A real alarm clock (AlarmManager.setAlarmClock): it shows in the status bar,
// wakes the phone and rings on the alarm volume through Silent and Do Not
// Disturb, like the Clock app. Stopping it opens Wateen on the breathing check;
// until that's done, a follow-up rings 3 minutes later.

object PhoneAlarm {
    const val FOLLOW_UP_DELAY_MS = 180_000L
    private const val MAIN = 1
    private const val FOLLOW = 2

    private val ctx get() = WateenApp.ctx
    private val am get() = ctx.getSystemService(AlarmManager::class.java)

    val breathCheckOn: Boolean get() = S.breathCheck

    private fun ring(id: Int) = PendingIntent.getBroadcast(ctx, 9100 + id,
        Intent(ctx, AlarmReceiver::class.java).setAction(AlarmReceiver.RING).putExtra("which", id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun show() = PendingIntent.getActivity(ctx, 9200, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    /** Schedules (or clears) the alarm from the saved settings. */
    fun sync(): String {
        cancelAll()
        if (!S.phoneAlarmOn) return "iPhone alarm off."
        val am = am ?: return "Couldn't reach the band."
        if (!am.canScheduleExactAlarms()) return "Allow \"Alarms & reminders\" for Wateen in Settings to use the phone alarm."
        val next = BandAlarmSync.alarm().nextOccurrence(Date.now()) ?: return "No upcoming time."
        am.setAlarmClock(AlarmManager.AlarmClockInfo(next.millis, show()), ring(MAIN))
        return "iPhone alarm set. It rings even in Silent mode."
    }

    fun cancelAll() { am?.cancel(ring(MAIN)); cancelFollowUp() }

    private fun scheduleFollowUp() {
        val am = am ?: return
        if (!am.canScheduleExactAlarms()) return
        am.setAlarmClock(AlarmManager.AlarmClockInfo(System.currentTimeMillis() + FOLLOW_UP_DELAY_MS, show()), ring(FOLLOW))
    }

    private fun cancelFollowUp() { am?.cancel(ring(FOLLOW)) }

    /** Called when the alarm is stopped: open the breathing check and arm a follow-up. */
    fun alarmStopped() {
        if (!breathCheckOn) return
        S.pendingBreathCheck = true
        scheduleFollowUp()
    }

    /** Breathing check done: clear the follow-up. */
    fun breathCheckCompleted() = cancelFollowUp()

    /** After the main alarm rings: book the next day (repeating days are one alarm at a time). */
    fun rang(which: Int) { if (which == MAIN) sync() }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != RING) return
        PhoneAlarm.rang(intent.getIntExtra("which", 1))
        ContextCompat.startForegroundService(context, Intent(context, AlarmRingService::class.java))
    }

    companion object { const val RING = "com.wateen.alarm.RING" }
}

/** Plays the alarm sound and vibration until stopped (10 minutes at most), with a full-screen alert. */
class AlarmRingService : Service() {
    private var player: MediaPlayer? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP) { stopRinging(); return START_NOT_STICKY }
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(NotificationChannel(CHANNEL, tr("Alarm"), NotificationManager.IMPORTANCE_HIGH).apply { setSound(null, null) })
        val full = PendingIntent.getActivity(this, 1, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getActivity(this, 2, Intent(this, AlarmActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("stop", true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(tr("Good morning"))
            .setContentText(tr(if (PhoneAlarm.breathCheckOn) "Open Wateen and breathe to stop the alarm." else "Time to wake up."))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, tr(if (PhoneAlarm.breathCheckOn) "Breathe to stop" else "Stop"), stop)
            .setOngoing(true)
            .build()
        runCatching { ServiceCompat.startForeground(this, ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK) }
        startRinging()
        main.postDelayed({ stopRinging() }, 10 * 60_000L)
        return START_NOT_STICKY
    }

    private fun startRinging() {
        if (player != null) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                setDataSource(this@AlarmRingService, uri)
                isLooping = true
                prepare(); start()
            }
        }.getOrNull()
        val v = getSystemService(VibratorManager::class.java)?.defaultVibrator
        v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400, 600, 1400), 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
    }

    private fun stopRinging() {
        main.removeCallbacksAndMessages(null)
        player?.runCatching { stop(); release() }
        player = null
        getSystemService(VibratorManager::class.java)?.defaultVibrator?.cancel()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() { player?.runCatching { stop(); release() }; player = null; super.onDestroy() }

    companion object {
        private const val CHANNEL = "alarm.ring"
        private const val ID = 7302
        const val STOP = "com.wateen.alarm.STOP"
        fun stop(ctx: Context) { ctx.startService(Intent(ctx, AlarmRingService::class.java).setAction(STOP)) }
    }
}

/** The ringing alarm over the lock screen: Good morning and one stop button. */
class AlarmActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: Context) { super.attachBaseContext(WateenApp.localized(newBase)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.init(this); L10n.init(this)
        if (intent?.getBooleanExtra("stop", false) == true) { stopAlarm(); return }
        setContent {
            WateenTheme(appearance = S.appearanceRaw, arabicDigits = L10n.arabicDigits) {
                val c = W.colors
                Box(Modifier.fillMaxSize().padding(0.dp)) {
                    AtmosphereGlow(GlowStyle.COACH, Modifier.fillMaxWidth().height(520.dp))
                    Column(Modifier.fillMaxSize().padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Sym("alarm.fill"), null, tint = c.sleep, modifier = Modifier.size(56.dp))
                        WText(tr("Good morning"), style = Type.largeTitle)
                        WText(tr(if (PhoneAlarm.breathCheckOn) "Open Wateen and breathe to stop the alarm." else "Time to wake up."),
                            style = Type.headline, color = c.textSecondary)
                        PrimaryButton(tr(if (PhoneAlarm.breathCheckOn) "Breathe to stop" else "Stop"), Modifier.fillMaxWidth(),
                            leading = Sym(if (PhoneAlarm.breathCheckOn) "wind" else "stop.fill")) { stopAlarm() }
                    }
                }
            }
        }
    }

    private fun stopAlarm() {
        AlarmRingService.stop(this)
        PhoneAlarm.alarmStopped()
        if (PhoneAlarm.breathCheckOn) startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }
}
