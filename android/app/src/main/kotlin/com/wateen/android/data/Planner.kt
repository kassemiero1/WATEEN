package com.wateen.android.data

import androidx.compose.runtime.mutableStateMapOf
import com.wateen.android.l10n.tr
import com.wateen.core.analytics.InstantResponse
import com.wateen.core.band.WakeAlarm
import com.wateen.core.intake.CaffeineModel
import com.wateen.core.sleep.SleepPlan
import com.wateen.core.time.Date
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Tonight's plan from the wake time, sleep need and logged caffeine (SleepPlanViews.swift SleepPlanner). */
object SleepPlanner {
    /** Minutes after midnight of the next wake: the alarm if one is on and rings within a day, else the usual wake time. */
    fun wakeMinutes(nowMs: Long = System.currentTimeMillis()): Int {
        val usual = S.usualWake
        if (!S.alarmOn && !S.phoneAlarmOn) return usual
        val minutes = S.alarmMinutes
        val mask = S.alarmDays
        val alarm = WakeAlarm(minutes / 60, minutes % 60, (1..7).filter { mask and (1 shl it) != 0 }.toSet())
        val now = Date(nowMs / 1000.0)
        val next = alarm.nextOccurrence(now)
        if (next != null && next.timeIntervalSince(now) < 26 * 3600) return minutes
        return usual
    }

    fun plan(entries: List<IntakeEntry>, nowMs: Long = System.currentTimeMillis()): SleepPlan {
        val model = CaffeineModel(S.caffeineHalfLife)
        val doses = entries.filter { it.kind == IntakeKind.CAFFEINE && it.date > nowMs - model.lookbackMs }.caffeineDoses()
        return SleepPlan(nowMs, wakeMinutes(nowMs), S.sleepNeed, caffeine = model, doses = doses, threshold = S.caffeineThreshold)
    }
}

/** Heart-rate responses to today's caffeine and meals, from stored band data (ResponseCenter.swift). */
object ResponseCenter {
    /** Keyed by the event time in milliseconds. */
    val responses = mutableStateMapOf<Long, InstantResponse>()
    private var busy = false
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Evaluates events whose after-window (90 min) has passed. */
    fun evaluate(times: List<Long>, nowMs: Long = System.currentTimeMillis()) {
        val due = times.filter { (nowMs - it) / 1000.0 > 5400.0 && responses[it] == null }
        if (due.isEmpty() || busy || BandStore.totalBytes == 0L) return
        busy = true
        scope.launch {
            val found = withContext(Dispatchers.Default) {
                val out = HashMap<Long, InstantResponse>()
                val first = due.min(); val last = due.max()
                val recs = BandStore.records(Date(first / 1000.0 - 3700), Date(last / 1000.0 + 5500))
                for (t in due) InstantResponse.evaluate(Date(t / 1000.0), recs)?.let { out[t] = it }
                out
            }
            for ((k, v) in found) if (responses[k] == null) responses[k] = v
            busy = false
        }
    }

    fun response(ms: Long): InstantResponse? = responses[ms]

    fun sentence(r: InstantResponse, label: String): String {
        val d = abs(r.deltaBPM).roundToInt()
        var s = if (r.isNotable) {
            if (r.deltaBPM > 0) tr("Resting heart rate rose %lld bpm in the 90 minutes after %@, compared with the hour before.", d, label)
            else tr("Resting heart rate fell %lld bpm in the 90 minutes after %@, compared with the hour before.", d, label)
        } else tr("No clear heart-rate change after %@ (within %lld bpm of the hour before).", label, maxOf(d, 1))
        val b = r.beforeRMSSD; val a = r.afterRMSSD
        if (b != null && a != null && abs(a - b) / b >= 0.15) s += " " + tr("HRV went from %lld to %lld ms.", b.toInt(), a.toInt())
        return s
    }
}
