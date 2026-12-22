package com.wateen.shared.health

import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.math.abs
import kotlin.math.exp

/** A value beside its usual one, and whether it moved. Port of DashValue in Dashboard.swift. */
data class Compared(val value: Double?, val usual: Double?, val direction: Int = 0, val good: Boolean? = null) {
    companion object {
        fun of(v: Double?, usual: Double?, higherIsGood: Boolean?, tolerance: Double = 0.03): Compared {
            if (v == null || usual == null || usual == 0.0) return Compared(v, usual)
            val change = (v - usual) / abs(usual)
            val direction = if (change > tolerance) 1 else if (change < -tolerance) -1 else 0
            return Compared(v, usual, direction, if (direction == 0 || higherIsGood == null) null else (direction == 1) == higherIsGood)
        }
    }
}

/** My Dashboard's rows, each against the last 30 days. */
class DashboardValues(private val t: Today, private val person: Person, now: Moment, cal: Cal) {
    private val month = t.nights.filter { it.outOfBed > now - 30 * 86400.0 && !it.lowQuality }
    private val days = t.days.filter { !cal.sameDay(it.day, now) && it.day > now - 31 * 86400.0 }
    private val weekStart = cal.startOfDay(now, -6)
    private fun zoneMinutes(zones: IntRange) = t.zoneDays.filter { it.day >= weekStart }.sumOf { d -> zones.sumOf { d.minutes.getOrElse(it) { 0.0 } } }.let { Compared(it, it) }

    val hrv get() = Compared.of(t.night?.rmssd, t.baseline.lnRMSSD?.let { exp(it.mean) }, true)
    val restingHR get() = Compared.of(t.night?.restingHR, t.baseline.restingHR?.mean, false)
    val steps get() = Compared.of(t.steps?.toDouble(), Stats.mean(days.mapNotNull { it.steps?.toDouble() }), true)
    val zonesLow get() = zoneMinutes(0..2)
    val zonesHigh get() = zoneMinutes(3..4)
    val calories get() = Compared.of(t.burn?.totalKcal, Stats.mean(days.mapNotNull { it.kcal }), null)
    /** Minutes. */
    val sleepDebt: Compared get() {
        if (month.isEmpty()) return Compared(null, null)
        val debt = SleepDebt.hours(month, person.sleepNeed)
        // The iPhone divides the same debt by 7 for its "usual" line (docs/android/PLAN.md); kept the same until that is settled.
        return Compared.of(debt * 60, debt / 7 * 60, false, 0.05)
    }
}
