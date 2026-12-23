package com.wateen.shared.health

import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment

// Port of TrendData.swift: one value a day for the Trends pages.

@kotlinx.serialization.Serializable
data class TrendPoint(val day: Moment, val value: Double, val imported: Boolean = false)

enum class TrendMetric(val title: String, val higherIsBetter: Boolean = true) {
    RECOVERY("Recovery"), HRV("HRV"), RESTING_HR("Resting HR", false), SLEEP_HOURS("Hours asleep"), SLEEP_SCORE("Sleep score"),
    EFFICIENCY("Sleep efficiency"), STRAIN("Strain"), STEPS("Steps"), CALORIES("Calories burned"), BREATHING("Breathing rate", false),
    SKIN_TEMP("Skin temperature"), SLEEP_DEBT("Sleep debt", false), VO2("VO₂ max"),
}

object Trends {
    /** Daily points, oldest first, from [days] days ago to the day of [now]. */
    fun series(metric: TrendMetric, store: DayStore, need: Double, days: Int, now: Moment, cal: Cal): List<TrendPoint> {
        val from = cal.startOfDay(now, -(days - 1))
        val out = HashMap<Double, TrendPoint>()
        fun put(day: Moment, v: Double?, imported: Boolean = false) { if (v != null && day >= from) out[day.t] = TrendPoint(day, v, imported) }
        val all = store.nights()
        val measured = all.filter { !it.isImported && !it.lowQuality }
        val tempMean = Stats.mean(measured.mapNotNull { it.skinTemp })
        fun of(n: SleepNight, before: List<SleepNight>): Double? = when (metric) {
            TrendMetric.HRV -> n.rmssd
            TrendMetric.RESTING_HR -> n.restingHR
            TrendMetric.SLEEP_HOURS -> n.asleepMinutes / 60
            TrendMetric.EFFICIENCY -> n.efficiency * 100
            TrendMetric.SLEEP_SCORE -> SleepScore(n, before.takeLast(4), need, cal = cal).score?.toDouble()
            TrendMetric.BREATHING -> n.respiratoryRate
            TrendMetric.SKIN_TEMP -> if (tempMean == null) null else n.skinTemp?.let { it - tempMean }
            // One night at a time, as on Home.
            TrendMetric.SLEEP_DEBT -> SleepDebt.hours(listOf(n), need, cal = cal)
            else -> null
        }
        // Imported nights first, so the band's own overwrite them.
        for (n in all) if (n.isImported) put(cal.startOfDay(n.outOfBed), of(n, emptyList()), true)
        measured.forEachIndexed { i, n -> if (n.outOfBed >= from) put(cal.startOfDay(n.outOfBed), of(n, measured.subList(maxOf(0, i - 4), i))) }
        for (d in store.days()) put(cal.startOfDay(d.day), when (metric) {
            TrendMetric.RECOVERY -> d.recovery?.toDouble()
            TrendMetric.STRAIN -> d.strain
            TrendMetric.STEPS -> d.steps?.toDouble()
            TrendMetric.CALORIES -> d.kcal
            else -> null
        })
        return out.values.sortedBy { it.day.t }
    }
}

/** Bests, lows and counts over a period (Trends > Highlights, Profile). */
class Highlights(series: (TrendMetric) -> List<TrendPoint>) {
    private val recovery = series(TrendMetric.RECOVERY)
    private val sleep = series(TrendMetric.SLEEP_HOURS)
    private val strain = series(TrendMetric.STRAIN)
    private val hrv = series(TrendMetric.HRV)
    private val resting = series(TrendMetric.RESTING_HR)
    val bestRecovery = recovery.maxByOrNull { it.value }
    val lowestRecovery = recovery.minByOrNull { it.value }
    val longestSleep = sleep.maxByOrNull { it.value }
    val maxStrain = strain.maxByOrNull { it.value }
    val highestHRV = hrv.maxByOrNull { it.value }
    val lowestHRV = hrv.minByOrNull { it.value }
    val lowestResting = resting.minByOrNull { it.value }
    val highestResting = resting.maxByOrNull { it.value }
    val sevenHourNights = sleep.count { it.value >= 7 }
    val highRecoveryDays = recovery.count { it.value >= 67 }
    val hardDays = strain.count { it.value >= 14 }
    val isEmpty get() = bestRecovery == null && longestSleep == null && maxStrain == null && highestHRV == null
}
