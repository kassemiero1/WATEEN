package com.wateen.core.healthspan

import com.wateen.core.nutrition.BiologicalSex
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import com.wateen.core.time.swiftRounded
import kotlinx.serialization.Serializable
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

// Kotlin twin of WateenCore/Healthspan (VO2Max.swift + WateenAge.swift).
// Same formulas, sources and numbers; see the Swift files for the method notes.

@Serializable
data class HealthspanDay(
    val day: Date,
    val sleepHours: Double? = null,
    val sleepOnset: Date? = null,
    val wake: Date? = null,
    val whoopConsistency: Double? = null,
    val restingHR: Double? = null,
    val steps: Double? = null,
    val zoneLowMin: Double? = null,
    val zoneHighMin: Double? = null,
    val strengthMin: Double? = null,
    val maxHR: Double? = null,
) {
    fun merged(o: HealthspanDay): HealthspanDay {
        val keepTimes = sleepOnset != null && wake != null
        return copy(
            sleepHours = sleepHours ?: o.sleepHours,
            sleepOnset = if (keepTimes) sleepOnset else o.sleepOnset,
            wake = if (keepTimes) wake else o.wake,
            whoopConsistency = whoopConsistency ?: o.whoopConsistency,
            restingHR = restingHR ?: o.restingHR,
            steps = steps ?: o.steps,
            zoneLowMin = zoneLowMin ?: o.zoneLowMin,
            zoneHighMin = zoneHighMin ?: o.zoneHighMin,
            strengthMin = strengthMin ?: o.strengthMin,
            maxHR = listOfNotNull(maxHR, o.maxHR).maxOrNull(),
        )
    }
}

data class HealthspanProfile(
    val age: Int, val sex: BiologicalSex, val heightCm: Double, val weightKg: Double, val leanMassPct: Double? = null,
) {
    val bmi: Double get() = weightKg / (max(1.0, heightCm) / 100).pow(2)
}

@Serializable
data class VO2Reference(val date: Date, val value: Double, val kind: Kind) {
    enum class Kind { LAB, WHOOP }
}

data class VO2Estimate(
    val value: Double, val error: Double, val nes: Double, val uth: Double?, val activityIndex: Double,
    val restingHR: Double, val maxHR: Double?, val calibration: Double, val calibrated: Boolean,
)

object VO2Max {
    const val seatedOffset = 5.0
    const val supineOffset = 2.0

    fun ageMax(age: Int): Double = (208 - 0.7 * age).swiftRounded()

    fun nes(age: Int, sex: BiologicalSex, bmi: Double, restingHR: Double, activityIndex: Double): Double {
        val a = age.toDouble()
        return when (sex) {
            BiologicalSex.MALE -> 92.05 - 0.327 * a - 0.933 * bmi - 0.167 * restingHR + 0.257 * activityIndex
            BiologicalSex.FEMALE -> 70.77 - 0.244 * a - 0.749 * bmi - 0.107 * restingHR + 0.213 * activityIndex
        }
    }

    fun uth(maxHR: Double, restingHR: Double) = 15.3 * maxHR / max(30.0, restingHR)

    private fun z(d: HealthspanDay) = (d.zoneLowMin ?: 0.0) + (d.zoneHighMin ?: 0.0)

    fun activityIndex(days: List<HealthspanDay>): Double? {
        val rows = days.filter { it.zoneLowMin != null || it.zoneHighMin != null }
        if (rows.size < 7) return null
        val weeks = rows.size / 7.0
        val active = rows.filter { z(it) >= 15 }
        val perWeek = active.size / weeks
        val freq = when { perWeek < 1 -> 0.0; perWeek < 2 -> 1.0; perWeek < 4 -> 2.0; else -> 3.0 }
        val hardPerWeek = rows.sumOf { it.zoneHighMin ?: 0.0 } / weeks
        val anyZone = rows.sumOf { z(it) } > 0
        val intensity = if (hardPerWeek >= 20) 10.0 else if (anyZone && freq > 0) 5.0 else 0.0
        val avgActive = if (active.isEmpty()) 0.0 else active.sumOf { z(it) } / active.size
        val duration = if (avgActive >= 30) 1.5 else 1.0
        return freq + intensity + duration
    }

    fun median(v: List<Double>): Double? {
        if (v.isEmpty()) return null
        val s = v.sorted(); val m = s.size / 2
        return if (s.size % 2 == 0) (s[m - 1] + s[m]) / 2 else s[m]
    }

    fun estimate(
        profile: HealthspanProfile, days: List<HealthspanDay>, asOf: Date,
        refs: List<VO2Reference> = emptyList(), calendar: WCalendar = WCalendar.current,
    ): VO2Estimate? {
        val from30 = calendar.addingDays(-30, asOf)
        val from28 = calendar.addingDays(-28, asOf)
        val recent = days.filter { it.day > from30 && it.day <= asOf }
        val rhrs = recent.mapNotNull { it.restingHR }.filter { it in 30.0..120.0 }
        if (rhrs.size < 7) return null
        val rhr = median(rhrs)!!
        val pa = activityIndex(days.filter { it.day > from28 && it.day <= asOf }) ?: 1.0
        val nesV = nes(profile.age, profile.sex, profile.bmi, rhr + seatedOffset, pa)
        val nesSE = if (profile.sex == BiologicalSex.MALE) 5.8 else 5.1

        val from180 = calendar.addingDays(-180, asOf)
        val seen = days.filter { it.day > from180 && it.day <= asOf }.mapNotNull { it.maxHR }.filter { it <= 230 }.maxOrNull()
        val uthV = if (seen != null && seen >= ageMax(profile.age) - 8) uth(seen, rhr + supineOffset) else null

        var value = nesV; var se = nesSE
        if (uthV != null) {
            val uSE = 0.12 * uthV
            val wn = 1 / (nesSE * nesSE); val wu = 1 / (uSE * uSE)
            value = (nesV * wn + uthV * wu) / (wn + wu)
            se = sqrt(1 / (wn + wu))
        }
        val usable = refs.filter { it.date <= asOf }
        var cal = 0.0
        if (usable.isNotEmpty()) {
            val gaps = usable.mapNotNull { r -> estimate(profile, days, r.date, emptyList(), calendar)?.let { r.value - it.value } }
            if (gaps.isNotEmpty()) {
                val n = gaps.size.toDouble()
                cal = gaps.sum() / n * n / (n + 1)
                se = min(se, if (usable.any { it.kind == VO2Reference.Kind.LAB }) 2.5 else 3.5)
            }
        }
        value = max(10.0, min(90.0, value + cal))
        return VO2Estimate(value, se, nesV, uthV, pa, rhr, seen, cal, cal != 0.0)
    }

    fun norm(age: Int, sex: BiologicalSex): Double {
        val ages = doubleArrayOf(25.0, 35.0, 45.0, 55.0, 65.0, 75.0)
        val t = if (sex == BiologicalSex.MALE) doubleArrayOf(48.0, 42.4, 37.8, 32.6, 28.2, 24.4)
        else doubleArrayOf(37.6, 30.9, 27.9, 24.2, 20.9, 18.3)
        val a = min(75.0, max(25.0, age.toDouble()))
        for (i in 0 until ages.size - 1) if (a <= ages[i + 1]) {
            val f = (a - ages[i]) / (ages[i + 1] - ages[i])
            return t[i] + f * (t[i + 1] - t[i])
        }
        return t.last()
    }
}

enum class HealthspanInput(val group: Int, val source: String) {
    SLEEP_HOURS(0, "Cappuccio et al., Sleep 2010"),
    SLEEP_REGULARITY(0, "Windred et al., Sleep 2024"),
    ZONE_LOW(1, "Lee et al., Circulation 2022"),
    ZONE_HIGH(1, "Lee et al., Circulation 2022"),
    STRENGTH(1, "Momma et al., Br J Sports Med 2022"),
    STEPS(1, "Paluch et al., Lancet Public Health 2022; Banach et al., Eur J Prev Cardiol 2023"),
    VO2MAX(1, "Kodama et al., JAMA 2009"),
    RESTING_HR(1, "Zhang et al., CMAJ 2016"),
    LEAN_MASS(1, "Srikanthan & Karlamangla, Am J Med 2014"),
}

data class HealthspanAverages(
    val values: Map<HealthspanInput, Double>, val vo2FromFormulaOnly: Boolean = true, val days: Int = 0,
)

data class AgeContribution(val input: HealthspanInput, val value: Double, val target: Double, val years: Double)

data class WateenAgeResult(
    val chronological: Int, val age: Double, val range: Double, val contributions: List<AgeContribution>,
    val days: Int, val pace: Double? = null,
) {
    val gap: Double get() = age - chronological
}

enum class PaceBand { REVERSING, SLOWING, STEADY, ACCELERATED;
    companion object {
        fun of(pace: Double) = when {
            pace < 0 -> REVERSING; pace < 0.9 -> SLOWING; pace <= 1.1 -> STEADY; else -> ACCELERATED
        }
    }
}

object WateenAge {
    const val minDays = 21
    const val minInputs = 4
    const val paceMinDays = 60

    fun target(i: HealthspanInput, sex: BiologicalSex, age: Int): Double = when (i) {
        HealthspanInput.SLEEP_HOURS -> 7.0
        HealthspanInput.SLEEP_REGULARITY -> 70.0
        HealthspanInput.ZONE_LOW -> 150.0
        HealthspanInput.ZONE_HIGH -> 20.0
        HealthspanInput.STRENGTH -> 30.0
        HealthspanInput.STEPS -> 8000.0
        HealthspanInput.VO2MAX -> VO2Max.norm(age, sex)
        HealthspanInput.RESTING_HR -> if (sex == BiologicalSex.MALE) 60.0 else 64.0
        HealthspanInput.LEAN_MASS -> if (sex == BiologicalSex.MALE) 80.0 else 67.0
    }

    fun rawYears(i: HealthspanInput, v: Double, sex: BiologicalSex, age: Int, vo2Half: Boolean = false): Double {
        val t = target(i, sex, age)
        return when (i) {
            HealthspanInput.SLEEP_HOURS -> if (v >= 7) 0.0 else 10 * ln(1.12) * (7 - max(4.0, v)) / 1.5
            HealthspanInput.SLEEP_REGULARITY -> -10 * ln(1.3) * (min(100.0, max(40.0, v)) - 70) / 30
            HealthspanInput.ZONE_LOW -> {
                fun f(m: Double) = -0.40 * (1 - exp(-min(m, 900.0) / 250))
                10 * (f(max(0.0, v)) - f(t))
            }
            HealthspanInput.ZONE_HIGH -> {
                fun g(m: Double) = -0.36 * (1 - exp(-min(m, 500.0) / 100))
                10 * (g(max(0.0, v)) - g(t))
            }
            HealthspanInput.STRENGTH -> {
                fun h(m: Double) = ln(0.83) * min(max(0.0, m), 60.0) / 60
                10 * (h(v) - h(t))
            }
            HealthspanInput.STEPS -> {
                val below = (8000 - min(8000.0, max(2000.0, v))) / 1000 * -ln(0.85)
                val above = (min(12000.0, max(8000.0, v)) - 8000) / 1000 * ln(0.95)
                10 * (below + above)
            }
            HealthspanInput.VO2MAX -> {
                val mets = min(5.0, max(-5.0, (v - t) / 3.5))
                10 * ln(0.87) * mets * (if (vo2Half) 0.5 else 1.0)
            }
            HealthspanInput.RESTING_HR -> 10 * ln(1.09) * (min(100.0, max(40.0, v)) - t) / 10
            HealthspanInput.LEAN_MASS -> 10 * ln(0.80) * min(15.0, max(-15.0, v - t)) / 10
        }
    }

    fun score(a: HealthspanAverages, p: HealthspanProfile, vo2Error: Double = 5.0): WateenAgeResult? {
        val present = HealthspanInput.entries.filter { a.values[it] != null }
        if (present.size < minInputs) return null
        val rho = doubleArrayOf(0.2, 0.15)
        val out = mutableListOf<AgeContribution>()
        var variance = 1.5 * 1.5
        for (g in 0..1) {
            val inGroup = present.filter { it.group == g }
            if (inGroup.isEmpty()) continue
            val factor = 1 / (1 + (inGroup.size - 1) * rho[g])
            for (i in inGroup) {
                val v = a.values[i]!!
                val y = rawYears(i, v, p.sex, p.age, a.vo2FromFormulaOnly) * factor
                out += AgeContribution(i, v, target(i, p.sex, p.age), y)
                variance += (0.35 * y).pow(2)
                if (i == HealthspanInput.VO2MAX)
                    variance += (10 * ln(0.87) / 3.5 * vo2Error * factor * (if (a.vo2FromFormulaOnly) 0.5 else 1.0)).pow(2)
            }
        }
        val gap = min(20.0, max(-15.0, out.sumOf { it.years }))
        return WateenAgeResult(p.age, p.age + gap, sqrt(variance), out.sortedByDescending { abs(it.years) }, a.days)
    }

    fun averages(
        days: List<HealthspanDay>, asOf: Date, window: Int, p: HealthspanProfile, vo2: VO2Estimate?,
        calendar: WCalendar = WCalendar.current,
    ): HealthspanAverages {
        val from = calendar.addingDays(-window, asOf)
        val rows = days.filter { it.day > from && it.day <= asOf }
        fun mean(v: List<Double>, n: Int = 5) = if (v.size >= n) v.sum() / v.size else null
        val v = mutableMapOf<HealthspanInput, Double>()
        mean(rows.mapNotNull { it.sleepHours })?.let { v[HealthspanInput.SLEEP_HOURS] = it }
        (mean(rows.mapNotNull { it.whoopConsistency }) ?: regularity(rows, calendar))?.let { v[HealthspanInput.SLEEP_REGULARITY] = it }
        val zoneRows = rows.filter { it.zoneLowMin != null || it.zoneHighMin != null }
        if (zoneRows.size >= 7) {
            v[HealthspanInput.ZONE_LOW] = zoneRows.sumOf { it.zoneLowMin ?: 0.0 } / zoneRows.size * 7
            v[HealthspanInput.ZONE_HIGH] = zoneRows.sumOf { it.zoneHighMin ?: 0.0 } / zoneRows.size * 7
        }
        val strengthRows = rows.mapNotNull { it.strengthMin }
        if (strengthRows.size >= 7) v[HealthspanInput.STRENGTH] = strengthRows.sum() / strengthRows.size * 7
        mean(rows.mapNotNull { it.steps })?.let { v[HealthspanInput.STEPS] = it }
        mean(rows.mapNotNull { it.restingHR })?.let { v[HealthspanInput.RESTING_HR] = it }
        vo2?.let { v[HealthspanInput.VO2MAX] = it.value }
        p.leanMassPct?.let { v[HealthspanInput.LEAN_MASS] = it }
        val withData = rows.filter { it.sleepHours != null || it.restingHR != null || it.steps != null || it.zoneLowMin != null }
            .map { calendar.startOfDay(it.day) }.toSet()
        return HealthspanAverages(v, vo2?.let { it.uth == null && !it.calibrated } ?: true, withData.size)
    }

    fun regularity(rows: List<HealthspanDay>, calendar: WCalendar = WCalendar.current): Double? {
        fun minutes(d: Date, onset: Boolean): Double {
            var m = calendar.minuteOfDay(d).toDouble()
            if (onset && m > 12 * 60) m -= 24 * 60
            return m
        }
        val pairs = rows.mapNotNull { r ->
            val o = r.sleepOnset; val w = r.wake
            if (o == null || w == null) null else minutes(o, true) to minutes(w, false)
        }
        if (pairs.size < 5) return null
        val mo = VO2Max.median(pairs.map { it.first })!!; val mw = VO2Max.median(pairs.map { it.second })!!
        val dev = pairs.sumOf { abs(it.first - mo) + abs(it.second - mw) } / (pairs.size * 2)
        return min(100.0, max(0.0, 100 - 0.8 * dev))
    }

    data class Output(val age: WateenAgeResult?, val vo2: VO2Estimate?)

    fun compute(
        days: List<HealthspanDay>, p: HealthspanProfile, asOf: Date, refs: List<VO2Reference> = emptyList(),
        calendar: WCalendar = WCalendar.current,
    ): Output {
        val vo2 = VO2Max.estimate(p, days, asOf, refs, calendar)
        val long = averages(days, asOf, 180, p, vo2, calendar)
        val err = vo2?.error ?: 5.0
        val res = if (long.days >= minDays) score(long, p, err) else null
        if (res == null) return Output(null, vo2)
        val short = averages(days, asOf, 30, p, vo2, calendar)
        val s = if (long.days >= paceMinDays && short.days >= minDays) score(short, p, err) else null
        val pace = s?.let { min(3.0, max(-1.0, 1 + (it.gap - res.gap) / 0.5)) }
        return Output(res.copy(pace = pace), vo2)
    }
}
