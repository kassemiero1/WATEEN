package com.wateen.core.bakeoff

import com.wateen.core.analytics.Epoch
import com.wateen.core.analytics.HRV
import com.wateen.core.analytics.SleepAnalyzer
import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.SleepStage
import com.wateen.core.analytics.Stats
import com.wateen.core.analytics.StrainScore
import com.wateen.core.analytics.Wear
import com.wateen.core.band.MotionState
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sqrt

// Bakeoff/Methods.swift + Sweep.swift: every version of every metric, the
// same ids, names, notes and maths as the iPhone app.

enum class BakeoffMetric(val raw: String, val title: String, val unit: String) {
    RECOVERY("recovery", "Recovery", "%"), HRV("hrv", "HRV", "ms"), RESTING_HR("restingHR", "Resting HR", "bpm"),
    RESPIRATORY_RATE("respiratoryRate", "Respiratory rate", "/min"), SKIN_TEMP("skinTemp", "Skin temperature", "°C"),
    SPO2("spo2", "Blood oxygen", "%"),
    SLEEP_TIME("sleepTime", "Time asleep", "min"), IN_BED("inBed", "Time in bed", "min"), EFFICIENCY("efficiency", "Sleep efficiency", "%"),
    LIGHT_MIN("lightMin", "Light sleep", "min"), DEEP_MIN("deepMin", "Deep sleep", "min"), REM_MIN("remMin", "REM sleep", "min"),
    AWAKE_MIN("awakeMin", "Awake in bed", "min"), STAGES("stages", "Stage timeline", "% agree"),
    SLEEP_PERFORMANCE("sleepPerformance", "Sleep performance", "%"), SLEEP_NEED("sleepNeed", "Sleep need", "min"),
    SLEEP_DEBT("sleepDebt", "Sleep debt", "min"),
    STRAIN("strain", "Day strain", ""), CALORIES("calories", "Calories", "kcal"), DAY_AVG_HR("dayAvgHR", "Day average HR", "bpm"),
    DAY_MAX_HR("dayMaxHR", "Day max HR", "bpm"),
    WORKOUT_FOUND("workoutFound", "Workouts found", "%"), WORKOUT_STRAIN("workoutStrain", "Workout strain", ""),
    WORKOUT_AVG_HR("workoutAvgHR", "Workout average HR", "bpm"), WORKOUT_MAX_HR("workoutMaxHR", "Workout max HR", "bpm"),
    WORKOUT_ZONES("workoutZones", "Workout HR zones", "min"), WORKOUT_CALORIES("workoutCalories", "Workout calories", "kcal");

    enum class Group(val title: String) { RECOVERY("Recovery"), SLEEP("Sleep"), DAY("Strain"), WORKOUTS("Workouts") }

    val group: Group get() = when (this) {
        RECOVERY, HRV, RESTING_HR, RESPIRATORY_RATE, SKIN_TEMP, SPO2 -> Group.RECOVERY
        SLEEP_TIME, IN_BED, EFFICIENCY, LIGHT_MIN, DEEP_MIN, REM_MIN, AWAKE_MIN, STAGES, SLEEP_PERFORMANCE, SLEEP_NEED, SLEEP_DEBT -> Group.SLEEP
        STRAIN, CALORIES, DAY_AVG_HR, DAY_MAX_HR -> Group.DAY
        else -> Group.WORKOUTS
    }

    companion object { fun of(raw: String) = entries.firstOrNull { it.raw == raw } }
}

data class MethodInfo(val id: String, val name: String, val version: String, val note: String)

data class Method<F>(val info: MethodInfo, val fn: F)

typealias NightFn = (SleepNight, List<Epoch>) -> Double?
typealias SleepFn = (List<Epoch>) -> SleepNight?
typealias RecoveryFn = (RecoveryInput, List<RecoveryInput>, Double) -> Double?
typealias StrainFn = (List<Epoch>, Double, Int, Boolean) -> Double?
typealias CalorieFn = (List<Epoch>, Double, Double, BakeoffProfile) -> Double?

private fun <F> m(id: String, name: String, version: String, note: String, fn: F) = Method(MethodInfo(id, name, version, note), fn)

internal fun List<Double>.total(): Double { var s = 0.0; for (v in this) s += v; return s }
private fun String.capitalizedFirst() = take(1).uppercase() + drop(1)
private fun Double.r() = this in 300.0..2000.0

object BK {
    fun median(x: List<Double>): Double? = Stats.percentile(x, 50.0)

    fun mad(x: List<Double>): Double? {
        val m = median(x) ?: return null
        return median(x.map { abs(it - m) })?.let { it * 1.4826 }
    }

    fun malik(rr: List<Double>, radius: Int = 2): List<Double> {
        val r = rr.filter { it.r() }
        if (r.size <= 2) return r
        val out = ArrayList<Double>(r.size)
        for (i in r.indices) {
            val lo = maxOf(0, i - radius)
            val hi = minOf(r.size - 1, i + radius)
            val nb = (lo..hi).filter { it != i }.map { r[it] }
            val md = median(nb) ?: continue
            if (md <= 0) continue
            if (abs(r[i] - md) / md <= 0.2) out += r[i]
        }
        return out
    }

    fun rmssd(clean: List<Double>, minDiffs: Int): Double? {
        if (clean.size - 1 < minDiffs) return null
        var s = 0.0
        for (i in 1 until clean.size) { val d = clean[i] - clean[i - 1]; s += d * d }
        return sqrt(s / (clean.size - 1))
    }

    fun windows(e: List<Epoch>, seconds: Double): List<List<Epoch>> {
        val first = e.firstOrNull()?.start ?: return emptyList()
        val g = LinkedHashMap<Int, MutableList<Epoch>>()
        for (x in e) g.getOrPut((x.start.timeIntervalSince(first) / seconds).toInt()) { mutableListOf() } += x
        return g.keys.sorted().map { g[it]!! }
    }

    fun sleepEpochs(night: SleepNight, epochs: List<Epoch>): List<Pair<Epoch, SleepStage>> {
        val byStart = HashMap<Double, Epoch>(epochs.size * 2)
        for (x in epochs) byStart.putIfAbsent(x.start.t, x)
        return night.stages.mapIndexedNotNull { i, s -> byStart[night.inBed.addingTimeInterval(i * Epoch.length).t]?.let { it to s } }
    }

    /** Ties go to the stage first in SleepStage order (Swift leaves them to dictionary order). */
    fun modeFilter(s: List<SleepStage>, width: Int): List<SleepStage> {
        val half = width / 2
        return s.indices.map { i ->
            val counts = IntArray(4)
            for (k in maxOf(0, i - half)..minOf(s.size - 1, i + half)) counts[s[k].raw] += 1
            val best = counts.max()
            if (counts[s[i].raw] == best) s[i] else SleepStage.entries.first { counts[it.raw] == best }
        }
    }

    fun night(e: List<Epoch>, stages: List<SleepStage>, liveOnly: Boolean): SleepNight? {
        val first = e.firstOrNull() ?: return null
        val last = e.last()
        if (stages.size != e.size) return null
        val mins = SleepStage.entries.associateWith { s -> stages.count { it == s } / 2.0 }
        val asleep = stages.count { it != SleepStage.AWAKE } / 2.0
        val onset = stages.indexOfFirst { it != SleepStage.AWAKE }.let { if (it < 0) 0 else it }
        var wakeups = 0
        var run = 0
        for (k in onset until stages.size) { if (stages[k] == SleepStage.AWAKE) run += 1 else { if (run >= 4) wakeups += 1; run = 0 } }
        val rr = e.indices.filter { stages[it] == SleepStage.LIGHT || stages[it] == SleepStage.DEEP }.flatMap { e[it].rr }
        val lowest = RHRMethods.lowestRolling(e.indices.map { if (stages[it] == SleepStage.AWAKE) null else e[it].bpm }, 10, 8)
        val covered = e.count { Wear.onWrist(it) } / maxOf(1.0, last.start.timeIntervalSince(first.start) / 30 + 1)
        return SleepNight(
            first.start, last.start.addingTimeInterval(Epoch.length), stages, asleep, asleep * 2 / maxOf(1, stages.size),
            onset / 2.0, wakeups, mins, HRV.rmssd(rr), lowest, Stats.mean(e.mapNotNull { it.skinTemp }),
            liveOnly = if (liveOnly) true else null, coverage = minOf(1.0, covered), hrvCoverage = null,
        )
    }
}

// MARK: HRV

object HRVMethods {
    val core: List<Method<NightFn>> = listOf(
        m<NightFn>("hrv.wateen.1", "Wateen", "1", "RMSSD over all light and deep sleep beats pooled, 20 % step filter.") { n, _ -> n.rmssd },
        m<NightFn>("hrv.noop.1", "NOOP", "1", "Mean of 5-min RMSSDs across the sleep session; Malik 20 % local-median filter (5 beats), 20+ beats per window.") { n, e ->
            windowed(n, e, 19, Stats::mean, true)
        },
        m<NightFn>("hrv.openstrap.1", "OpenStrap", "1", "Mean of 300 s window RMSSDs, 20+ clean differences each, 20 % vs neighbour median. Jitter and coverage gates left out.") { n, e ->
            windowed(n, e, 20, Stats::mean, false)
        },
        m<NightFn>("hrv.median5.1", "5-min median", "1", "Median of 5-min RMSSDs over sleep (Task Force 1996 short-term windows), 5+ differences each.") { n, e ->
            windowed(n, e, 5, BK::median, true)
        },
        m<NightFn>("hrv.lastsws.1", "Last deep sleep", "1", "RMSSD of the last 5 minutes of deep sleep of the night, the window Whoop has said it weights.") { n, e -> lastDeep(n, e) },
    )

    fun windowed(n: SleepNight, e: List<Epoch>, minDiffs: Int, combine: (List<Double>) -> Double?, onlySleep: Boolean): Double? {
        val kept = BK.sleepEpochs(n, e).filter { !onlySleep || it.second != SleepStage.AWAKE }.map { it.first }
        val values = BK.windows(kept, 300.0).mapNotNull { w -> BK.rmssd(BK.malik(w.flatMap { it.rr }), minDiffs) }
        return combine(values)
    }

    fun lastDeep(n: SleepNight, e: List<Epoch>): Double? {
        val pairs = BK.sleepEpochs(n, e)
        val lastIdx = pairs.indexOfLast { it.second == SleepStage.DEEP }
        if (lastIdx < 0) return null
        var i = lastIdx
        while (i > 0 && pairs[i - 1].second == SleepStage.DEEP && lastIdx - i < 9) i -= 1
        return BK.rmssd(BK.malik((i..lastIdx).flatMap { pairs[it].first.rr }), 19)
    }

    enum class Scope(val raw: String, val label: String) {
        SLEEP("sleep", "all sleep"), NON_REM("nonREM", "light + deep"), DEEP("deep", "deep only"),
        REM("rem", "REM only"), FIRST4H("first4h", "first 4 h"), LAST4H("last4h", "last 4 h"),
    }
    enum class Combine(val raw: String) { MEAN("mean"), MEDIAN("median"), LN_MEAN("lnMean"), TRIMMED("trimmed") }

    fun scoped(n: SleepNight, e: List<Epoch>, s: Scope): List<Epoch> {
        val p = BK.sleepEpochs(n, e).filter { it.second != SleepStage.AWAKE }
        return when (s) {
            Scope.SLEEP -> p.map { it.first }
            Scope.NON_REM -> p.filter { it.second == SleepStage.LIGHT || it.second == SleepStage.DEEP }.map { it.first }
            Scope.DEEP -> p.filter { it.second == SleepStage.DEEP }.map { it.first }
            Scope.REM -> p.filter { it.second == SleepStage.REM }.map { it.first }
            Scope.FIRST4H -> p.filter { it.first.start < n.fellAsleep.addingTimeInterval(4.0 * 3600) }.map { it.first }
            Scope.LAST4H -> p.filter { it.first.start >= n.outOfBed.addingTimeInterval(-4.0 * 3600) }.map { it.first }
        }
    }

    fun combine(v: List<Double>, c: Combine): Double? {
        if (v.isEmpty()) return null
        return when (c) {
            Combine.MEAN -> Stats.mean(v)
            Combine.MEDIAN -> BK.median(v)
            Combine.LN_MEAN -> Stats.mean(v.filter { it > 0 }.map { ln(it) })?.let { exp(it) }
            Combine.TRIMMED -> { val s = v.sorted(); val k = (s.size * 0.1).toInt(); Stats.mean(s.subList(k, s.size - k)) }
        }
    }

    fun stepFilter(rr: List<Double>, pct: Double): List<Double> {
        val out = ArrayList<Double>()
        for (x in rr) {
            if (!x.r()) continue
            val l = out.lastOrNull()
            if (l != null && abs(x - l) / l > pct) continue
            out += x
        }
        return out
    }

    private val sweep: List<Method<NightFn>> get() {
        val out = mutableListOf<Method<NightFn>>()
        for (s in Scope.entries) {
            for (w in listOf(60.0, 180.0, 300.0)) {
                for (c in Combine.entries) {
                    val cname = if (c.raw == "lnMean") "log-mean" else c.raw
                    val how = if (c.raw == "lnMean") "the mean of ln RMSSD (Plews 2012)" else if (c.raw == "trimmed") "a 10 % trimmed mean" else "the " + c.raw
                    out += m<NightFn>("hrv.sweep.${s.raw}.${w.toInt()}.${c.raw}", "${s.label.capitalizedFirst()}, ${(w / 60).toInt()}-min $cname", "1",
                        "RMSSD per ${(w / 60).toInt()}-minute window over ${s.label}, Malik 20 % filter, windows combined by $how.") { n, e ->
                        val v = BK.windows(scoped(n, e, s), w).mapNotNull { win -> BK.rmssd(BK.malik(win.flatMap { it.rr }), maxOf(5, (w / 12).toInt())) }
                        combine(v, c)
                    }
                }
            }
            out += m<NightFn>("hrv.sweep.${s.raw}.pooled", "${s.label.capitalizedFirst()}, pooled", "1",
                "One RMSSD over every clean beat in ${s.label}, Malik 20 % filter.") { n, e -> BK.rmssd(BK.malik(scoped(n, e, s).flatMap { it.rr }), 50) }
        }
        for ((pct, label) in listOf(0.10 to "10", 0.15 to "15", 0.25 to "25", 0.30 to "30")) {
            out += m<NightFn>("hrv.sweep.malik$label", "All sleep, 5-min, Malik $label %", "1",
                "Mean of 5-min RMSSDs over sleep with a $label % local-median artefact filter.") { n, e ->
                val v = BK.windows(scoped(n, e, Scope.SLEEP), 300.0).mapNotNull { w ->
                    val rr = w.flatMap { it.rr }.filter { it.r() }
                    if (rr.size <= 2) return@mapNotNull null
                    val kept = rr.indices.mapNotNull { i ->
                        val nb = (maxOf(0, i - 2)..minOf(rr.size - 1, i + 2)).filter { it != i }.map { rr[it] }
                        val md = BK.median(nb)
                        if (md == null || md <= 0) null else if (abs(rr[i] - md) / md <= pct) rr[i] else null
                    }
                    BK.rmssd(kept, 19)
                }
                Stats.mean(v)
            }
            out += m<NightFn>("hrv.sweep.step$label", "All sleep, 5-min, step $label %", "1",
                "Mean of 5-min RMSSDs over sleep, dropping beats more than $label % from the previous beat.") { n, e ->
                Stats.mean(BK.windows(scoped(n, e, Scope.SLEEP), 300.0).mapNotNull { w -> BK.rmssd(stepFilter(w.flatMap { it.rr }, pct), 19) })
            }
        }
        out += m<NightFn>("hrv.sweep.lowesthr", "At lowest heart rate", "1", "RMSSD of the 5 minutes around the night's lowest heart rate.") { n, e ->
            val ep = scoped(n, e, Scope.SLEEP)
            if (ep.size < 10) return@m null
            var best = 0
            var bestHR = Double.POSITIVE_INFINITY
            for (i in 0..(ep.size - 10)) {
                val mm = Stats.mean(ep.subList(i, i + 10).mapNotNull { it.bpm })
                if (mm != null && mm < bestHR) { bestHR = mm; best = i }
            }
            BK.rmssd(BK.malik(ep.subList(best, best + 10).flatMap { it.rr }), 19)
        }
        out += m<NightFn>("hrv.sweep.waking", "Waking 5 minutes", "1", "RMSSD of the last 5 minutes before waking, like a morning HRV check.") { n, e ->
            BK.rmssd(BK.malik(scoped(n, e, Scope.SLEEP).takeLast(10).flatMap { it.rr }), 19)
        }
        return out
    }

    val all: List<Method<NightFn>> by lazy { core + sweep }
}

// MARK: Resting HR

object RHRMethods {
    val core: List<Method<NightFn>> = listOf(
        m<NightFn>("rhr.wateen.1", "Wateen / NOOP", "1", "Lowest 5-minute mean while asleep. NOOP ships the same five-minute floor.") { n, _ -> n.restingHR },
        m<NightFn>("rhr.noop.mean", "NOOP session mean", "1", "Mean of all valid HR (30-220) over the sleep session; NOOP's shadow metric, which tracked Whoop more closely in its own test.") { n, e ->
            Stats.mean(BK.sleepEpochs(n, e).mapNotNull { it.first.bpm }.filter { it in 30.0..220.0 })
        },
        m<NightFn>("rhr.openstrap.1", "OpenStrap", "1", "Lowest rolling 30-minute mean over the night, windows need 90 % of samples on the wrist.") { n, e ->
            lowestRolling(BK.sleepEpochs(n, e).map { it.first.bpm }, 60, 54)
        },
    )

    fun lowestRolling(hr: List<Double?>, w: Int, minValid: Int): Double? {
        if (hr.size < w) return null
        var best: Double? = null
        for (i in 0..(hr.size - w)) {
            val v = hr.subList(i, i + w).filterNotNull()
            if (v.size >= minValid) { val mm = Stats.mean(v)!!; best = minOf(best ?: mm, mm) }
        }
        return best
    }

    private val sweep: List<Method<NightFn>> get() {
        val out = mutableListOf<Method<NightFn>>()
        for (mm in listOf(1, 2, 3, 10, 15, 20, 60)) {
            out += m<NightFn>("rhr.sweep.low$mm", "Lowest $mm-min mean", "1", "Lowest rolling $mm-minute mean heart rate while asleep.") { n, e ->
                lowestRolling(BK.sleepEpochs(n, e).map { if (it.second == SleepStage.AWAKE) null else it.first.bpm }, 2 * mm, maxOf(1, 2 * mm * 8 / 10))
            }
        }
        for (p in listOf(1.0, 5.0, 10.0, 20.0)) {
            out += m<NightFn>("rhr.sweep.p${p.toInt()}", "${p.toInt()}th percentile", "1",
                "The ${p.toInt()}th percentile of sleep heart rate, a floor that ignores single dips.") { n, e ->
                Stats.percentile(BK.sleepEpochs(n, e).filter { it.second != SleepStage.AWAKE }.mapNotNull { it.first.bpm }, p)
            }
        }
        val parts: List<Triple<String, String, (SleepStage) -> Boolean>> = listOf(
            Triple("deep", "Deep sleep mean") { it == SleepStage.DEEP },
            Triple("nonrem", "Light + deep mean") { it == SleepStage.LIGHT || it == SleepStage.DEEP },
            Triple("sleepmedian", "Sleep median") { it != SleepStage.AWAKE },
        )
        for ((id, name, keep) in parts) {
            out += m<NightFn>("rhr.sweep.$id", name, "1", "$name of heart rate.") { n, e ->
                val v = BK.sleepEpochs(n, e).filter { keep(it.second) }.mapNotNull { it.first.bpm }
                if (id == "sleepmedian") BK.median(v) else Stats.mean(v)
            }
        }
        out += m<NightFn>("rhr.sweep.last3h", "Last 3 h mean", "1", "Mean sleep heart rate over the last 3 hours before waking.") { n, e ->
            Stats.mean(BK.sleepEpochs(n, e).filter { it.second != SleepStage.AWAKE && it.first.start >= n.outOfBed.addingTimeInterval(-3.0 * 3600) }.mapNotNull { it.first.bpm })
        }
        out += m<NightFn>("rhr.sweep.lastdeep", "Last deep sleep mean", "1", "Mean heart rate in the night's last deep-sleep stretch.") { n, e ->
            val p = BK.sleepEpochs(n, e)
            val j = p.indexOfLast { it.second == SleepStage.DEEP }
            if (j < 0) return@m null
            var i = j
            while (i > 0 && p[i - 1].second == SleepStage.DEEP) i -= 1
            Stats.mean((i..j).mapNotNull { p[it].first.bpm })
        }
        return out
    }

    val all: List<Method<NightFn>> by lazy { core + sweep }
}

// MARK: Sleep

object SleepMethods {
    val core: List<Method<SleepFn>> = listOf(
        m<SleepFn>("sleep.wateen.1", "Wateen", "1", "Longest still, low-HR run (gaps up to 20 min bridged); stages from HR, HRV and stillness.") { e -> SleepAnalyzer.analyze(e) },
        m<SleepFn>("sleep.noop.1", "NOOP", "1", "15-min stillness window (70 % still), 20-min gap breaks, 60-min minimum; percentile bands (HR p25/p70, RMSSD p70, HR variability p65), 5-epoch smoothing, no REM in the first 15 min, deep kept to the first third. No respiration.") { e -> noop(e) },
        m<SleepFn>("sleep.openstrap.1", "OpenStrap", "1", "Longest immobile block (gaps under 30 min bridged); wake from local arousal HR; REM and deep from weighted robust z of beat-to-beat change, SDNN and HR spread. LF/HF left out.") { e -> openstrap(e) },
    )

    fun still(x: Epoch): Boolean {
        x.motion?.let { return it == MotionState.SLEEP || it == MotionState.STILL }
        x.movement?.let { return it < 0.01 }
        return x.steps == 0
    }

    fun spine(e: List<Epoch>, windowEpochs: Int, stillFrac: Double, gapMin: Double, mergeMin: Double, minMin: Double): IntRange? {
        if (e.isEmpty()) return null
        val s = e.map(::still)
        val half = windowEpochs / 2
        val sleepy = BooleanArray(e.size)
        for (i in e.indices) {
            val lo = maxOf(0, i - half)
            val hi = minOf(e.size - 1, i + half)
            var n = 0
            for (k in lo..hi) if (s[k]) n++
            sleepy[i] = n.toDouble() / (hi - lo + 1) >= stillFrac
        }
        // Half-open runs [a, b).
        val runs = mutableListOf<IntArray>()
        var start: Int? = null
        for (i in 0..e.size) {
            val gap = i > 0 && i < e.size && e[i].start.timeIntervalSince(e[i - 1].start) > gapMin * 60
            val on = i < e.size && sleepy[i]
            val st = start
            if (st != null && (!on || gap)) { runs += intArrayOf(st, i); start = null }
            if (on && start == null) start = i
        }
        val merged = mutableListOf<IntArray>()
        for (r in runs) {
            val last = merged.lastOrNull()
            if (last != null) {
                val between = e[r[0]].start.timeIntervalSince(e[last[1] - 1].start)
                val dataGap = (last[1]..r[0]).any { j -> e[j].start.timeIntervalSince(e[j - 1].start) > gapMin * 60 }
                if (between <= mergeMin * 60 && !dataGap) { merged[merged.size - 1] = intArrayOf(last[0], r[1]); continue }
            }
            merged += r
        }
        val b = merged.maxByOrNull { it[1] - it[0] } ?: return null
        if ((b[1] - b[0]) / 2.0 < minMin) return null
        return b[0] until b[1]
    }

    private class F(val hr: Double?, val rmssd: Double?, val hrVar: Double?, val moveFrac: Double, val clock: Double)

    data class StageParams(
        val hrLo: Double = 25.0, val hrHi: Double = 70.0, val rmHi: Double = 70.0, val varHi: Double = 65.0, val smooth: Int = 5,
        val moveStill: Double = 0.10, val moveAwake: Double = 0.15,
    )

    fun stageNOOP(n: List<Epoch>, p: StageParams): List<SleepStage> {
        val f = n.indices.map { i ->
            val lo = maxOf(0, i - 5)
            val hi = minOf(n.size - 1, i + 5)
            val w = n.subList(lo, hi + 1)
            val hrs = w.mapNotNull { it.bpm }
            F(n[i].bpm ?: Stats.mean(hrs), BK.rmssd(BK.malik(w.flatMap { it.rr }), 10), Stats.sd(hrs),
                w.count { !still(it) }.toDouble() / w.size, i.toDouble() / maxOf(1, n.size - 1))
        }
        val hrLo = Stats.percentile(f.mapNotNull { it.hr }, p.hrLo)
        val hrHi = Stats.percentile(f.mapNotNull { it.hr }, p.hrHi)
        val rmHi = Stats.percentile(f.mapNotNull { it.rmssd }, p.rmHi)
        val varHi = Stats.percentile(f.mapNotNull { it.hrVar }, p.varHi)
        var labels = f.map { x ->
            val hrLow = x.hr?.let { h -> hrLo?.let { h <= it } ?: false } ?: false
            val hrHigh = x.hr?.let { h -> hrHi?.let { h >= it } ?: false } ?: false
            val parasymp = x.rmssd?.let { v -> rmHi?.let { v >= it } ?: false } ?: true
            val varHigh = x.hrVar?.let { v -> varHi?.let { v >= it } ?: false } ?: false
            val isStill = x.moveFrac <= p.moveStill
            val moving = x.moveFrac >= p.moveAwake
            when {
                moving && (hrHigh || varHigh || x.hr == null) -> SleepStage.AWAKE
                isStill && parasymp && hrLow -> SleepStage.DEEP
                isStill && hrHigh && varHigh -> SleepStage.REM
                else -> SleepStage.LIGHT
            }
        }
        labels = BK.modeFilter(labels, p.smooth)
        val out = labels.toMutableList()
        val onset = out.indexOfFirst { it != SleepStage.AWAKE }.let { if (it < 0) 0 else it }
        val hasEarlyDeep = out.indices.any { out[it] == SleepStage.DEEP && f[it].clock <= 1.0 / 3 }
        for (i in out.indices) {
            if (i < onset) continue
            if (out[i] == SleepStage.REM && i - onset < 30) out[i] = SleepStage.LIGHT
            if (out[i] == SleepStage.DEEP && f[i].clock > 1.0 / 3 && hasEarlyDeep) out[i] = SleepStage.LIGHT
        }
        return out
    }

    fun liveOnly(n: List<Epoch>) = n.none { it.motion != null || it.movement != null }

    fun noop(all: List<Epoch>): SleepNight? {
        val e = all.sortedBy { it.start.t }
        val r = spine(e, 30, 0.70, 20.0, 15.0, 60.0) ?: return null
        val n = e.subList(r.first, r.last + 1)
        return BK.night(n, stageNOOP(n, StageParams()), liveOnly(n))
    }

    fun openstrap(all: List<Epoch>): SleepNight? {
        val e = all.sortedBy { it.start.t }
        val r = spine(e, 10, 1.0, 30.0, 30.0, 60.0) ?: return null
        val n = e.subList(r.first, r.last + 1)
        fun rr(i: Int, k: Int) = (maxOf(0, i - k)..minOf(n.size - 1, i + k)).flatMap { n[it].rr }.filter { it.r() }
        val rk: List<Double?> = n.indices.map { i ->
            val ihr = rr(i, 3).map { 60000 / it }
            if (ihr.size < 16) null else Stats.mean((1 until ihr.size).map { abs(ihr[it] - ihr[it - 1]) })
        }
        val sdnn: List<Double?> = n.indices.map { i -> val x = rr(i, 5); if (x.size >= 5) Stats.sd(x) else null }
        val hrSd: List<Double?> = n.indices.map { i -> Stats.sd((maxOf(0, i - 3)..minOf(n.size - 1, i + 3)).mapNotNull { n[it].bpm }) }
        fun z(x: List<Double?>): List<Double?> {
            val v = x.filterNotNull()
            val md = BK.median(v)
            val s = BK.mad(v)
            if (md == null || s == null || s <= 0) return x.map { null }
            return x.map { it?.let { (it - md) / s } }
        }
        val zRk = z(rk)
        val zSd = z(sdnn)
        val zHs = z(hrSd)
        fun score(i: Int, w0: Double, w1: Double, w2: Double): Double? {
            var s = 0.0
            var t = 0.0
            zRk[i]?.let { s += w0 * it; t += abs(w0) }
            zSd[i]?.let { s += w1 * it; t += abs(w1) }
            zHs[i]?.let { s += w2 * it; t += abs(w2) }
            return if (t > 0) s / t * (abs(w0) + abs(w1) + abs(w2)) else null
        }
        val hrs = n.map { it.bpm }
        var labels = n.indices.map { i ->
            val lo = maxOf(0, i - 180)
            val hi = minOf(n.size - 1, i + 180)
            val local = (lo..hi).mapNotNull { hrs[it] }
            val h = hrs[i]
            val med = BK.median(local)
            if (h == null || med == null) return@map SleepStage.LIGHT
            if (h >= med + maxOf(6.0, Stats.sd(local) ?: 0.0)) return@map SleepStage.AWAKE
            if (!still(n[i]) && h >= med) return@map SleepStage.AWAKE
            val p25 = Stats.percentile(local, 25.0) ?: med
            val rem = score(i, 0.43, 0.32, 0.27)
            if (rem != null && rem > 0.5 && h >= p25) return@map SleepStage.REM
            val deep = score(i, -0.53, -0.41, -0.43)
            if (deep != null && deep > 0.3) return@map SleepStage.DEEP
            SleepStage.LIGHT
        }
        labels = BK.modeFilter(labels, 3)
        val out = labels.toMutableList()
        var i = 0
        while (i < out.size) {
            if (out[i] != SleepStage.DEEP) { i += 1; continue }
            var j = i
            while (j < out.size && out[j] == SleepStage.DEEP) j += 1
            if (j - i < 6) for (k in i until j) out[k] = SleepStage.LIGHT
            i = j
        }
        return BK.night(n, out, liveOnly(n))
    }

    /** Cole-Kripke (1992) style actigraphy: weighted movement over ±4 minutes. */
    fun coleKripke(e: List<Epoch>, scale: Double): IntRange? {
        val byMin = LinkedHashMap<Int, MutableList<Int>>()
        for (i in e.indices) byMin.getOrPut((e[i].start.t / 60).toInt()) { mutableListOf() } += i
        val mins = byMin.keys.sorted()
        val act = mins.map { k -> byMin[k]!!.map { e[it].movement ?: (if (still(e[it])) 0.0 else 0.05) }.total() * scale }
        val w = listOf(106.0, 54.0, 58.0, 76.0, 230.0, 74.0, 67.0)
        val sleep = mins.indices.map { i ->
            var d = 0.0
            w.forEachIndexed { j, wj -> val k = i + j - 4; if (k >= 0 && k < act.size) d += wj * act[k] }
            0.001 * d < 1
        }
        val runs = mutableListOf<IntArray>()
        var i = 0
        while (i < sleep.size) {
            if (!sleep[i]) { i += 1; continue }
            var j = i
            while (j < sleep.size && sleep[j]) j += 1
            val last = runs.lastOrNull()
            if (last != null && i - last[1] <= 10) runs[runs.size - 1] = intArrayOf(last[0], j) else runs += intArrayOf(i, j)
            i = j
        }
        val b = runs.maxByOrNull { it[1] - it[0] } ?: return null
        if (b[1] - b[0] < 60) return null
        val first = byMin[mins[b[0]]]!!.min()
        val last = byMin[mins[b[1] - 1]]!!.max()
        return first..last
    }

    private val sweep: List<Method<SleepFn>> get() {
        val out = mutableListOf<Method<SleepFn>>()
        fun make(id: String, name: String, note: String, sp: (List<Epoch>) -> IntRange?, p: StageParams): Method<SleepFn> =
            m<SleepFn>("sleep.sweep.$id", name, "1", note) { all ->
                val e = all.sortedBy { it.start.t }
                val r = sp(e) ?: return@m null
                val n = e.subList(r.first, r.last + 1)
                BK.night(n, stageNOOP(n, p), liveOnly(n))
            }
        for (frac in listOf(0.6, 0.8, 0.9)) {
            for (win in listOf(10, 30)) {
                val pc = (frac * 100).toInt()
                out += make("still$pc.w$win", "Stillness $pc %, ${win / 2}-min window",
                    "Sleep is the longest run where $pc % of a ${win / 2}-minute window is still; NOOP-style stages.",
                    { spine(it, win, frac, 20.0, 15.0, 60.0) }, StageParams())
            }
        }
        for (merge in listOf(5.0, 30.0, 45.0)) {
            out += make("merge${merge.toInt()}", "Wake gaps up to ${merge.toInt()} min joined",
                "NOOP detection, but wake stretches up to ${merge.toInt()} minutes stay inside the night.",
                { spine(it, 30, 0.7, 20.0, merge, 60.0) }, StageParams())
        }
        val defSpine: (List<Epoch>) -> IntRange? = { spine(it, 30, 0.7, 20.0, 15.0, 60.0) }
        val stageSets = listOf(
            Triple("deepwide", "More deep (HR p35, HRV p60)", StageParams(hrLo = 35.0, rmHi = 60.0)),
            Triple("deepnarrow", "Less deep (HR p15, HRV p80)", StageParams(hrLo = 15.0, rmHi = 80.0)),
            Triple("remwide", "More REM (HR p60, var p55)", StageParams(hrHi = 60.0, varHi = 55.0)),
            Triple("remnarrow", "Less REM (HR p80, var p75)", StageParams(hrHi = 80.0, varHi = 75.0)),
            Triple("smooth3", "Light smoothing (3 epochs)", StageParams(smooth = 3)),
            Triple("smooth9", "Heavy smoothing (9 epochs)", StageParams(smooth = 9)),
            Triple("wakeeasy", "Wake from smaller movements", StageParams(moveStill = 0.05, moveAwake = 0.08)),
            Triple("wakehard", "Wake only from bigger movements", StageParams(moveStill = 0.15, moveAwake = 0.25)),
        )
        for ((id, name, p) in stageSets) out += make(id, name, "NOOP detection with adjusted stage cut-offs: ${name.lowercase()}.", defSpine, p)
        for (scale in listOf(1.0, 3.0)) {
            out += make("colekripke${scale.toInt()}", "Cole-Kripke actigraphy ×${scale.toInt()}",
                "Sleep/wake from the Cole-Kripke 1992 weighted movement score (movement scaled ×${scale.toInt()}), NOOP-style stages.",
                { coleKripke(it, scale * 100) }, StageParams())
        }
        out += m<SleepFn>("sleep.sweep.wateen-noopstages", "Wateen window, NOOP stages", "1", "Wateen's sleep window, staged with NOOP's rules.") { all ->
            val e = all.sortedBy { it.start.t }
            val w = SleepAnalyzer.analyze(e) ?: return@m null
            val n = e.filter { it.start >= w.inBed && it.start < w.outOfBed }
            BK.night(n, stageNOOP(n, StageParams()), liveOnly(n))
        }
        return out
    }

    val all: List<Method<SleepFn>> by lazy { core + sweep }
}

// MARK: Recovery

data class RecoveryInput(val hrv: Double, val restingHR: Double, val asleepHours: Double, val efficiency: Double, val skinTemp: Double?)

object RecoveryMethods {
    val core: List<Method<RecoveryFn>> = listOf(
        m<RecoveryFn>("rec.wateen.1", "Wateen", "1", "z blend on ln RMSSD (0.55), resting HR (0.25), sleep vs need (0.20); 55 + 20 z.") { t, h, need -> wateen(t, h, need) },
        m<RecoveryFn>("rec.noop.1", "NOOP", "1", "HRV 0.55, resting HR 0.20, sleep 0.15 (centre 85 %, scale 0.12), skin temp 0.05; z with spread x 1.253; logistic k 1.6, offset -0.2 (z 0 is about 58 %). 4+ nights. Respiration left out.") { t, h, need -> noop(t, h, need) },
        m<RecoveryFn>("rec.openstrap.1", "OpenStrap", "1", "Robust z (median, MAD); HRV and resting HR averaged as one autonomic input (0.70), skin temp 0.10; logistic 100/(1+e^-z), calibrated after 14 prior scores. 14+ nights. Respiration left out.") { t, h, need -> openstrap(t, h, need) },
    )

    fun wateen(t: RecoveryInput, h: List<RecoveryInput>, need: Double): Double? {
        val hist = h.takeLast(30)
        if (hist.size < 3) return null
        val lnv = hist.map { ln(it.hrv) }
        val rhr = hist.map { it.restingHR }
        val lm = Stats.mean(lnv) ?: return null
        val ls = Stats.sd(lnv) ?: return null
        val rm = Stats.mean(rhr) ?: return null
        val rs = Stats.sd(rhr) ?: return null
        val hz = (ln(t.hrv) - lm) / maxOf(ls, 0.05)
        val rz = (t.restingHR - rm) / maxOf(rs, 1.0)
        val sleep = minOf(1.0, maxOf(-2.0, (t.asleepHours / need - 0.85) / 0.15))
        val z = 0.55 * hz - 0.25 * rz + 0.20 * sleep
        return minOf(99.0, maxOf(1.0, 55 + 20 * z))
    }

    fun noop(t: RecoveryInput, h: List<RecoveryInput>, need: Double): Double? {
        val hist = h.takeLast(30)
        if (hist.size < 4) return null
        fun zs(x: Double, v: List<Double>): Double? {
            val mm = Stats.mean(v) ?: return null
            val spread = v.map { abs(it - mm) }.total() / v.size
            return (x - mm) / maxOf(1.253 * spread, 1e-9)
        }
        val terms = mutableListOf<Pair<Double, Double>>()
        zs(t.hrv, hist.map { it.hrv })?.let { terms += it to 0.55 }
        zs(t.restingHR, hist.map { it.restingHR })?.let { terms += -it to 0.20 }
        val perf = minOf(1.0, t.asleepHours / need)
        terms += (perf - 0.85) / 0.12 to 0.15
        val temps = hist.mapNotNull { it.skinTemp }
        val st = t.skinTemp
        val tm = Stats.mean(temps)
        if (st != null && tm != null && temps.size >= 4) terms += -abs(st - tm) / 1.0 to 0.05
        var w = 0.0
        for (x in terms) w += x.second
        if (w <= 0) return null
        var zz = 0.0
        for (x in terms) zz += x.first * x.second
        val z = zz / w
        return 100 / (1 + exp(-1.6 * (z + 0.20)))
    }

    fun openstrapZ(t: RecoveryInput, hist: List<RecoveryInput>): Double? {
        fun rz(x: Double, v: List<Double>): Double? {
            val mm = BK.median(v) ?: return null
            val s = BK.mad(v) ?: return null
            if (s <= 0) return null
            return (x - mm) / s
        }
        val hz = rz(t.hrv, hist.map { it.hrv }) ?: return null
        val rr = rz(t.restingHR, hist.map { it.restingHR }) ?: return null
        val terms = mutableListOf((hz - rr) / 2 to 0.70)
        val temps = hist.mapNotNull { it.skinTemp }
        val st = t.skinTemp
        if (st != null && temps.size >= 14) rz(st, temps)?.let { terms += -it to 0.10 }
        var w = 0.0
        for (x in terms) w += x.second
        var s = 0.0
        for (x in terms) s += x.first * x.second
        return s / w
    }

    fun openstrap(t: RecoveryInput, h: List<RecoveryInput>, need: Double): Double? {
        if (h.size < 14) return null
        val z = openstrapZ(t, h.takeLast(60)) ?: return null
        val prior = mutableListOf<Double>()
        for (i in 14 until h.size) openstrapZ(h[i], h.subList(maxOf(0, i - 60), i))?.let { prior += it }
        if (prior.size >= 14) {
            val md = BK.median(prior)
            if (md != null) {
                val sigma = maxOf(0.3, BK.mad(prior) ?: 0.3)
                val centre = minOf(0.5, maxOf(-0.5, md))
                return 100 / (1 + exp(-0.65 * (z - centre) / sigma))
            }
        }
        return 100 / (1 + exp(-z))
    }

    fun phi(z: Double) = 0.5 * (1 + Erf.erf(z / sqrt(2.0)))

    private val sweep: List<Method<RecoveryFn>> get() {
        val out = mutableListOf<Method<RecoveryFn>>()
        data class W(val id: String, val name: String, val h: Double, val r: Double, val s: Double, val t: Double)
        val weights = listOf(
            W("hrv", "HRV only", 1.0, 0.0, 0.0, 0.0), W("hrvrhr", "HRV + resting HR", 0.7, 0.3, 0.0, 0.0),
            W("full", "HRV, resting HR, sleep", 0.55, 0.25, 0.20, 0.0), W("temp", "HRV, resting HR, sleep, temp", 0.5, 0.2, 0.2, 0.1),
            W("hrvheavy", "HRV-heavy blend", 0.75, 0.15, 0.10, 0.0),
        )
        for (wt in weights) {
            for (days in listOf(7, 14, 30, 60)) {
                for (robust in listOf(false, true)) {
                    for (curve in listOf("linear", "cdf")) {
                        val id = "rec.sweep.${wt.id}.${days}d.${if (robust) "robust" else "sd"}.$curve"
                        val note = "${wt.name}; last $days nights as baseline; z from ${if (robust) "median and MAD" else "mean and SD"} on ln HRV; mapped ${if (curve == "cdf") "by the normal curve (100 × Φ(z))" else "linearly (55 + 20 z)"}."
                        out += m<RecoveryFn>(id, "${wt.name}, $days d, ${if (robust) "robust" else "SD"}, $curve", "1", note) { t, h, need ->
                            val hist = h.takeLast(days)
                            if (hist.size < minOf(days, 4)) return@m null
                            fun z(x: Double, v: List<Double>, floor: Double): Double? {
                                if (robust) {
                                    val mm = BK.median(v) ?: return null
                                    val s = BK.mad(v) ?: return null
                                    return (x - mm) / maxOf(s, floor)
                                }
                                val mm = Stats.mean(v) ?: return null
                                val s = Stats.sd(v) ?: return null
                                return (x - mm) / maxOf(s, floor)
                            }
                            val hz = z(ln(t.hrv), hist.map { ln(it.hrv) }, 0.05) ?: return@m null
                            val rz = z(t.restingHR, hist.map { it.restingHR }, 1.0) ?: return@m null
                            val sleep = minOf(1.0, maxOf(-2.0, (t.asleepHours / need - 0.85) / 0.15))
                            var tz = 0.0
                            val temps = hist.mapNotNull { it.skinTemp }
                            val st = t.skinTemp
                            if (wt.t > 0 && st != null && temps.size >= 4) Stats.mean(temps)?.let { tz = -abs(st - it) / 0.3 }
                            val s = wt.h * hz - wt.r * rz + wt.s * sleep + wt.t * tz
                            val v = if (curve == "cdf") 100 * phi(s) else 55 + 20 * s
                            minOf(99.0, maxOf(1.0, v))
                        }
                    }
                }
            }
        }
        return out
    }

    val all: List<Method<RecoveryFn>> by lazy { core + sweep }
}

// MARK: Strain

object StrainMethods {
    val core: List<Method<StrainFn>> = listOf(
        m<StrainFn>("strain.wateen.1", "Wateen", "1", "Banister TRIMP per minute; 21 x (1 - e^(-TRIMP/250)).") { e, r, a, f ->
            if (e.count { it.bpm != null } >= 20) StrainScore(e, r, a, f).strain else null
        },
        m<StrainFn>("strain.noop.1", "NOOP", "1", "Edwards-style zones on % heart-rate reserve (50/60/70/80/90 % weigh 1-5) x minutes; 21 x ln(TRIMP+1) / ln 7201.") { e, r, a, _ -> noop(e, r, a) },
        m<StrainFn>("strain.openstrap.1", "OpenStrap", "1", "Banister per minute, minus the day's quiet-waking load (median HRR); exercise minutes (40 %+ HRR) count in full; 21 x ln(1 + 14u) / ln 15, u = net/400.") { e, r, a, f -> openstrap(e, r, a, f) },
    )

    private fun byMinute(e: List<Epoch>): LinkedHashMap<Int, MutableList<Epoch>> {
        val g = LinkedHashMap<Int, MutableList<Epoch>>()
        for (x in e) if (x.bpm != null) g.getOrPut((x.start.t / 60).toInt()) { mutableListOf() } += x
        return g
    }

    fun minutes(e: List<Epoch>, rest: Double, age: Int): List<Double> = hrr(e, rest, 208 - 0.7 * age)

    fun hrr(e: List<Epoch>, rest: Double, hrMax: Double): List<Double> {
        val g = byMinute(e)
        return g.keys.sorted().mapNotNull { k -> Stats.mean(g[k]!!.mapNotNull { it.bpm })?.let { minOf(1.0, maxOf(0.0, (it - rest) / maxOf(1.0, hrMax - rest))) } }
    }

    fun noop(e: List<Epoch>, rest: Double, age: Int): Double? {
        val x = minutes(e, rest, age)
        if (x.size < 10) return null
        fun zone(v: Double) = when { v >= 0.9 -> 5.0; v >= 0.8 -> 4.0; v >= 0.7 -> 3.0; v >= 0.6 -> 2.0; v >= 0.5 -> 1.0; else -> 0.0 }
        val trimp = x.map(::zone).total()
        return minOf(21.0, 21 * ln(trimp + 1) / ln(7201.0))
    }

    fun openstrap(e: List<Epoch>, rest: Double, age: Int, female: Boolean): Double? {
        val x = minutes(e, rest, age)
        if (x.size < 10) return null
        val c = if (female) 0.86 else 0.64
        val b = if (female) 1.67 else 1.92
        fun load(v: Double) = v * c * exp(b * v)
        val living = x.filter { it < 0.40 }
        val q = if (living.size >= 60) minOf(0.40, BK.median(living) ?: 0.0) else 0.0
        var exercise = 0.0
        for (v in x) if (v >= 0.40) exercise = exercise + load(v) - load(q)
        var ln0 = 0.0
        for (v in living) ln0 = ln0 + load(v) - load(q)
        val livingNet = maxOf(0.0, ln0)
        val u = minOf(1.0, maxOf(0.0, exercise + livingNet) / 400)
        return 21 * ln(1 + u * 14) / ln(15.0)
    }

    fun edwards(p: Double): Double = if (p < 0.5) 0.0 else minOf(5.0, floor((p - 0.5) / 0.1) + 1)
    fun lucia(p: Double): Double = if (p < 0.5) 0.0 else if (p < 0.7) 1.0 else if (p < 0.85) 2.0 else 3.0

    private val sweep: List<Method<StrainFn>> get() {
        val out = mutableListOf<Method<StrainFn>>()
        val maxes: List<Triple<String, String, (Int) -> Double>> = listOf(
            Triple("tanaka", "Tanaka") { 208 - 0.7 * it }, Triple("fox", "Fox 220 − age") { 220.0 - it },
            Triple("gellish", "Gellish") { 207 - 0.7 * it }, Triple("nes", "Nes") { 211 - 0.64 * it },
        )
        for ((mid, mname, hm) in maxes) {
            for (k in listOf(150.0, 200.0, 300.0, 400.0)) {
                out += m<StrainFn>("strain.sweep.banister.$mid.${k.toInt()}", "Banister, $mname, scale ${k.toInt()}", "1",
                    "Banister TRIMP per minute with HR max by $mname; 21 × (1 − e^(−TRIMP/${k.toInt()})).") { e, rest, age, female ->
                    val x = hrr(e, rest, hm(age))
                    if (x.size < 10) return@m null
                    val a = if (female) 0.86 else 0.64
                    val b = if (female) 1.67 else 1.92
                    var t = 0.0
                    for (v in x) t += v * a * exp(b * v)
                    21 * (1 - exp(-t / k))
                }
            }
            for (big in listOf(1000.0, 3000.0)) {
                out += m<StrainFn>("strain.sweep.banisterlog.$mid.${big.toInt()}", "Banister log, $mname, ${big.toInt()}", "1",
                    "Banister TRIMP with HR max by $mname; 21 × ln(TRIMP + 1) / ln(${big.toInt()}).") { e, rest, age, female ->
                    val x = hrr(e, rest, hm(age))
                    if (x.size < 10) return@m null
                    val a = if (female) 0.86 else 0.64
                    val b = if (female) 1.67 else 1.92
                    var t = 0.0
                    for (v in x) t += v * a * exp(b * v)
                    minOf(21.0, 21 * ln(t + 1) / ln(big))
                }
            }
        }
        out += m<StrainFn>("strain.sweep.edwardsmax", "Edwards on % HR max", "1",
            "Edwards 1993 zones (50-60 … 90-100 % of HR max weigh 1-5) × minutes; 21 × ln(TRIMP+1)/ln 7201.") { e, _, age, _ ->
            val hm = 208 - 0.7 * age
            val pct = byMinute(e).values.mapNotNull { g -> Stats.mean(g.mapNotNull { it.bpm }) }.map { it / hm }
            if (pct.size < 10) return@m null
            minOf(21.0, 21 * ln(pct.map(::edwards).total() + 1) / ln(7201.0))
        }
        out += m<StrainFn>("strain.sweep.lucia", "Lucia 3-zone", "1",
            "Lucia 2003 TRIMP: minutes below / between / above about 70 % and 85 % of HR max weigh 1, 2, 3 (only minutes above 50 %); 21 × ln(TRIMP+1)/ln 4321.") { e, _, age, _ ->
            val hm = 208 - 0.7 * age
            val pct = byMinute(e).values.mapNotNull { g -> Stats.mean(g.mapNotNull { it.bpm }) }.map { it / hm }
            if (pct.size < 10) return@m null
            minOf(21.0, 21 * ln(pct.map(::lucia).total() + 1) / ln(4321.0))
        }
        return out
    }

    val all: List<Method<StrainFn>> by lazy { core + sweep }
}

// MARK: Respiratory rate

object RespMethods {
    val core: List<Method<NightFn>> = listOf(
        m<NightFn>("resp.wateen.peaks", "Wateen peaks", "1", "Breathing speeds and slows the heart (RSA). R-R detrended by a 7-beat mean; peaks counted per 5-min sleep window; median of windows.") { n, e -> rate(n, e, false) },
        m<NightFn>("resp.wateen.zc", "Wateen crossings", "1", "Same RSA signal, counting zero crossings (two per breath) instead of peaks.") { n, e -> rate(n, e, true) },
    )

    fun rate(n: SleepNight, e: List<Epoch>, zeroCrossings: Boolean): Double? {
        val sleep = BK.sleepEpochs(n, e).filter { it.second != SleepStage.AWAKE }.map { it.first }
        val rates = BK.windows(sleep, 300.0).mapNotNull { w ->
            val rr = BK.malik(w.flatMap { it.rr })
            if (rr.size < 120) return@mapNotNull null
            val d = ArrayList<Double>()
            for (i in 3 until rr.size - 3) { var s = 0.0; for (k in i - 3..i + 3) s += rr[k]; d += rr[i] - s / 7 }
            var count = 0
            if (zeroCrossings) {
                for (i in 1 until d.size) if ((d[i - 1] < 0) != (d[i] < 0)) count += 1
                count /= 2
            } else {
                for (i in 1 until d.size - 1) if (d[i] > d[i - 1] && d[i] >= d[i + 1] && d[i] > 2) count += 1
            }
            val minutes = rr.total() / 60000
            val r = count / maxOf(0.1, minutes)
            if (r in 6.0..30.0) r else null
        }
        return BK.median(rates)
    }

    fun rsa(n: SleepNight, e: List<Epoch>, window: Double, detrend: Int, deepOnly: Boolean, combine: (List<Double>) -> Double?): Double? {
        val sleep = BK.sleepEpochs(n, e).filter { if (deepOnly) it.second == SleepStage.DEEP || it.second == SleepStage.LIGHT else it.second != SleepStage.AWAKE }.map { it.first }
        val h = detrend / 2
        val rates = BK.windows(sleep, window).mapNotNull { w ->
            val rr = BK.malik(w.flatMap { it.rr })
            if (rr.size < (window / 2.5).toInt() || rr.size <= detrend) return@mapNotNull null
            val d = ArrayList<Double>()
            for (i in h until rr.size - h) { var s = 0.0; for (k in i - h..i + h) s += rr[k]; d += rr[i] - s / detrend }
            var count = 0
            for (i in 1 until maxOf(1, d.size - 1)) if (d[i] > d[i - 1] && d[i] >= d[i + 1] && d[i] > 2) count += 1
            val r = count / maxOf(0.1, rr.total() / 60000)
            if (r in 6.0..30.0) r else null
        }
        return combine(rates)
    }

    private val sweep: List<Method<NightFn>> get() {
        val out = mutableListOf<Method<NightFn>>()
        for (w in listOf(120.0, 600.0)) for (k in listOf(5, 9)) {
            out += m<NightFn>("resp.sweep.${w.toInt()}.$k", "Peaks, ${(w / 60).toInt()}-min, $k-beat", "1",
                "RSA peaks per ${(w / 60).toInt()}-minute window with a $k-beat detrend; median of windows.") { n, e -> rsa(n, e, w, k, false, BK::median) }
        }
        out += m<NightFn>("resp.sweep.nonrem", "Peaks, light + deep only", "1", "RSA peaks over light and deep sleep only, where breathing is steadiest.") { n, e ->
            rsa(n, e, 300.0, 7, true, BK::median)
        }
        out += m<NightFn>("resp.sweep.mean", "Peaks, mean of windows", "1", "RSA peaks per 5-minute window, mean instead of median.") { n, e ->
            rsa(n, e, 300.0, 7, false, Stats::mean)
        }
        return out
    }

    val all: List<Method<NightFn>> by lazy { core + sweep }
}

// MARK: Skin temperature

object TempMethods {
    val core: List<Method<NightFn>> = listOf(
        m<NightFn>("temp.wateen.1", "Whole night", "1", "Mean skin temperature over the sleep window.") { n, _ -> n.skinTemp },
        m<NightFn>("temp.settled.1", "Settled sleep", "1", "Mean over sleep only, skipping the first hour while the band warms up.") { n, e ->
            Stats.mean(BK.sleepEpochs(n, e).filter { it.second != SleepStage.AWAKE && it.first.start > n.inBed.addingTimeInterval(3600.0) }
                .mapNotNull { it.first.skinTemp }.filter { it >= Wear.offWristTemp })
        },
    )

    private fun vals(n: SleepNight, e: List<Epoch>, keep: (Pair<Epoch, SleepStage>) -> Boolean) =
        BK.sleepEpochs(n, e).filter(keep).mapNotNull { it.first.skinTemp }.filter { it >= Wear.offWristTemp }

    private val sweep: List<Method<NightFn>> get() = listOf(
        m<NightFn>("temp.sweep.median", "Sleep median", "1", "Median skin temperature while asleep.") { n, e -> BK.median(vals(n, e) { it.second != SleepStage.AWAKE }) },
        m<NightFn>("temp.sweep.p90", "90th percentile", "1", "Upper skin temperature while asleep (the warm plateau).") { n, e -> Stats.percentile(vals(n, e) { it.second != SleepStage.AWAKE }, 90.0) },
        m<NightFn>("temp.sweep.last3h", "Last 3 h", "1", "Mean over the last 3 hours of sleep.") { n, e ->
            Stats.mean(vals(n, e) { it.second != SleepStage.AWAKE && it.first.start >= n.outOfBed.addingTimeInterval(-3.0 * 3600) })
        },
        m<NightFn>("temp.sweep.deep", "Deep sleep", "1", "Mean over deep sleep.") { n, e -> Stats.mean(vals(n, e) { it.second == SleepStage.DEEP }) },
    )

    val all: List<Method<NightFn>> by lazy { core + sweep }
}

// MARK: Calories

data class BakeoffProfile(val age: Int, val female: Boolean, val weightKg: Double?, val heightCm: Double?) {
    /** Mifflin-St Jeor (1990), kcal per day. */
    val bmr: Double? get() {
        val w = weightKg ?: return null
        val h = heightCm ?: return null
        return 10 * w + 6.25 * h - 5.0 * age + (if (female) -161 else 5)
    }

    /** Keytel et al. (2005), kcal per minute. */
    fun keytel(hr: Double): Double? {
        val w = weightKg ?: return null
        val a = age.toDouble()
        val kj = if (female) (-20.4022 + 0.4472 * hr - 0.1263 * w + 0.074 * a) else (-55.0969 + 0.6309 * hr + 0.1988 * w + 0.2017 * a)
        return maxOf(0.0, kj / 4.184)
    }
}

object CalorieMethods {
    val core: List<Method<CalorieFn>> = listOf(
        m<CalorieFn>("kcal.keytel.1", "Keytel + BMR", "1", "Resting burn from Mifflin-St Jeor; minutes at 30 %+ of heart-rate reserve use Keytel 2005's heart-rate formula instead.") { e, mins, rest, p ->
            total(e, mins, rest, p, p.bmr, 0.30, 1.0)
        },
        m<CalorieFn>("kcal.keytel.40", "Keytel from 40 %", "1", "Same, but only minutes at 40 %+ of heart-rate reserve count as active.") { e, mins, rest, p ->
            total(e, mins, rest, p, p.bmr, 0.40, 1.0)
        },
    )

    fun harris(p: BakeoffProfile): Double? {
        val w = p.weightKg ?: return null
        val h = p.heightCm ?: return null
        val a = p.age.toDouble()
        return if (p.female) 447.593 + 9.247 * w + 3.098 * h - 4.330 * a else 88.362 + 13.397 * w + 4.799 * h - 5.677 * a
    }

    fun total(e: List<Epoch>, minutes: Double, rest: Double, p: BakeoffProfile, bmr: Double?, activeFrom: Double, scale: Double): Double? {
        if (bmr == null || e.count { it.bpm != null } < 120) return null
        val perMin = bmr / 1440
        val hrMax = 208 - 0.7 * p.age
        var kcal = minutes * perMin
        for (x in StrainMethods.minutes(e, rest, p.age)) {
            if (x < activeFrom) continue
            val k = p.keytel(rest + x * (hrMax - rest))
            if (k != null && k > perMin) kcal += (k - perMin) * scale
        }
        return kcal
    }

    private val sweep: List<Method<CalorieFn>> get() {
        val out = mutableListOf<Method<CalorieFn>>()
        for ((bid, bname) in listOf("mifflin" to "Mifflin", "harris" to "Harris-Benedict")) {
            for (from in listOf(0.20, 0.25, 0.35, 0.50)) {
                val pc = (from * 100).swiftInt()
                out += m<CalorieFn>("kcal.sweep.$bid.$pc", "Keytel from $pc %, $bname", "1",
                    "Resting burn from $bname; minutes at $pc %+ of heart-rate reserve use Keytel 2005.") { e, mins, rest, p ->
                    total(e, mins, rest, p, if (bid == "mifflin") p.bmr else harris(p), from, 1.0)
                }
            }
        }
        for (s in listOf(0.8, 1.2)) {
            val label = String.format(java.util.Locale.US, "%.1f", s)
            out += m<CalorieFn>("kcal.sweep.scale${(s * 100).swiftInt()}", "Keytel ×$label", "1",
                "Keytel from 30 % with active calories scaled by $label.") { e, mins, rest, p -> total(e, mins, rest, p, p.bmr, 0.30, s) }
        }
        return out
    }

    val all: List<Method<CalorieFn>> by lazy { core + sweep }
}

/** Swift's Int(Double): truncation (e.g. 0.35 * 100 = 35.0000…01 -> 35, 0.29*100 -> 28). */
private fun Double.swiftInt(): Int = this.toInt()
