package com.wateen.shared.bakeoff

import com.wateen.shared.band.MotionState
import com.wateen.shared.health.*
import com.wateen.shared.time.Moment
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

// Port of Methods.swift: Wateen's own versions, and re-implementations (from their
// documented formulas, not copied code) of what NOOP and OpenStrap describe.

@Serializable
enum class BakeoffMetric(val title: String, val unit: String, val group: Group) {
    recovery("Recovery", "%", Group.RECOVERY), hrv("HRV", "ms", Group.RECOVERY), restingHR("Resting HR", "bpm", Group.RECOVERY),
    respiratoryRate("Respiratory rate", "/min", Group.RECOVERY), skinTemp("Skin temperature", "°C", Group.RECOVERY), spo2("Blood oxygen", "%", Group.RECOVERY),
    sleepTime("Time asleep", "min", Group.SLEEP), inBed("Time in bed", "min", Group.SLEEP), efficiency("Sleep efficiency", "%", Group.SLEEP),
    lightMin("Light sleep", "min", Group.SLEEP), deepMin("Deep sleep", "min", Group.SLEEP), remMin("REM sleep", "min", Group.SLEEP),
    awakeMin("Awake in bed", "min", Group.SLEEP), stages("Stage timeline", "% agree", Group.SLEEP),
    sleepPerformance("Sleep performance", "%", Group.SLEEP), sleepNeed("Sleep need", "min", Group.SLEEP), sleepDebt("Sleep debt", "min", Group.SLEEP),
    strain("Day strain", "", Group.DAY), calories("Calories", "kcal", Group.DAY), dayAvgHR("Day average HR", "bpm", Group.DAY), dayMaxHR("Day max HR", "bpm", Group.DAY),
    workoutFound("Workouts found", "%", Group.WORKOUTS), workoutStrain("Workout strain", "", Group.WORKOUTS), workoutAvgHR("Workout average HR", "bpm", Group.WORKOUTS),
    workoutMaxHR("Workout max HR", "bpm", Group.WORKOUTS), workoutZones("Workout HR zones", "min", Group.WORKOUTS), workoutCalories("Workout calories", "kcal", Group.WORKOUTS);

    enum class Group(val title: String) { RECOVERY("Recovery"), SLEEP("Sleep"), DAY("Strain"), WORKOUTS("Workouts") }
}

data class MethodInfo(val id: String, val name: String, val version: String, val note: String)
class Method<F>(val info: MethodInfo, val run: F) {
    constructor(id: String, name: String, version: String, note: String, run: F) : this(MethodInfo(id, name, version, note), run)
}

/** A night and its epochs, matched once for every version. */
class Slept(val night: SleepNight, val epochs: List<Epoch>) {
    val pairs by lazy { SleepAnalyzer.matched(night, epochs) }
    val asleep by lazy { pairs.filter { it.second != SleepStage.AWAKE }.map { it.first } }
    private val scopes = HashMap<HRVMethods.Scope, List<Epoch>>()
    internal fun scoped(s: HRVMethods.Scope) = scopes.getOrPut(s) { HRVMethods.scoped(this, s) }
}

/** An evening's epochs, with what several sleep versions share worked out once. */
class Evening(all: List<Epoch>) {
    val epochs = all.sortedBy { it.start.t }
    val own by lazy { SleepAnalyzer.analyze(epochs) }
    internal val usualSpine by lazy { SleepMethods.spine(epochs, 30, 0.70, 20.0, 15.0, 60.0) }
    private val signs = HashMap<IntRange, List<SleepMethods.Signs>>()
    internal fun signs(r: IntRange) = signs.getOrPut(r) { SleepMethods.signs(epochs.subList(r.first, r.last + 1)) }
}

/** A stretch's epochs with their minute averages, for strain and calories. */
class Worn(val epochs: List<Epoch>) {
    val beats = epochs.count { it.bpm != null }
    val minuteHR: List<Double> by lazy {
        epochs.filter { it.bpm != null }.groupBy { (it.start.t / 60).toLong() }.entries.sortedBy { it.key }.map { (_, e) -> Stats.mean(e.map { it.bpm!! })!! }
    }
    fun reserve(rest: Double, hrMax: Double) = minuteHR.map { ((it - rest) / maxOf(1.0, hrMax - rest)).coerceIn(0.0, 1.0) }
}

internal object BK {
    fun median(x: List<Double>) = Stats.percentile(x, 50.0)
    /** Median absolute deviation, scaled to an SD. */
    fun mad(x: List<Double>): Double? { val m = median(x) ?: return null; return median(x.map { abs(it - m) })?.let { it * 1.4826 } }
    fun tanaka(age: Int) = 208 - 0.7 * age
    fun beats(e: List<Epoch>): List<Double> = e.flatMap { it.rr }

    /** Malik's local-median filter: 300-2000 ms, beats further than [pct] from the median of the two each side go. */
    fun malik(rr: List<Double>, pct: Double = 0.2): List<Double> {
        val r = rr.filter { it in 300.0..2000.0 }
        if (r.size <= 2) return r
        val near = DoubleArray(4)
        val out = ArrayList<Double>(r.size)
        for (i in r.indices) {
            var n = 0
            for (j in maxOf(0, i - 2)..minOf(r.size - 1, i + 2)) {
                if (j == i) continue
                val v = r[j]
                var k = n++
                while (k > 0 && near[k - 1] > v) { near[k] = near[k - 1]; k-- }
                near[k] = v
            }
            val m = near[n / 2]
            if (abs(r[i] - m) / m <= pct) out += r[i]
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
        return e.groupBy { (it.start.since(first) / seconds).toInt() }.entries.sortedBy { it.key }.map { it.value }
    }
    /** Each label becomes the commonest around it; its own when that is as common. */
    fun modeFilter(s: List<SleepStage>, width: Int): List<SleepStage> {
        val half = width / 2
        return s.indices.map { i ->
            val counts = IntArray(4)
            for (j in maxOf(0, i - half)..minOf(s.size - 1, i + half)) counts[s[j].raw]++
            val best = counts.max()
            if (counts[s[i].raw] == best) s[i] else SleepStage.of(counts.indexOfFirst { it == best })!!
        }
    }

    fun night(e: List<Epoch>, stages: List<SleepStage>): SleepNight? {
        if (e.isEmpty() || stages.size != e.size) return null
        val asleep = stages.count { it != SleepStage.AWAKE }
        val onset = maxOf(0, stages.indexOfFirst { it != SleepStage.AWAKE })
        var wakeups = 0
        var run = 0
        for (k in onset until stages.size) if (stages[k] == SleepStage.AWAKE) run++ else { if (run >= 4) wakeups++; run = 0 }
        val lowest = RHRMethods.lowestRolling(e.zip(stages).map { (x, s) -> if (s == SleepStage.AWAKE) null else x.bpm }, 10, 8)
        val covered = e.count { Wear.onWrist(it) } / maxOf(1.0, e.last().start.since(e.first().start) / 30 + 1)
        return SleepNight(
            inBed = e.first().start, outOfBed = e.last().start + Epoch.LENGTH, stages = stages, asleepMinutes = asleep / 2.0,
            efficiency = asleep.toDouble() / maxOf(1, stages.size), latencyMinutes = onset / 2.0, wakeups = wakeups,
            minutes = SleepStage.entries.associateWith { s -> stages.count { it == s } / 2.0 },
            rmssd = HRV.rmssd(e.indices.filter { stages[it] == SleepStage.LIGHT || stages[it] == SleepStage.DEEP }.flatMap { e[it].rr }),
            restingHR = SleepAnalyzer.restingHR(e, stages) ?: lowest, skinTemp = SleepAnalyzer.skinTemp(e),
            liveOnly = if (e.none { it.motion != null || it.movement != null }) true else null, coverage = minOf(1.0, covered),
            oxygen = BloodOxygen.ofNight(e),
        )
    }
}

typealias NightFn = (Slept) -> Double?

object HRVMethods {
    enum class Scope(val key: String, val title: String) {
        SLEEP("sleep", "all sleep"), NON_REM("nonREM", "light + deep"), DEEP("deep", "deep only"), REM("rem", "REM only"), FIRST("first4h", "first 4 h"), LAST("last4h", "last 4 h")
    }
    internal enum class Combine(val key: String, val title: String, val note: String) {
        MEAN("mean", "mean", "the mean"), MEDIAN("median", "median", "the median"), LN("lnMean", "log-mean", "the mean of ln RMSSD (Plews 2012)"), TRIMMED("trimmed", "trimmed", "a 10 % trimmed mean")
    }

    val core: List<Method<NightFn>> = listOf(
        Method("hrv.wateen.1", "Wateen", "1", "RMSSD over all light and deep sleep beats pooled, 20 % step filter.") { it.night.rmssd },
        Method("hrv.noop.1", "NOOP", "1", "Mean of 5-min RMSSDs across the sleep session; Malik 20 % local-median filter (5 beats), 20+ beats per window.") { windowed(it.asleep, 19, Stats::mean) },
        Method("hrv.openstrap.1", "OpenStrap", "1", "Mean of 300 s window RMSSDs, 20+ clean differences each, 20 % vs neighbour median. Jitter and coverage gates left out.") { s -> windowed(s.pairs.map { it.first }, 20, Stats::mean) },
        Method("hrv.median5.1", "5-min median", "1", "Median of 5-min RMSSDs over sleep (Task Force 1996 short-term windows), 5+ differences each.") { windowed(it.asleep, 5, BK::median) },
        Method("hrv.lastsws.1", "Last deep sleep", "1", "RMSSD of the last 5 minutes of deep sleep of the night, the window Whoop has said it weights.", ::lastDeep),
    )
    val all: List<Method<NightFn>> by lazy { core + hrvSweep() }

    private fun windowed(kept: List<Epoch>, minDiffs: Int, combine: (List<Double>) -> Double?) =
        combine(BK.windows(kept, 300.0).mapNotNull { BK.rmssd(BK.malik(BK.beats(it)), minDiffs) })
    private fun lastDeep(s: Slept): Double? {
        val last = s.pairs.indexOfLast { it.second == SleepStage.DEEP }
        if (last < 0) return null
        var i = last
        while (i > 0 && s.pairs[i - 1].second == SleepStage.DEEP && last - i < 9) i--
        return BK.rmssd(BK.malik(BK.beats(s.pairs.subList(i, last + 1).map { it.first })), 19)
    }
    internal fun scoped(s: Slept, scope: Scope): List<Epoch> {
        val p = s.pairs.filter { it.second != SleepStage.AWAKE }
        return when (scope) {
            Scope.SLEEP -> p
            Scope.NON_REM -> p.filter { it.second != SleepStage.REM }
            Scope.DEEP -> p.filter { it.second == SleepStage.DEEP }
            Scope.REM -> p.filter { it.second == SleepStage.REM }
            Scope.FIRST -> p.filter { it.first.start < s.night.fellAsleep + 4 * 3600.0 }
            Scope.LAST -> p.filter { it.first.start >= s.night.outOfBed - 4 * 3600.0 }
        }.map { it.first }
    }
}

object RHRMethods {
    val core: List<Method<NightFn>> = listOf(
        Method("rhr.wateen.1", "Wateen", "3", "Average of the calmest nine tenths of the sleep (31 Dec 2026; was the median, before 13 Dec the deep-sleep mean, before that the lowest 5-minute mean, which NOOP ships).") { it.night.restingHR },
        Method("rhr.noop.mean", "NOOP session mean", "1", "Mean of all valid HR (30-220) over the sleep session; NOOP's shadow metric, which tracked Whoop more closely in its own test.") { s ->
            Stats.mean(s.pairs.mapNotNull { it.first.bpm }.filter { it in 30.0..220.0 }) },
        Method("rhr.openstrap.1", "OpenStrap", "1", "Lowest rolling 30-minute mean over the night, windows need 90 % of samples on the wrist.") { s -> lowestRolling(s.pairs.map { it.first.bpm }, 60, 54) },
    )
    val all: List<Method<NightFn>> by lazy { core + rhrSweep() }

    fun lowestRolling(hr: List<Double?>, epochs: Int, minValid: Int): Double? {
        if (hr.size < epochs) return null
        var best: Double? = null
        for (i in 0..hr.size - epochs) {
            val v = hr.subList(i, i + epochs).filterNotNull()
            if (v.size >= minValid) Stats.mean(v)?.let { m -> best = minOf(best ?: m, m) }
        }
        return best
    }
}

typealias SleepFn = (Evening) -> SleepNight?

object SleepMethods {
    val core: List<Method<SleepFn>> = listOf(
        Method("sleep.wateen.1", "Wateen", "1", "Longest still, low-HR run (gaps up to 20 min bridged); stages from HR, HRV and stillness.") { it.own },
        Method("sleep.noop.1", "NOOP", "1", "15-min stillness window (70 % still), 20-min gap breaks, 60-min minimum; percentile bands (HR p25/p70, RMSSD p70, HR variability p65), 5-epoch smoothing, no REM in the first 15 min, deep kept to the first third. No respiration.") { e -> staged(e, e.usualSpine, StageParams()) },
        Method("sleep.openstrap.1", "OpenStrap", "1", "Longest immobile block (gaps under 30 min bridged); wake from local arousal HR; REM and deep from weighted robust z of beat-to-beat change, SDNN and HR spread. LF/HF left out.", ::openstrap),
    )
    val all: List<Method<SleepFn>> by lazy { core + sleepSweep() }

    internal data class StageParams(val hrLo: Double = 25.0, val hrHi: Double = 70.0, val rmHi: Double = 70.0, val varHi: Double = 65.0, val smooth: Int = 5,
                                    val moveStill: Double = 0.10, val moveAwake: Double = 0.15)
    internal class Signs(val hr: Double?, val rmssd: Double?, val hrVar: Double?, val moveFrac: Double, val clock: Double)

    internal fun still(x: Epoch): Boolean {
        x.motion?.let { return it == MotionState.SLEEP || it == MotionState.STILL }
        x.movement?.let { return it < 0.01 }
        return x.steps == 0
    }

    /** The longest run where a centred window is mostly still, merged across short wake stretches; data gaps always break. */
    internal fun spine(e: List<Epoch>, window: Int, stillFrac: Double, gapMin: Double, mergeMin: Double, minMin: Double): IntRange? {
        if (e.isEmpty()) return null
        val s = e.map(::still)
        val half = window / 2
        val sleepy = e.indices.map { i ->
            val lo = maxOf(0, i - half); val hi = minOf(e.size - 1, i + half)
            (lo..hi).count { s[it] }.toDouble() / (hi - lo + 1) >= stillFrac
        }
        val runs = mutableListOf<IntRange>()
        var start = -1
        for (i in 0..e.size) {
            val gap = i > 0 && i < e.size && e[i].start.since(e[i - 1].start) > gapMin * 60
            val on = i < e.size && sleepy[i]
            if (start >= 0 && (!on || gap)) { runs += start until i; start = -1 }
            if (on && start < 0) start = i
        }
        val merged = mutableListOf<IntRange>()
        for (r in runs) {
            val last = merged.lastOrNull()
            if (last != null) {
                val between = e[r.first].start.since(e[last.last].start)
                val dataGap = (last.last + 1..r.first).any { e[it].start.since(e[it - 1].start) > gapMin * 60 }
                if (between <= mergeMin * 60 && !dataGap) { merged[merged.size - 1] = last.first..r.last; continue }
            }
            merged += r
        }
        val b = merged.maxByOrNull { it.last - it.first } ?: return null
        return b.takeIf { (it.last - it.first + 1) / 2.0 >= minMin }
    }

    /** Heart rate, its spread, HRV and movement over 5 minutes around each epoch. */
    internal fun signs(n: List<Epoch>): List<Signs> = n.indices.map { i ->
        val w = n.subList(maxOf(0, i - 5), minOf(n.size - 1, i + 5) + 1)
        val hrs = w.mapNotNull { it.bpm }
        Signs(n[i].bpm ?: Stats.mean(hrs), BK.rmssd(BK.malik(BK.beats(w)), 10), Stats.sd(hrs), w.count { !still(it) }.toDouble() / w.size, i.toDouble() / maxOf(1, n.size - 1))
    }

    internal fun stageNOOP(f: List<Signs>, p: StageParams): List<SleepStage> {
        val hrLo = Stats.percentile(f.mapNotNull { it.hr }, p.hrLo); val hrHi = Stats.percentile(f.mapNotNull { it.hr }, p.hrHi)
        val rmHi = Stats.percentile(f.mapNotNull { it.rmssd }, p.rmHi); val varHi = Stats.percentile(f.mapNotNull { it.hrVar }, p.varHi)
        val labels = BK.modeFilter(f.map { x ->
            val hrLow = x.hr != null && hrLo != null && x.hr <= hrLo
            val hrHigh = x.hr != null && hrHi != null && x.hr >= hrHi
            val calm = if (x.rmssd == null) true else rmHi != null && x.rmssd >= rmHi
            val varHigh = x.hrVar != null && varHi != null && x.hrVar >= varHi
            val isStill = x.moveFrac <= p.moveStill
            when {
                x.moveFrac >= p.moveAwake && (hrHigh || varHigh || x.hr == null) -> SleepStage.AWAKE
                isStill && calm && hrLow -> SleepStage.DEEP
                isStill && hrHigh && varHigh -> SleepStage.REM
                else -> SleepStage.LIGHT
            }
        }, p.smooth).toMutableList()
        val onset = maxOf(0, labels.indexOfFirst { it != SleepStage.AWAKE })
        val earlyDeep = labels.indices.any { labels[it] == SleepStage.DEEP && f[it].clock <= 1.0 / 3 }
        for (i in onset until labels.size) {
            if (labels[i] == SleepStage.REM && i - onset < 30) labels[i] = SleepStage.LIGHT
            if (labels[i] == SleepStage.DEEP && f[i].clock > 1.0 / 3 && earlyDeep) labels[i] = SleepStage.LIGHT
        }
        return labels
    }
    internal fun staged(e: Evening, r: IntRange?, p: StageParams): SleepNight? =
        r?.let { BK.night(e.epochs.subList(it.first, it.last + 1), stageNOOP(e.signs(it), p)) }

    private fun openstrap(evening: Evening): SleepNight? {
        val e = evening.epochs
        val r = spine(e, 10, 1.0, 30.0, 30.0, 60.0) ?: return null
        val n = e.subList(r.first, r.last + 1)
        fun near(i: Int, k: Int) = n.subList(maxOf(0, i - k), minOf(n.size - 1, i + k) + 1)
        fun rr(i: Int, k: Int) = BK.beats(near(i, k)).filter { it in 300.0..2000.0 }
        val rk = n.indices.map { i -> rr(i, 3).map { 60000 / it }.let { b -> if (b.size < 16) null else Stats.mean(b.zipWithNext { x, y -> abs(y - x) }) } }
        val sdnn = n.indices.map { i -> rr(i, 5).let { if (it.size >= 5) Stats.sd(it) else null } }
        val spread = n.indices.map { i -> Stats.sd(near(i, 3).mapNotNull { it.bpm }) }
        fun z(x: List<Double?>): List<Double?> {
            val v = x.filterNotNull()
            val m = BK.median(v); val s = BK.mad(v)
            return if (m == null || s == null || s <= 0) x.map { null } else x.map { a -> a?.let { (it - m) / s } }
        }
        val zs = listOf(z(rk), z(sdnn), z(spread))
        fun score(i: Int, w: List<Double>): Double? {
            var s = 0.0
            var t = 0.0
            for (k in 0..2) zs[k][i]?.let { s += w[k] * it; t += abs(w[k]) }
            return if (t > 0) s / t * w.sumOf { abs(it) } else null
        }
        val labels = BK.modeFilter(n.indices.map { i ->
            // Wake: sleep heart rate's median over 90 minutes each side, plus its spread (6 bpm at least).
            val local = near(i, 180).mapNotNull { it.bpm }
            val h = n[i].bpm
            val med = BK.median(local)
            if (h == null || med == null) return@map SleepStage.LIGHT
            if (h >= med + maxOf(6.0, Stats.sd(local) ?: 0.0) || (!still(n[i]) && h >= med)) return@map SleepStage.AWAKE
            val p25 = Stats.percentile(local, 25.0) ?: med
            if ((score(i, listOf(0.43, 0.32, 0.27)) ?: 0.0) > 0.5 && h >= p25) SleepStage.REM
            else if ((score(i, listOf(-0.53, -0.41, -0.43)) ?: 0.0) > 0.3) SleepStage.DEEP else SleepStage.LIGHT
        }, 3).toMutableList()
        // Deep bouts under 3 minutes go back to light.
        var i = 0
        while (i < labels.size) {
            if (labels[i] != SleepStage.DEEP) { i++; continue }
            var j = i
            while (j < labels.size && labels[j] == SleepStage.DEEP) j++
            if (j - i < 6) for (k in i until j) labels[k] = SleepStage.LIGHT
            i = j
        }
        return BK.night(n, labels)
    }
}

data class RecoveryInput(val hrv: Double, val restingHR: Double, val asleepHours: Double, val efficiency: Double, val skinTemp: Double?,
                         val respiratoryRate: Double? = null, val sleepPerformance: Double? = null)
typealias RecoveryFn = (tonight: RecoveryInput, history: List<RecoveryInput>, needHours: Double) -> Double?

object RecoveryMethods {
    val core: List<Method<RecoveryFn>> = listOf(
        Method("rec.wateen.1", "Wateen", "1", "Whoop's four inputs as z-scores: ln RMSSD 0.30, resting HR 0.30, breathing 0.30, sleep performance 0.50 ((perf - 70) / 15); S-curve 100 / (1 + e^-(0.35 + 0.9 z)).", ::wateen),
        Method("rec.noop.1", "NOOP", "1", "HRV 0.55, resting HR 0.20, sleep 0.15 (centre 85 %, scale 0.12), skin temp 0.05; z with spread x 1.253; logistic k 1.6, offset -0.2 (z 0 is about 58 %). 4+ nights. Respiration left out.", ::noop),
        Method("rec.openstrap.1", "OpenStrap", "1", "Robust z (median, MAD); HRV and resting HR averaged as one autonomic input (0.70), skin temp 0.10; logistic 100/(1+e^-z), calibrated after 14 prior scores. 14+ nights. Respiration left out.") { t, h, _ -> openstrap(t, h) },
    )
    val all: List<Method<RecoveryFn>> by lazy { core + recoverySweep() }

    private fun wateen(t: RecoveryInput, h: List<RecoveryInput>, need: Double): Double? {
        val hist = h.takeLast(30)
        if (hist.size < 3) return null
        val ln = hist.map { ln(it.hrv) }; val rhr = hist.map { it.restingHR }
        val hz = (ln(t.hrv) - Stats.mean(ln)!!) / maxOf(Stats.sd(ln)!!, RecoveryScore.FLOOR_LN_RMSSD)
        val rz = (t.restingHR - Stats.mean(rhr)!!) / maxOf(Stats.sd(rhr)!!, RecoveryScore.FLOOR_RHR)
        val sleep = ((t.sleepPerformance ?: minOf(100.0, t.asleepHours / need * 100)) - 70) / 15
        val breaths = hist.mapNotNull { it.respiratoryRate }
        val bz = if (t.respiratoryRate == null || breaths.size < 3) 0.0 else (t.respiratoryRate - Stats.mean(breaths)!!) / maxOf(Stats.sd(breaths)!!, RecoveryScore.FLOOR_BREATHING)
        return RecoveryScore.curve(RecoveryScore.W_HRV * hz - RecoveryScore.W_RHR * rz + RecoveryScore.W_SLEEP * sleep - RecoveryScore.W_BREATHING * bz).coerceIn(1.0, 99.0)
    }

    private fun noop(t: RecoveryInput, h: List<RecoveryInput>, need: Double): Double? {
        val hist = h.takeLast(30)
        if (hist.size < 4) return null
        fun z(x: Double, v: List<Double>): Double { val m = Stats.mean(v)!!; return (x - m) / maxOf(1.253 * (v.sumOf { abs(it - m) } / v.size), 1e-9) }
        val terms = mutableListOf(z(t.hrv, hist.map { it.hrv }) to 0.55, -z(t.restingHR, hist.map { it.restingHR }) to 0.20, (minOf(1.0, t.asleepHours / need) - 0.85) / 0.12 to 0.15)
        val temps = hist.mapNotNull { it.skinTemp }
        if (t.skinTemp != null && temps.size >= 4) terms += -abs(t.skinTemp - Stats.mean(temps)!!) to 0.05
        return 100 / (1 + exp(-1.6 * (terms.sumOf { it.first * it.second } / terms.sumOf { it.second } + 0.20)))
    }

    private fun openstrapZ(t: RecoveryInput, hist: List<RecoveryInput>): Double? {
        fun z(x: Double, v: List<Double>): Double? { val m = BK.median(v); val s = BK.mad(v); return if (m == null || s == null || s <= 0) null else (x - m) / s }
        val hz = z(t.hrv, hist.map { it.hrv }) ?: return null
        val rz = z(t.restingHR, hist.map { it.restingHR }) ?: return null
        val terms = mutableListOf((hz - rz) / 2 to 0.70)
        val temps = hist.mapNotNull { it.skinTemp }
        if (t.skinTemp != null && temps.size >= 14) z(t.skinTemp, temps)?.let { terms += -it to 0.10 }
        return terms.sumOf { it.first * it.second } / terms.sumOf { it.second }
    }
    private fun openstrap(t: RecoveryInput, h: List<RecoveryInput>): Double? {
        if (h.size < 14) return null
        val z = openstrapZ(t, h.takeLast(60)) ?: return null
        val prior = (14 until h.size).mapNotNull { openstrapZ(h[it], h.subList(maxOf(0, it - 60), it)) }
        if (prior.size < 14) return 100 / (1 + exp(-z))
        return 100 / (1 + exp(-0.65 * (z - BK.median(prior)!!.coerceIn(-0.5, 0.5)) / maxOf(0.3, BK.mad(prior) ?: 0.3)))
    }
}

typealias StrainFn = (worn: Worn, restingHR: Double, age: Int, female: Boolean) -> Double?

object StrainMethods {
    val core: List<Method<StrainFn>> = listOf(
        Method("strain.wateen.1", "Wateen", "2", "Load per minute above 31 % of heart-rate reserve, e^(4 x (share - 0.5)), from the usual resting heart rate; 3.39 + 5.46 x ln(1 + 0.027 x load), capped at 21 (fitted to Whoop, 27 Dec 2026).") { e, r, a, f ->
            if (e.beats >= 20) StrainScore.of(e.epochs, r, a, f).strain else null },
        Method("strain.noop.1", "NOOP", "1", "Edwards-style zones on % heart-rate reserve (50/60/70/80/90 % weigh 1-5) x minutes; 21 x ln(TRIMP+1) / ln 7201.") { e, r, a, _ -> noop(e, r, a) },
        Method("strain.openstrap.1", "OpenStrap", "1", "Banister per minute, minus the day's quiet-waking load (median HRR); exercise minutes (40 %+ HRR) count in full; 21 x ln(1 + 14u) / ln 15, u = net/400.", ::openstrap),
    )
    val all: List<Method<StrainFn>> by lazy { core + strainSweep() }

    private fun noop(e: Worn, rest: Double, age: Int): Double? {
        val x = e.reserve(rest, BK.tanaka(age))
        if (x.size < 10) return null
        val trimp = x.sumOf { v -> (if (v >= 0.9) 5 else if (v >= 0.8) 4 else if (v >= 0.7) 3 else if (v >= 0.6) 2 else if (v >= 0.5) 1 else 0).toDouble() }
        return minOf(21.0, 21 * ln(trimp + 1) / ln(7201.0))
    }
    private fun openstrap(e: Worn, rest: Double, age: Int, female: Boolean): Double? {
        val x = e.reserve(rest, BK.tanaka(age))
        if (x.size < 10) return null
        val (c, b) = if (female) 0.86 to 1.67 else 0.64 to 1.92
        fun load(v: Double) = v * c * exp(b * v)
        val living = x.filter { it < 0.40 }
        val q = if (living.size >= 60) minOf(0.40, BK.median(living) ?: 0.0) else 0.0
        val exercise = x.filter { it >= 0.40 }.sumOf { load(it) - load(q) }
        val u = (exercise + maxOf(0.0, living.sumOf { load(it) - load(q) })).coerceAtLeast(0.0) / 400
        return 21 * ln(1 + minOf(1.0, u) * 14) / ln(15.0)
    }
}

object RespMethods {
    val core: List<Method<NightFn>> = listOf(
        Method("resp.wateen.peaks", "Wateen peaks", "2", "Breathing speeds and slows the heart (RSA). R-R detrended by a 5-beat mean; bumps over 3 ms counted per 5-min sleep window; median of windows, put on Whoop's scale (21 Dec 2026; was a 7-beat mean and 2 ms).") { s ->
            // The night's own number, from the stages it was checked on (see SleepAnalyzer.stillSleep).
            s.night.respiratoryRate?.takeIf { !s.night.isImported } ?: SleepAnalyzer.respiratoryRate(s.night, s.epochs) },
        Method("resp.wateen.zc", "Wateen crossings", "1", "Same RSA signal, counting zero crossings (two per breath) instead of peaks.") { s ->
            BK.median(BK.windows(s.asleep, 300.0).mapNotNull { w ->
                val rr = BK.malik(BK.beats(w))
                if (rr.size < 120) return@mapNotNull null
                val d = detrended(rr, 7)
                val count = (1 until d.size).count { (d[it - 1] < 0) != (d[it] < 0) } / 2
                (count / maxOf(0.1, rr.sum() / 60000)).takeIf { it in 6.0..30.0 }
            })
        },
    )
    val all: List<Method<NightFn>> by lazy { core + respSweep() }
    /** Each interval less the mean of [width] around it. */
    internal fun detrended(rr: List<Double>, width: Int): List<Double> {
        val h = width / 2
        return (h until rr.size - h).map { i -> var s = 0.0; for (j in i - h..i + h) s += rr[j]; rr[i] - s / width }
    }
}

object TempMethods {
    val core: List<Method<NightFn>> = listOf(
        Method("temp.wateen.1", "Whole night", "2", "Middle skin temperature over the sleep window, as WHOOP.") { it.night.skinTemp },
        Method("temp.settled.1", "Settled sleep", "1", "Mean over sleep only, skipping the first hour while the band warms up.") { s -> Stats.mean(temps(s) { e, st -> st != SleepStage.AWAKE && e.start > s.night.inBed + 3600.0 }) },
    )
    val all: List<Method<NightFn>> by lazy { core + tempSweep() }
    internal fun temps(s: Slept, keep: (Epoch, SleepStage) -> Boolean) = s.pairs.filter { keep(it.first, it.second) }.mapNotNull { it.first.skinTemp }.filter { it >= Wear.OFF_WRIST_TEMP }
}

data class BakeoffProfile(val age: Int, val female: Boolean, val weightKg: Double?, val heightCm: Double?) {
    /** Mifflin-St Jeor, kcal a day (Wateen's own calories rest on Harris-Benedict, see BurnModel). */
    val bmr: Double? get() = if (weightKg == null || heightCm == null) null else 10 * weightKg + 6.25 * heightCm - 5 * age + (if (female) -161 else 5)
    /** Keytel 2005, kcal a minute. */
    fun keytel(hr: Double): Double? = weightKg?.let { w ->
        maxOf(0.0, (if (female) -20.4022 + 0.4472 * hr - 0.1263 * w + 0.074 * age else -55.0969 + 0.6309 * hr + 0.1988 * w + 0.2017 * age) / 4.184)
    }
}
typealias CalorieFn = (worn: Worn, minutes: Double, rest: Double, p: BakeoffProfile) -> Double?

object CalorieMethods {
    val core: List<Method<CalorieFn>> = listOf(
        Method("kcal.keytel.1", "Keytel + BMR", "1", "Resting burn from Mifflin-St Jeor; minutes at 30 %+ of heart-rate reserve use Keytel 2005's heart-rate formula instead.") { e, m, r, p -> total(e, m, r, p, p.bmr, 0.30) },
        Method("kcal.keytel.40", "Keytel from 40 %", "1", "Same, but only minutes at 40 %+ of heart-rate reserve count as active.") { e, m, r, p -> total(e, m, r, p, p.bmr, 0.40) },
        Method("kcal.hrr.1", "Heart-rate reserve", "1", "Wateen's model (27 Dec 2026): resting calories by Harris-Benedict, and above 30-40 % of heart-rate reserve 1.72 × reserve^2.5 of the most the body can burn (ACSM norm for age and sex).") { e, m, r, p ->
            if (p.weightKg == null || p.heightCm == null || e.beats < 120) null
            else EnergyBurn.of(e.epochs, m * 60, BurnModel.of(r, null, p.age, p.female, p.weightKg, p.heightCm)).totalKcal },
    )
    val all: List<Method<CalorieFn>> by lazy { core + calorieSweep() }

    internal fun total(e: Worn, minutes: Double, rest: Double, p: BakeoffProfile, bmr: Double?, activeFrom: Double, scale: Double = 1.0): Double? {
        if (bmr == null || e.beats < 120) return null
        val perMin = bmr / 1440
        val hrMax = BK.tanaka(p.age)
        var kcal = minutes * perMin
        for (x in e.reserve(rest, hrMax)) if (x >= activeFrom) p.keytel(rest + x * (hrMax - rest))?.let { if (it > perMin) kcal += (it - perMin) * scale }
        return kcal
    }
}
