package com.wateen.core.analytics

import com.wateen.core.importer.WhoopDay
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import kotlin.math.abs
import kotlin.math.sqrt

// Whoop vs Wateen (Comparison.swift): rows matched by wake-up day.

data class CompareValues(
    var recovery: Double? = null,
    var hrv: Double? = null,
    var restingHR: Double? = null,
    var sleepHours: Double? = null,
    var strain: Double? = null,
) {
    val isEmpty get() = recovery == null && hrv == null && restingHR == null && sleepHours == null && strain == null
}

data class CompareRow(val day: Date, var whoop: CompareValues, var wateen: CompareValues)

data class MetricAgreement(
    val metric: String,
    val unit: String,
    val pairs: Int,
    val meanDiff: Double,
    val meanAbsDiff: Double,
    val correlation: Double?,
)

object WhoopComparison {
    fun rows(whoop: List<WhoopDay>, nights: List<SleepNight>, recoveries: List<Pair<Date, Int>>, days: List<DaySummary>,
             calendar: WCalendar = WCalendar.current): List<CompareRow> {
        val byDay = LinkedHashMap<Double, CompareRow>()
        fun row(d: Date) = byDay[d.t] ?: CompareRow(d, CompareValues(), CompareValues())
        for (w in whoop) {
            val d = calendar.startOfDay(w.wakeOnset ?: w.cycleStart.addingTimeInterval(86400.0))
            val r = row(d)
            r.whoop = CompareValues(w.recovery, w.hrv, w.restingHR, w.asleepMin?.let { it / 60 }, w.strain)
            byDay[d.t] = r
        }
        if (byDay.isEmpty()) return emptyList()
        for (n in nights) {
            if (n.source != null || n.lowQuality) continue
            val d = calendar.startOfDay(n.outOfBed)
            val r = byDay[d.t] ?: continue
            r.wateen.hrv = n.rmssd; r.wateen.restingHR = n.restingHR; r.wateen.sleepHours = n.asleepMinutes / 60
        }
        for ((day, score) in recoveries) byDay[calendar.startOfDay(day).t]?.wateen?.recovery = score.toDouble()
        for (s in days) {
            if (s.source != null) continue
            val st = s.strain ?: continue
            byDay[calendar.startOfDay(s.day).t]?.wateen?.strain = st
        }
        return byDay.values.filter { !it.wateen.isEmpty }.sortedByDescending { it.day.t }
    }

    fun agreement(rows: List<CompareRow>): List<MetricAgreement> {
        val metrics: List<Triple<String, String, (CompareValues) -> Double?>> = listOf(
            Triple("Recovery", "%") { it.recovery }, Triple("HRV", "ms") { it.hrv },
            Triple("Resting HR", "bpm") { it.restingHR }, Triple("Sleep", "h") { it.sleepHours }, Triple("Strain", "") { it.strain },
        )
        return metrics.mapNotNull { (name, unit, kp) ->
            val pairs = rows.mapNotNull { r -> val a = kp(r.whoop); val b = kp(r.wateen); if (a != null && b != null) a to b else null }
            if (pairs.isEmpty()) return@mapNotNull null
            val diffs = pairs.map { it.second - it.first }
            MetricAgreement(name, unit, pairs.size, diffs.sum() / diffs.size, diffs.map { abs(it) }.sum() / diffs.size,
                if (pairs.size >= 5) pearson(pairs) else null)
        }
    }

    fun pearson(p: List<Pair<Double, Double>>): Double? {
        val n = p.size.toDouble()
        val mx = p.map { it.first }.sum() / n
        val my = p.map { it.second }.sum() / n
        var sxy = 0.0; var sxx = 0.0; var syy = 0.0
        for ((x, y) in p) { val dx = x - mx; val dy = y - my; sxy += dx * dy; sxx += dx * dx; syy += dy * dy }
        if (sxx <= 0 || syy <= 0) return null
        return sxy / sqrt(sxx * syy)
    }
}
