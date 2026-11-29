package com.wateen.core.analytics

import kotlinx.serialization.Serializable

import com.wateen.core.band.BandRecord
import com.wateen.core.band.MotionState
import com.wateen.core.cycle.CycleModel
import com.wateen.core.time.Date
import com.wateen.core.time.swiftRounded
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.sqrt

// Ported line by line from WateenCore/Analytics (HRV, Epochs, Wear, Sleep,
// Recovery, Workouts, InstantResponse). Same constants, same order of
// operations, so Android and iPhone give the same scores.

object HRV {
    fun clean(rr: List<Double>): List<Double> {
        val out = ArrayList<Double>(rr.size)
        for (v in rr) {
            if (v < 300 || v > 2000) continue
            val last = out.lastOrNull()
            if (last != null && abs(v - last) / last > 0.2) continue
            out += v
        }
        return out
    }

    /** Root mean square of successive differences, ms. Needs 20+ clean beats. */
    fun rmssd(rr: List<Double>): Double? {
        val c = clean(rr)
        if (c.size < 20) return null
        var sum = 0.0
        for (i in 1 until c.size) { val d = c[i] - c[i - 1]; sum += d * d }
        return sqrt(sum / (c.size - 1))
    }
}

object Stats {
    fun mean(x: List<Double>): Double? = if (x.isEmpty()) null else x.sum() / x.size
    fun sd(x: List<Double>): Double? {
        if (x.size < 2) return null
        val m = mean(x)!!
        var s = 0.0
        for (v in x) s += (v - m) * (v - m)
        return sqrt(s / (x.size - 1))
    }
    fun percentile(x: List<Double>, p: Double): Double? {
        if (x.isEmpty()) return null
        val s = x.sorted()
        val i = minOf(s.size - 1, maxOf(0, (p / 100 * (s.size - 1)).swiftRounded().toInt()))
        return s[i]
    }
}

/** Swift's Array.reduce(0, +): left to right. */
internal fun List<Double>.sum(): Double { var s = 0.0; for (v in this) s += v; return s }

// MARK: Epochs

data class Epoch(
    val start: Date,
    val bpm: Double?,
    val rr: List<Double>,
    val movement: Double?,
    val steps: Int,
    val skinTemp: Double?,
    val motion: MotionState?,
) {
    companion object {
        const val length = 30.0
        fun bucket(t: Date) = Date(floor(t.t / length) * length)

        fun build(records: List<BandRecord>): List<Epoch> {
            val stepsIn = HashMap<Double, Int>()
            val sorted = records.sortedBy { it.time.t }
            var last: Int? = null
            for (r in sorted) {
                val s = r.steps ?: continue
                if (last != null) { val k = bucket(r.time).t; stepsIn[k] = (stepsIn[k] ?: 0) + maxOf(0, minOf(5, s - last)) }
                last = s
            }
            val groups = LinkedHashMap<Double, MutableList<BandRecord>>()
            for (r in sorted) groups.getOrPut(bucket(r.time).t) { mutableListOf() } += r
            return groups.keys.sorted().map { start ->
                val g = groups[start]!!
                val hrs = g.mapNotNull { it.bpm?.toDouble() }
                val acc = g.mapNotNull { it.accel }
                val temps = g.mapNotNull { it.skinTemp }
                val motions = g.mapNotNull { it.motion }
                val mode = motions.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
                Epoch(
                    start = Date(start),
                    bpm = if (hrs.isEmpty()) null else hrs.sum() / hrs.size,
                    rr = g.flatMap { it.rr },
                    movement = if (acc.isEmpty()) null else acc.sum() / acc.size,
                    steps = stepsIn[start] ?: 0,
                    skinTemp = if (temps.isEmpty()) null else temps.sum() / temps.size,
                    motion = mode,
                )
            }
        }
    }
}

// MARK: Wear

data class WearGap(val start: Date, val end: Date) { val minutes get() = end.timeIntervalSince(start) / 60 }

object Wear {
    const val offWristTemp = 28.0

    fun onWrist(e: Epoch): Boolean {
        if (e.bpm == null) return false
        val t = e.skinTemp
        if (t != null && t < offWristTemp) return false
        return true
    }

    fun gaps(epochs: List<Epoch>, from: Date, to: Date, minMinutes: Double = 10.0): List<WearGap> {
        val worn = epochs.filter { onWrist(it) && it.start >= from && it.start < to }.map { it.start }.sorted()
        val out = mutableListOf<WearGap>()
        var cursor = from
        for (t in worn) {
            if (t.timeIntervalSince(cursor) >= minMinutes * 60) out += WearGap(cursor, t)
            cursor = t.addingTimeInterval(Epoch.length)
        }
        if (to.timeIntervalSince(cursor) >= minMinutes * 60) out += WearGap(cursor, to)
        return out
    }

    fun wornMinutes(epochs: List<Epoch>, from: Date, to: Date): Double =
        epochs.count { onWrist(it) && it.start >= from && it.start < to } * Epoch.length / 60
}

// MARK: Sleep

enum class SleepStage(val raw: Int, val title: String) {
    AWAKE(0, "Awake"), LIGHT(1, "Light"), DEEP(2, "Deep"), REM(3, "REM");
    companion object { fun of(raw: Int) = entries.firstOrNull { it.raw == raw } }
}

@Serializable
data class SleepNight(
    val inBed: Date,
    val outOfBed: Date,
    val stages: List<SleepStage>,
    val asleepMinutes: Double,
    val efficiency: Double,
    val latencyMinutes: Double,
    val wakeups: Int,
    val minutes: Map<SleepStage, Double>,
    val rmssd: Double?,
    val restingHR: Double?,
    val skinTemp: Double?,
    val source: String? = null,
    val liveOnly: Boolean? = null,
    val coverage: Double? = null,
    val hrvCoverage: Double? = null,
) {
    val fellAsleep: Date get() = inBed.addingTimeInterval(latencyMinutes * 60)
    val isImported: Boolean get() = source != null

    val lowQuality: Boolean get() = (coverage ?: 1.0) < 0.7 || (hrvCoverage ?: 1.0) < 0.25

    val qualityNote: String?
        get() {
            val c = coverage
            if (c != null && c < 0.7) return "The band had a signal for only ${(c * 100).swiftRounded().toInt()} % of the night, so this night is not scored."
            val h = hrvCoverage
            if (h != null && h < 0.25) return "Too little beat-to-beat data for HRV (a loose fit, or movement), so this night is not scored."
            return null
        }

    fun with(rmssd: Double?, restingHR: Double?) = copy(rmssd = rmssd, restingHR = restingHR)
}

object SleepAnalyzer {
    const val movementThreshold = 0.03
    private const val epochsPerMinute = 2.0

    fun analyze(epochs: List<Epoch>, minHours: Double = 3.0): SleepNight? {
        val e = epochs.sortedBy { it.start.t }
        if (e.size < (minHours * 120).toInt()) return null
        val hrs = e.mapNotNull { it.bpm }
        val medianHR = Stats.percentile(hrs, 50.0) ?: return null

        fun still(x: Epoch): Boolean {
            x.motion?.let { return it == MotionState.SLEEP || it == MotionState.STILL }
            x.movement?.let { return it < movementThreshold }
            return x.steps == 0
        }
        val liveOnly = e.none { it.motion != null || it.movement != null }
        val threshold = if (liveOnly) (Stats.percentile(hrs, 60.0) ?: medianHR) else medianHR + 2
        fun sleepy(x: Epoch) = still(x) && (x.bpm ?: medianHR) <= threshold

        var best: IntRange? = null
        var runStart: Int? = null
        var gap = 0
        var lastSleepy = -1
        fun consider(r: IntRange) { if (best == null || r.count() > best!!.count()) best = r }
        for (i in e.indices) {
            val s0 = runStart
            if (i > 0 && e[i].start.timeIntervalSince(e[i - 1].start) > 20 * 60 && s0 != null && lastSleepy >= s0) {
                consider(s0..lastSleepy)
                runStart = null; gap = 0
            }
            if (sleepy(e[i])) {
                if (runStart == null) runStart = i
                gap = 0; lastSleepy = i
            } else {
                val s = runStart
                if (s != null) {
                    gap += 1
                    if (gap > 40) { consider(s..lastSleepy); runStart = null; gap = 0 }
                }
            }
        }
        runStart?.let { s -> if (lastSleepy >= s) consider(s..lastSleepy) }
        val period = best ?: return null
        if (period.count() / 120.0 < minHours) return null
        val night = e.subList(period.first, period.last + 1)

        val nightHR = night.mapNotNull { it.bpm }
        val p30 = Stats.percentile(nightHR, 30.0) ?: medianHR
        val nightMedian = Stats.percentile(nightHR, 50.0) ?: medianHR
        val epochRMSSD = night.map { HRV.rmssd(it.rr) }
        val rmssdMedian = Stats.percentile(epochRMSSD.filterNotNull(), 50.0)

        val stages = night.indices.map { i ->
            val x = night[i]
            val hr = x.bpm ?: nightMedian
            if (!still(x) || hr > nightMedian + 10) return@map SleepStage.AWAKE
            val lo = maxOf(0, i - 5)
            val hi = minOf(night.size - 1, i + 5)
            val window = (lo..hi).mapNotNull { night[it].bpm }
            val swing = Stats.sd(window) ?: 0.0
            val fraction = i.toDouble() / night.size
            if (hr <= p30 && (epochRMSSD[i] ?: rmssdMedian ?: 0.0) >= (rmssdMedian ?: 0.0) && fraction < 0.7) return@map SleepStage.DEEP
            if (hr > nightMedian && swing >= 2.5 && i > 120) return@map SleepStage.REM
            SleepStage.LIGHT
        }.toMutableList()
        for (i in 1 until maxOf(1, stages.size - 1)) {
            if (stages[i - 1] == stages[i + 1] && stages[i] != stages[i - 1]) stages[i] = stages[i - 1]
        }

        val asleep = stages.count { it != SleepStage.AWAKE }
        var onset = 0
        for (i in stages.indices) {
            val end = minOf(stages.size, i + 20)
            if ((i until end).all { stages[it] != SleepStage.AWAKE }) { onset = i; break }
        }
        var wakeups = 0
        var run = 0
        for (k in onset until stages.size) {
            if (stages[k] == SleepStage.AWAKE) run += 1 else { if (run >= 4) wakeups += 1; run = 0 }
        }
        val mins = SleepStage.entries.associateWith { s -> stages.count { it == s } / epochsPerMinute }

        val sleepRR = night.indices.filter { stages[it] == SleepStage.DEEP || stages[it] == SleepStage.LIGHT }.flatMap { night[it].rr }
        val asleepHR: List<Double?> = night.indices.map { if (stages[it] == SleepStage.AWAKE) null else night[it].bpm }
        var lowest: Double? = null
        if (asleepHR.size >= 10) {
            for (i in 0..(asleepHR.size - 10)) {
                val w = asleepHR.subList(i, i + 10).filterNotNull()
                if (w.size >= 8) { val m = Stats.mean(w)!!; lowest = minOf(lowest ?: m, m) }
            }
        }
        val temps = night.mapNotNull { it.skinTemp }

        val inBed = night.first().start
        val outOfBed = night.last().start.addingTimeInterval(Epoch.length)
        val expected = maxOf(1.0, outOfBed.timeIntervalSince(inBed) / Epoch.length)
        val covered = night.count { Wear.onWrist(it) } / expected
        val sleepEpochs = night.indices.filter { stages[it] != SleepStage.AWAKE }
        val withRR = sleepEpochs.count { night[it].rr.size >= 10 }
        val rrShare: Double? = if (sleepEpochs.isEmpty() || night.none { it.rr.isNotEmpty() }) null
        else withRR.toDouble() / sleepEpochs.size

        return SleepNight(
            inBed = inBed, outOfBed = outOfBed, stages = stages, asleepMinutes = asleep / epochsPerMinute,
            efficiency = asleep.toDouble() / stages.size, latencyMinutes = onset / epochsPerMinute, wakeups = wakeups,
            minutes = mins, rmssd = HRV.rmssd(sleepRR), restingHR = lowest, skinTemp = Stats.mean(temps),
            liveOnly = if (liveOnly) true else null, coverage = minOf(1.0, covered), hrvCoverage = rrShare,
        )
    }
}

// MARK: Baselines, recovery, strain

data class MeanSD(val mean: Double, val sd: Double)

class Baseline(history: List<SleepNight>) {
    val nights: Int
    val hrvNights: Int
    val rhrNights: Int
    val lnRMSSD: MeanSD?
    val restingHR: MeanSD?
    val skinTemp: Double?

    init {
        val recent = history.filter { !it.lowQuality }.takeLast(30)
        nights = recent.size
        val lnv = recent.mapNotNull { it.rmssd }.filter { it > 0 }.map { ln(it) }
        val rhr = recent.mapNotNull { it.restingHR }
        hrvNights = lnv.size
        rhrNights = rhr.size
        fun pair(x: List<Double>): MeanSD? {
            if (x.size < 3) return null
            val m = Stats.mean(x) ?: return null
            val s = Stats.sd(x) ?: return null
            return MeanSD(m, maxOf(s, 0.01))
        }
        lnRMSSD = pair(lnv)?.let { MeanSD(it.mean, maxOf(it.sd, 0.05)) }
        restingHR = pair(rhr)?.let { MeanSD(it.mean, maxOf(it.sd, 1.0)) }
        skinTemp = Stats.mean(recent.mapNotNull { it.skinTemp })
    }

    val isReady: Boolean get() = lnRMSSD != null && restingHR != null

    companion object {
        /** Luteal nights vs the rest, so a normal luteal dip isn't read as poor recovery. */
        fun cycleAware(history: List<SleepNight>, cycle: CycleModel, tonight: Date): Pair<Baseline, Boolean> {
            val phase = cycle.phase(tonight) ?: return Baseline(history) to false
            val luteal = phase == CycleModel.Phase.LUTEAL
            val same = history.filter { n -> cycle.phase(n.inBed)?.let { (it == CycleModel.Phase.LUTEAL) == luteal } ?: false }
            val b = Baseline(same)
            return if (b.isReady) b to true else Baseline(history) to false
        }
    }
}

class RecoveryScore private constructor(
    val score: Int,
    val hrvZ: Double,
    val rhrZ: Double,
    val sleepScore: Double,
    val tempDelta: Double?,
) {
    fun overridingScore(s: Int) = RecoveryScore(minOf(99, maxOf(1, s)), hrvZ, rhrZ, sleepScore, tempDelta)

    enum class Level { LOW, MEDIUM, HIGH }
    val level: Level get() = if (score >= 67) Level.HIGH else if (score >= 34) Level.MEDIUM else Level.LOW

    companion object {
        fun of(night: SleepNight, baseline: Baseline, sleepNeedHours: Double): RecoveryScore? {
            if (night.lowQuality) return null
            val h = baseline.lnRMSSD ?: return null
            val r = baseline.restingHR ?: return null
            val rmssd = night.rmssd ?: return null
            if (rmssd <= 0) return null
            val rhr = night.restingHR ?: return null
            val hrvZ = (ln(rmssd) - h.mean) / h.sd
            val rhrZ = (rhr - r.mean) / r.sd
            val sleepScore = minOf(1.0, maxOf(-2.0, (night.asleepMinutes / 60 / sleepNeedHours - 0.85) / 0.15))
            val z = 0.55 * hrvZ - 0.25 * rhrZ + 0.20 * sleepScore
            val score = minOf(99.0, maxOf(1.0, (55 + 20 * z).swiftRounded())).toInt()
            val tempDelta = night.skinTemp?.let { t -> baseline.skinTemp?.let { t - it } }
            return RecoveryScore(score, hrvZ, rhrZ, sleepScore, tempDelta)
        }
    }
}

class StrainScore private constructor(val strain: Double, val trimp: Double, val zoneMinutes: List<Double>, val maxHR: Double) {
    constructor(epochs: List<Epoch>, restingHR: Double, age: Int, female: Boolean) : this(compute(epochs, restingHR, age, female))
    private constructor(c: StrainScore) : this(c.strain, c.trimp, c.zoneMinutes, c.maxHR)

    fun overridingStrain(s: Double) = StrainScore((minOf(21.0, maxOf(0.0, s)) * 10).swiftRounded() / 10, trimp, zoneMinutes, maxHR)

    companion object {
        private fun compute(epochs: List<Epoch>, restingHR: Double, age: Int, female: Boolean): StrainScore {
            val hrMax = 208 - 0.7 * age
            val a = if (female) 0.86 else 0.64
            val b = if (female) 1.67 else 1.92
            var t = 0.0
            val zones = DoubleArray(5)
            for (e in epochs) {
                val hr = e.bpm ?: continue
                val minutes = Epoch.length / 60
                val hrr = maxOf(0.0, minOf(1.0, (hr - restingHR) / maxOf(1.0, hrMax - restingHR)))
                t += minutes * hrr * a * exp(b * hrr)
                val pct = hr / hrMax
                if (pct >= 0.5) zones[minOf(4, floor((pct - 0.5) / 0.1 + 1e-9).toInt())] += minutes
            }
            return StrainScore((21 * (1 - exp(-t / 250)) * 10).swiftRounded() / 10, t, zones.toList(), hrMax)
        }
    }
}

object SleepNeed {
    fun hours(base: Double, strain: Double?, recentNights: List<SleepNight>): Double {
        var need = base
        if (strain != null && strain > 10) need += (strain - 10) * 0.05
        val debt = recentNights.takeLast(3).map { maxOf(0.0, base - it.asleepMinutes / 60) }.sum()
        need += minOf(1.5, debt * 0.33)
        return (need * 4).swiftRounded() / 4
    }
}

data class ScoredNight(val night: SleepNight, val score: RecoveryScore)

object RecoveryHistory {
    fun scores(nights: List<SleepNight>, sleepNeedHours: Double): List<ScoredNight> {
        val sorted = nights.sortedBy { it.outOfBed.t }
        val out = mutableListOf<ScoredNight>()
        for (i in sorted.indices) {
            val base = Baseline(sorted.subList(0, i))
            RecoveryScore.of(sorted[i], base, sleepNeedHours)?.let { out += ScoredNight(sorted[i], it) }
        }
        return out
    }
}

/** One day's summary, kept for 7-day charts. */
@Serializable
data class DaySummary(val day: Date, val strain: Double?, val recovery: Int?, val source: String? = null)

// MARK: Workouts

data class DetectedWorkout(
    val start: Date,
    val end: Date,
    val avgHR: Double,
    val maxHR: Double,
    val strain: Double,
    val stepsPerMinute: Double?,
) {
    val minutes: Double get() = end.timeIntervalSince(start) / 60
    val guess: String get() {
        val spm = stepsPerMinute ?: return "Workout"
        return if (spm >= 140) "Run" else if (spm >= 70) "Walk" else "Workout"
    }
}

object WorkoutDetector {
    fun detect(epochs: List<Epoch>, restingHR: Double, age: Int, female: Boolean, minMinutes: Double = 10.0): List<DetectedWorkout> {
        val hrMax = 208 - 0.7 * age
        val threshold = restingHR + 0.5 * (hrMax - restingHR)
        val e = epochs.sortedBy { it.start.t }
        val out = mutableListOf<DetectedWorkout>()
        var i = 0
        while (i < e.size) {
            val hr = e[i].bpm
            if (hr == null || hr < threshold) { i += 1; continue }
            var j = i
            var lastHigh = i
            var dip = 0
            while (j + 1 < e.size) {
                val next = e[j + 1]
                if (next.start.timeIntervalSince(e[j].start) > 180) break
                if ((next.bpm ?: 0.0) >= threshold) { lastHigh = j + 1; dip = 0 } else { dip += 1; if (dip > 6) break }
                j += 1
            }
            val bout = e.subList(i, lastHigh + 1)
            val mins = bout.size * Epoch.length / 60
            if (mins >= minMinutes) {
                val hrs = bout.mapNotNull { it.bpm }
                val steps = bout.sumOf { it.steps }
                val s = StrainScore(bout, restingHR, age, female)
                out += DetectedWorkout(
                    bout.first().start, bout.last().start.addingTimeInterval(Epoch.length),
                    hrs.sum() / hrs.size, hrs.maxOrNull() ?: 0.0, s.strain,
                    if (steps > 0) steps / mins else null,
                )
            }
            i = lastHigh + 1
        }
        return out
    }
}

// MARK: Instant response

data class InstantResponse(
    val eventTime: Date,
    val beforeBPM: Double,
    val afterBPM: Double,
    val beforeRMSSD: Double?,
    val afterRMSSD: Double?,
    val peakMinutes: Double?,
) {
    val deltaBPM: Double get() = afterBPM - beforeBPM
    val isNotable: Boolean get() = abs(deltaBPM) >= 4

    companion object {
        fun evaluate(t: Date, records: List<BandRecord>): InstantResponse? {
            fun resting(r: BandRecord): Boolean {
                if (r.bpm == null) return false
                r.motion?.let { return it == MotionState.STILL || it == MotionState.SLEEP }
                return (r.activity ?: 0) == 0
            }
            val pre = records.filter { val d = it.time.timeIntervalSince(t); d >= -3600 && d <= -60 && resting(it) }
            val post = records.filter { val d = it.time.timeIntervalSince(t); d >= 1200 && d <= 5400 && resting(it) }
            if (pre.size < 900 || post.size < 900) return null
            val b = Stats.mean(pre.mapNotNull { it.bpm?.toDouble() }) ?: return null
            val a = Stats.mean(post.mapNotNull { it.bpm?.toDouble() }) ?: return null
            var peak: Double? = null
            var best = Double.NEGATIVE_INFINITY
            val byMinute = post.groupBy { (it.time.timeIntervalSince(t) / 60).toInt() }
            for (m in byMinute.keys.sorted()) {
                val w = (m until m + 5).flatMap { byMinute[it] ?: emptyList() }.mapNotNull { it.bpm }
                if (w.size >= 120) {
                    val v = Stats.mean(w.map { it.toDouble() })!!
                    if (v > best) { best = v; peak = m.toDouble() }
                }
            }
            return InstantResponse(t, b, a, HRV.rmssd(pre.flatMap { it.rr }), HRV.rmssd(post.flatMap { it.rr }), peak)
        }
    }
}
