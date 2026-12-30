package com.wateen.shared.health

import com.wateen.shared.imports.WhoopDay
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment

/**
 * Port of BloodOxygen.swift: the night's plain average of the band's own readings. A byte from 70 to 100 is a
 * percentage, the others are its status codes. See docs/ALGORITHM_CHANGES.md, 30 Dec 2026. An estimate, not a medical reading.
 */
object BloodOxygen {
    val VALID = 70..100
    /** Fewer readings than this say too little about a night. */
    const val FEWEST = 30

    fun average(readings: List<Int>): Double? = readings.filter { it in VALID }.let { r -> if (r.size >= FEWEST) r.sum().toDouble() / r.size else null }
    internal fun ofNight(night: List<Epoch>): Double? = average(night.flatMap { it.oxygen.orEmpty() })

    /** A night saved before Wateen worked this out, with its number from its own readings by unix second. null when there is nothing to add. */
    fun filled(n: SleepNight, readings: Map<Long, Int>): SleepNight? {
        if (n.isImported || n.oxygen != null) return null
        return average(readings.filterKeys { it >= n.inBed.t && it < n.outOfBed.t }.values.toList())?.let { n.copy(oxygen = it) }
    }

    /** Each morning's number, in order: the band's (the longest sleep that ended that day), else WHOOP's from an export. */
    fun mornings(nights: List<SleepNight>, whoop: List<WhoopDay>, cal: Cal): List<TrendPoint> {
        val out = HashMap<Moment, TrendPoint>()
        for (d in whoop) d.spo2?.let { v -> d.morning(cal).let { out[it] = TrendPoint(it, v, true) } }
        val longest = HashMap<Moment, Double>()
        for (n in nights) {
            val v = n.oxygen; if (n.isImported || v == null) continue
            val day = cal.startOfDay(n.outOfBed)
            if (n.asleepMinutes > (longest[day] ?: 0.0)) { longest[day] = n.asleepMinutes; out[day] = TrendPoint(day, v) }
        }
        return out.values.sortedBy { it.day.t }
    }
}
