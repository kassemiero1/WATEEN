package com.wateen.core.analytics

import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import java.util.UUID
import kotlin.math.abs

// Lab patterns and N-of-1 experiments (Patterns.swift). The permutation test
// uses the same SplitMix generator and the same shuffle as Swift's standard
// library, so p-values match the iPhone exactly.

data class PatternPoint(val day: Date, val value: Double, val exposed: Boolean)

data class PatternResult(
    val id: String,
    val title: String,
    val outcome: String,
    val unit: String,
    val points: List<PatternPoint>,
    val meanExposed: Double,
    val meanControl: Double,
    val pValue: Double,
    val hitRate: Double,
    val higherIsBetter: Boolean,
) {
    val delta get() = meanExposed - meanControl
    val exposedCount get() = points.count { it.exposed }
    val controlCount get() = points.count { !it.exposed }
    val strength: Int get() {
        val cuts = listOf(0.01, 0.05, 0.10, 0.20, 0.35)
        val i = cuts.indexOfFirst { pValue < it }
        return 5 - (if (i < 0) 5 else i)
    }
}

/** Swift's SplitMix64 + RandomNumberGenerator.next(upperBound:) (Lemire). */
class SplitMix(var state: Long) {
    fun next(): Long {
        state += -0x61c8864680b583ebL // 0x9E3779B97F4A7C15
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    private fun mulHighUnsigned(a: Long, b: Long): Long =
        Math.multiplyHigh(a, b) + ((a shr 63) and b) + ((b shr 63) and a)

    fun next(upperBound: Long): Long {
        var random = next()
        var low = random * upperBound
        if (java.lang.Long.compareUnsigned(low, upperBound) < 0) {
            val t = java.lang.Long.remainderUnsigned(-upperBound, upperBound)
            while (java.lang.Long.compareUnsigned(low, t) < 0) {
                random = next()
                low = random * upperBound
            }
        }
        return mulHighUnsigned(random, upperBound)
    }

    /** MutableCollection.shuffle(using:) from the Swift standard library. */
    fun <T> shuffle(list: MutableList<T>) {
        if (list.size <= 1) return
        var amount = list.size
        var current = 0
        while (amount > 1) {
            val random = next(amount.toLong()).toInt()
            amount -= 1
            val j = current + random
            val tmp = list[current]; list[current] = list[j]; list[j] = tmp
            current += 1
        }
    }
}

object PatternEngine {
    const val minimumEach = 4

    private fun mean(x: List<Double>): Double = x.sum() / maxOf(x.size, 1)

    fun permutationP(a: List<Double>, b: List<Double>, rounds: Int = 2000, seed: Long = 42): Double {
        if (a.isEmpty() || b.isEmpty()) return 1.0
        val observed = abs(mean(a) - mean(b))
        val pool = (a + b).toMutableList()
        val rng = SplitMix(seed)
        var extreme = 0
        repeat(rounds) {
            rng.shuffle(pool)
            val d = abs(mean(pool.subList(0, a.size)) - mean(pool.subList(a.size, pool.size)))
            if (d >= observed - 1e-12) extreme += 1
        }
        return (extreme + 1).toDouble() / (rounds + 1)
    }

    fun evaluate(id: String, title: String, outcome: String, unit: String, higherIsBetter: Boolean, points: List<PatternPoint>): PatternResult? {
        val e = points.filter { it.exposed }.map { it.value }
        val c = points.filter { !it.exposed }.map { it.value }
        if (e.size < minimumEach || c.size < minimumEach) return null
        val median = Stats.percentile(c, 50.0) ?: return null
        val me = mean(e)
        val mc = mean(c)
        val worse = if (higherIsBetter) me < mc else me > mc
        val hits = e.count { worse == (if (higherIsBetter) it < median else it > median) }
        return PatternResult(id, title, outcome, unit, points.sortedBy { it.day.t }, me, mc, permutationP(e, c),
            hits.toDouble() / e.size, higherIsBetter)
    }

    data class Event(val kind: Kind, val time: Date) { enum class Kind { MEAL, CAFFEINE } }

    fun run(nights: List<SleepNight>, events: List<Event>, days: List<DaySummary>, calendar: WCalendar = WCalendar.current): List<PatternResult> {
        val out = mutableListOf<PatternResult>()
        val good = nights.filter { !it.lowQuality }
        val measured = good.filter { !it.isImported }

        val latePoints = good.mapNotNull { n ->
            val deep = n.minutes[SleepStage.DEEP] ?: return@mapNotNull null
            val late = events.any { it.kind == Event.Kind.MEAL && it.time <= n.inBed && n.inBed.timeIntervalSince(it.time) <= 3 * 3600 }
            val anyMeal = events.any { it.kind == Event.Kind.MEAL && calendar.isSameDay(it.time, n.inBed.addingTimeInterval(-6.0 * 3600)) }
            if (anyMeal) PatternPoint(n.outOfBed, deep, late) else null
        }
        evaluate("late-meal-deep", "Late meal", "deep sleep", "min", true, latePoints)?.let { out += it }

        val cafPoints = measured.mapNotNull { n ->
            val day = calendar.startOfDay(n.inBed.addingTimeInterval(-6.0 * 3600))
            val afternoon = calendar.bySetting(14, 0, 0, day)
            val any = events.any { it.kind == Event.Kind.CAFFEINE && calendar.isSameDay(it.time, day) }
            if (!any) return@mapNotNull null
            val late = events.any { it.kind == Event.Kind.CAFFEINE && it.time >= afternoon && it.time < n.inBed }
            PatternPoint(n.outOfBed, n.latencyMinutes, late)
        }
        evaluate("caffeine-pm-latency", "Caffeine after 2 PM", "time to fall asleep", "min", false, cafPoints)?.let { out += it }

        val strainByDay = HashMap<Double, Double>()
        for (d in days) { val s = d.strain ?: continue; val k = calendar.startOfDay(d.day).t; if (k !in strainByDay) strainByDay[k] = s }
        val trainPoints = good.mapNotNull { n ->
            val hrv = n.rmssd ?: return@mapNotNull null
            val day = calendar.startOfDay(n.inBed.addingTimeInterval(-6.0 * 3600))
            val s = strainByDay[day.t] ?: return@mapNotNull null
            PatternPoint(n.outOfBed, hrv, s >= 10)
        }
        evaluate("training-hrv", "Hard training day", "next night's HRV", "ms", true, trainPoints)?.let { out += it }

        return out.sortedBy { it.pValue }
    }
}

data class Experiment(
    val id: String = UUID.randomUUID().toString().uppercase(),
    val name: String,
    val metric: Metric,
    val start: Date,
    val days: Int = 14,
) {
    enum class Metric(val raw: String, val title: String) {
        HRV("hrv", "HRV"), RESTING_HR("restingHR", "Resting HR"), SLEEP("sleep", "Time asleep"), DEEP("deep", "Deep sleep");

        val unit: String get() = if (this == HRV) "ms" else if (this == RESTING_HR) "bpm" else "min"
        val higherIsBetter: Boolean get() = this != RESTING_HR
        fun value(n: SleepNight): Double? = when (this) {
            HRV -> n.rmssd
            RESTING_HR -> n.restingHR
            SLEEP -> n.asleepMinutes
            DEEP -> n.minutes[SleepStage.DEEP]
        }
        companion object { fun of(raw: String) = entries.firstOrNull { it.raw == raw } }
    }

    val end: Date get() = start.addingTimeInterval(days * 86400.0)

    fun result(nights: List<SleepNight>, calendar: WCalendar = WCalendar.current): PatternResult? {
        val s = calendar.startOfDay(start)
        val e = s.addingTimeInterval(days * 86400.0)
        val points = nights.filter { !it.lowQuality }.mapNotNull { n ->
            val v = metric.value(n) ?: return@mapNotNull null
            val t = calendar.startOfDay(n.inBed.addingTimeInterval(-6.0 * 3600))
            when {
                t >= s && t < e -> PatternPoint(n.outOfBed, v, true)
                t < s && t >= s.addingTimeInterval(-days * 86400.0) -> PatternPoint(n.outOfBed, v, false)
                else -> null
            }
        }
        return PatternEngine.evaluate(id, name, metric.title.lowercase(), metric.unit, metric.higherIsBetter, points)
    }
}
