package com.wateen.android.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wateen.core.analytics.Baseline
import com.wateen.core.analytics.DaySummary
import com.wateen.core.analytics.DetectedWorkout
import com.wateen.core.analytics.Epoch
import com.wateen.core.analytics.RecoveryHistory
import com.wateen.core.analytics.RecoveryScore
import com.wateen.core.analytics.SleepNeed
import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.StrainScore
import com.wateen.core.analytics.WorkoutDetector
import com.wateen.core.cycle.CycleModel
import com.wateen.core.time.Date
import com.wateen.core.time.swiftRounded
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Period start days, stored as whole seconds joined by commas (CycleStore). */
object CycleStore {
    fun decode(raw: String): List<Date> = raw.split(",").mapNotNull { it.trim().toDoubleOrNull() }.map(::Date)
    fun encode(dates: List<Date>): String = dates.joinToString(",") { it.t.toLong().toString() }
}

/** Day and recovery score for the trend charts. */
data class DayScore(val day: Date, val score: Int)

/**
 * Turns stored band records into last night's sleep, recovery and today's
 * strain (BandInsights.swift). All of it is an estimate from open methods.
 * Values are Compose state, so screens redraw when a refresh lands.
 */
object Insights {
    var night by mutableStateOf<SleepNight?>(null); private set
    var recovery by mutableStateOf<RecoveryScore?>(null); private set
    var strain by mutableStateOf<StrainScore?>(null); private set
    var baseline by mutableStateOf(Baseline(emptyList())); private set
    var recentNights by mutableStateOf<List<SleepNight>>(emptyList()); private set
    var steps by mutableStateOf<Int?>(null); private set
    var sleepNeedHours by mutableStateOf<Double?>(null); private set
    var updated by mutableStateOf<Date?>(null); private set
    /** Last 30 nights (measured and imported), oldest first. */
    var monthNights by mutableStateOf<List<SleepNight>>(emptyList()); private set
    /** Recovery per night where a baseline existed, oldest first. */
    var recoveryHistory by mutableStateOf<List<DayScore>>(emptyList()); private set
    /** Last 7 days of strain and recovery (Whoop's numbers for imported days). */
    var week by mutableStateOf<List<DaySummary>>(emptyList()); private set
    var cycleMatched by mutableStateOf(false); private set
    var workouts by mutableStateOf<List<DetectedWorkout>>(emptyList()); private set
    var respiratoryRate by mutableStateOf<Double?>(null); private set

    /** Nights still needed before recovery has a baseline (0 once 3 nights with HRV and 3 with resting HR). */
    val calibrationNightsLeft: Int get() = if (baseline.isReady) 0 else maxOf(1, 3 - minOf(baseline.hrvNights, baseline.rhrNights))
    val hasData: Boolean get() = night != null || strain != null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var running = false
    private var again = false

    fun refresh(now: Date = Date.now()) {
        if (running) { again = true; return }
        running = true
        scope.launch {
            val r = withContext(Dispatchers.Default) { compute(now) }
            apply(r, now)
            running = false
            if (again) { again = false; refresh() }
        }
    }

    /** The same work on the calling thread, for screen renders and tests. */
    fun refreshNow(now: Date = Date.now()) = apply(compute(now), now)

    private fun apply(r: Result, now: Date) {
        night = r.night; recovery = r.recovery; strain = r.strain; baseline = r.baseline
        recentNights = r.nights; steps = r.steps; sleepNeedHours = r.need; updated = now
        monthNights = r.month; cycleMatched = r.cycleMatched; workouts = r.workouts
        respiratoryRate = r.resp; recoveryHistory = r.recoveries; week = r.week
        MorningSummary.update(r.night, r.recovery, r.strain)
    }

    private class Result(
        val night: SleepNight?, val recovery: RecoveryScore?, val strain: StrainScore?, val baseline: Baseline,
        val nights: List<SleepNight>, val steps: Int?, val need: Double?, val cycleMatched: Boolean,
        val workouts: List<DetectedWorkout>, val month: List<SleepNight>, val recoveries: List<DayScore>,
        val week: List<DaySummary>, val resp: Double?,
    )

    private fun compute(now: Date): Result {
        val age = S.age
        val female = S.sex == Sex.WOMAN
        val baseNeed = S.sleepNeed
        val starts = CycleStore.decode(S.cycleStarts)
        val cycle = if (female && S.featureCycle && starts.isNotEmpty()) CycleModel(starts, S.periodLength) else null

        val cal = BandStore.calendar
        val dayStart = cal.startOfDay(now)
        // Last night: from 18:00 yesterday until now.
        val records = BandStore.records(dayStart - 6 * 3600.0, now)
        val epochs = Epoch.build(records)

        var history = BandStore.nights()
        var night: SleepNight? = null
        var resp: Double? = null
        val choice = BakeoffStore.choice
        val n0 = choice.night(epochs)
        if (n0 != null && n0.outOfBed > dayStart - 3 * 3600.0) {
            night = n0
            resp = choice.respiratoryRate(n0, epochs)
            BandStore.upsert(n0)
            history = BandStore.nights()
        } else {
            night = history.lastOrNull()?.takeIf { cal.isSameDay(it.outOfBed, now) }
        }
        val past = history.filter { n -> night?.let { !cal.isSameDay(n.outOfBed, it.outOfBed) } ?: true }
        var baseline = Baseline(past)
        var cycleMatched = false
        if (cycle != null && night != null) {
            val aware = Baseline.cycleAware(past, cycle, night.inBed)
            baseline = aware.first; cycleMatched = aware.second
        }
        val recovery = night?.let { n -> choice.recovery(RecoveryScore.of(n, baseline, baseNeed), n, past, baseNeed) }

        // Strain counts from waking (or midnight) to now.
        val from = maxOf(dayStart, night?.outOfBed ?: dayStart)
        val dayEpochs = epochs.filter { it.start >= from }
        val resting = night?.restingHR ?: baseline.restingHR?.mean ?: 60.0
        val strain = if (dayEpochs.count { it.bpm != null } >= 20)
            choice.strain(StrainScore(dayEpochs, resting, age, female), dayEpochs, resting, age, female) else null
        val stepCount = epochs.filter { it.start >= dayStart }.sumOf { it.steps }
        val need = if (history.isEmpty()) null else SleepNeed.hours(baseNeed, strain?.strain, history)

        if (strain != null || recovery != null) BandStore.upsert(DaySummary(dayStart, strain?.strain, recovery?.score))
        val month = history.filter { it.outOfBed > now - 30 * 86400.0 }
        val recoveries = RecoveryHistory.scores(history, baseNeed)
            .filter { it.night.outOfBed > now - 30 * 86400.0 }
            .map { DayScore(cal.startOfDay(it.night.outOfBed), it.score.score) }

        // Week: measured days first, then Whoop's numbers for imported days.
        val byDay = HashMap<Double, DaySummary>()
        BandStore.savedImport()?.let { imp ->
            for (d in imp.days) {
                val day = cal.startOfDay(d.wakeOnset ?: d.cycleStart + 86400.0)
                byDay[day.t] = DaySummary(day, d.strain, d.recovery?.swiftRounded()?.toInt(), "whoop")
            }
        }
        for (d in BandStore.days()) byDay[cal.startOfDay(d.day).t] = d
        val week = (0 until 7).reversed().map { i ->
            val day = cal.addingDays(-i, dayStart)
            byDay[day.t] ?: DaySummary(day, null, null)
        }

        return Result(night, recovery, strain, baseline, history.takeLast(7),
            if (records.any { it.steps != null }) stepCount else null, need, cycleMatched,
            WorkoutDetector.detect(epochs.filter { it.start >= dayStart }, resting, age, female),
            month, recoveries, week, resp)
    }
}

/** The latest scores in one small record, and the optional "recovery ready" notification (MorningSummary.swift). */
object MorningSummary {
    fun update(night: SleepNight?, recovery: RecoveryScore?, strain: StrainScore?) {
        // Demo numbers never reach widgets or notifications.
        if (DemoMode.isOn) return
        val o = org.json.JSONObject().put("date", Date.now().t)
        recovery?.let { o.put("recovery", it.score).put("level", it.level.name.lowercase()) }
        night?.let { o.put("asleepMinutes", it.asleepMinutes).put("notScored", it.lowQuality); it.rmssd?.let { v -> o.put("hrv", v) }; it.restingHR?.let { v -> o.put("restingHR", v) } }
        strain?.let { o.put("strain", it.strain) }
        Prefs.sp.edit().putString("insights.summary", o.toString()).apply()
        runCatching { com.wateen.android.widget.BodyWidget.redraw() }
        if (night != null && recovery != null) Notifications.recoveryReady(night, recovery)
    }
}
