package com.wateen.shared.age

import com.wateen.shared.health.SleepConsistency
import com.wateen.shared.health.HeartZones
import com.wateen.shared.health.Stats
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sqrt
import kotlinx.serialization.Serializable

// Port of VO2Max.swift and WateenAge.swift, which list the studies behind each number. All estimates.

enum class Sex { MALE, FEMALE }

/** One calendar day from whatever Wateen has: the band, a WHOOP export, Health Connect. */
@Serializable
data class HealthspanDay(
    val day: Moment,
    val sleepHours: Double? = null,
    val sleepOnset: Moment? = null,
    val wake: Moment? = null,
    /** WHOOP's own consistency %. */
    val whoopConsistency: Double? = null,
    /** Wateen's own ([com.wateen.shared.health.SleepConsistency]), for nights WHOOP gave none. */
    val consistency: Double? = null,
    val restingHR: Double? = null,
    val steps: Double? = null,
    val zoneLowMin: Double? = null,
    val zoneHighMin: Double? = null,
    val strengthMin: Double? = null,
    val maxHR: Double? = null,
) {
    internal val hasZones: Boolean get() = zoneLowMin != null || zoneHighMin != null
    internal val zoneMin: Double get() = (zoneLowMin ?: 0.0) + (zoneHighMin ?: 0.0)

    /** Fills the gaps from another source (this one wins). */
    fun merged(o: HealthspanDay): HealthspanDay {
        val own = sleepOnset != null && wake != null
        return copy(
            sleepHours = sleepHours ?: o.sleepHours, sleepOnset = if (own) sleepOnset else o.sleepOnset, wake = if (own) wake else o.wake,
            whoopConsistency = whoopConsistency ?: o.whoopConsistency, consistency = consistency ?: o.consistency, restingHR = restingHR ?: o.restingHR, steps = steps ?: o.steps,
            zoneLowMin = zoneLowMin ?: o.zoneLowMin, zoneHighMin = zoneHighMin ?: o.zoneHighMin, strengthMin = strengthMin ?: o.strengthMin,
            maxHR = listOfNotNull(maxHR, o.maxHR).maxOrNull(),
        )
    }
}

/** [birth]: once the month and day are known too. [exactAge]: the age with its fraction on the day being worked out ([on]). */
data class HealthspanProfile(val age: Int, val sex: Sex, val heightCm: Double, val weightKg: Double, val leanMassPct: Double? = null, val birth: Moment? = null, val exactAge: Double? = null) {
    val years: Double get() = exactAge ?: age.toDouble()
    fun on(day: Moment) = copy(exactAge = birth?.let { maxOf(14.0, day.since(it) / 86_400 / 365.25) })
    val bmi: Double get() = weightKg / (maxOf(1.0, heightCm) / 100).pow(2)
}

/** A VO2 max the person typed in. */
@Serializable
data class VO2Reference(val date: Moment, val value: Double, val kind: Kind) { enum class Kind { LAB, WHOOP } }

@Serializable
data class VO2Estimate(
    val value: Double, val error: Double, val nes: Double, val uth: Double?, val activityIndex: Double,
    val restingHR: Double, val maxHR: Double?, val calibration: Double, val calibrated: Boolean,
)

object VO2Max {
    const val SEATED_OFFSET = 5.0
    const val SUPINE_OFFSET = 2.0

    fun nes(age: Int, sex: Sex, bmi: Double, restingHR: Double, activityIndex: Double): Double =
        if (sex == Sex.MALE) 92.05 - 0.327 * age - 0.933 * bmi - 0.167 * restingHR + 0.257 * activityIndex
        else 70.77 - 0.244 * age - 0.749 * bmi - 0.107 * restingHR + 0.213 * activityIndex

    fun uth(maxHR: Double, restingHR: Double): Double = 15.3 * maxHR / maxOf(30.0, restingHR)

    /** Nes activity index (1-14.5) from zone minutes; needs 7 days. */
    fun activityIndex(days: List<HealthspanDay>): Double? {
        val rows = days.filter { it.hasZones }
        if (rows.size < 7) return null
        val weeks = rows.size / 7.0
        val active = rows.filter { it.zoneMin >= 15 }
        val perWeek = active.size / weeks
        val frequency = if (perWeek < 1) 0.0 else if (perWeek < 2) 1.0 else if (perWeek < 4) 2.0 else 3.0
        val hardPerWeek = rows.sumOf { it.zoneHighMin ?: 0.0 } / weeks
        val intensity = if (hardPerWeek >= 20) 10.0 else if (rows.sumOf { it.zoneMin } > 0 && frequency > 0) 5.0 else 0.0
        val average = if (active.isEmpty()) 0.0 else active.sumOf { it.zoneMin } / active.size
        return frequency + intensity + (if (average >= 30) 1.5 else 1.0)
    }

    /** From the 30 days before [asOf]; needs 7 nights with resting heart rate. */
    fun estimate(p: HealthspanProfile, days: List<HealthspanDay>, asOf: Moment, refs: List<VO2Reference> = emptyList(), cal: Cal = Cal()): VO2Estimate? {
        fun last(n: Int) = cal.addingDays(asOf, -n).let { from -> days.filter { it.day > from && it.day <= asOf } }
        val rhrs = last(30).mapNotNull { it.restingHR }.filter { it in 30.0..120.0 }
        if (rhrs.size < 7) return null
        val rhr = Stats.median(rhrs)!!
        val pa = activityIndex(last(28)) ?: 1.0
        val nes = nes(p.age, p.sex, p.bmi, rhr + SEATED_OFFSET, pa)
        val nesSE = if (p.sex == Sex.MALE) 5.8 else 5.1
        // Uth needs a heart rate that looks like a real maximum.
        val seen = last(180).mapNotNull { it.maxHR }.filter { it <= 230 }.maxOrNull()
        val uth = seen?.takeIf { it >= HeartZones.ageMax(p.age) - 8 }?.let { uth(it, rhr + SUPINE_OFFSET) }
        var value = nes
        var se = nesSE
        if (uth != null) {
            val wn = 1 / (nesSE * nesSE)
            val wu = 1 / (0.12 * uth * (0.12 * uth))
            value = (nes * wn + uth * wu) / (wn + wu)
            se = sqrt(1 / (wn + wu))
        }
        // The average gap to the person's own numbers, shrunk while there are few; WHOOP's in full.
        val known = refs.filter { it.date <= asOf }
        val whoop = known.filter { it.kind == VO2Reference.Kind.WHOOP }
        val usable = whoop.ifEmpty { known }
        val gaps = usable.mapNotNull { r -> estimate(p, days, r.date, cal = cal)?.let { r.value - it.value } }
        var shift = 0.0
        if (gaps.isNotEmpty()) {
            shift = gaps.sum() / (if (whoop.isEmpty()) gaps.size + 1 else gaps.size)
            se = minOf(se, if (usable.any { it.kind == VO2Reference.Kind.LAB }) 2.5 else 3.5)
        }
        return VO2Estimate((value + shift).coerceIn(10.0, 90.0), se, nes, uth, pa, rhr, seen, shift, shift != 0.0)
    }

    /** WHOOP's recommendation by age and sex (white paper, figure 4), interpolated. */
    fun recommended(age: Double, sex: Sex): Double {
        val t = if (sex == Sex.MALE) listOf(46, 46, 44, 42, 40, 37, 36, 34, 32, 30, 29, 27, 26, 25, 23, 22, 21) else listOf(40, 40, 38, 36, 34, 32, 30, 29, 27, 26, 25, 23, 22, 21, 20, 19, 18)
        val x = (age.coerceIn(20.0, 100.0) - 20) / 5
        val i = minOf(t.size - 2, x.toInt())
        return t[i] + (x - i) * (t[i + 1] - t[i])
    }

    /** Median for age and sex (FRIEND registry), interpolated. */
    fun norm(age: Int, sex: Sex): Double {
        val t = if (sex == Sex.MALE) listOf(48.0, 42.4, 37.8, 32.6, 28.2, 24.4) else listOf(37.6, 30.9, 27.9, 24.2, 20.9, 18.3)
        val a = age.toDouble().coerceIn(25.0, 75.0)
        val i = (0..4).first { a <= 35 + 10 * it }
        return t[i] + (a - (25 + 10 * i)) / 10 * (t[i + 1] - t[i])
    }
}

enum class HealthspanInput { SLEEP_HOURS, SLEEP_REGULARITY, ZONE_LOW, ZONE_HIGH, STRENGTH, STEPS, VO2_MAX, RESTING_HR, LEAN_MASS }

/** Averages over a window; the what-if sliders change these. */
data class HealthspanAverages(val values: Map<HealthspanInput, Double>, val vo2FromFormulaOnly: Boolean = true, val days: Int = 0)

data class AgeContribution(val input: HealthspanInput, val value: Double, val target: Double, val years: Double)

data class WateenAgeResult(
    val chronological: Double, val age: Double, val range: Double, val contributions: List<AgeContribution>, val days: Int, val pace: Double?,
) { val gap: Double get() = age - chronological }

enum class PaceBand {
    REVERSING, SLOWING, STEADY, ACCELERATED;
    companion object { fun of(pace: Double) = if (pace < 0) REVERSING else if (pace < 0.9) SLOWING else if (pace <= 1.1) STEADY else ACCELERATED }
}

object WateenAge {
    const val MIN_DAYS = 21
    const val MIN_INPUTS = 4
    /** The pace shows with the age, as WHOOP does, and is marked as calibrating until here: in the first month the last 30 days are the whole history, so it sits at 1.0x. */
    const val PACE_SETTLED_DAYS = 60

    /** Where a habit neither adds nor takes off years (WHOOP's white paper, table 1; see WateenAge.swift). */
    fun target(i: HealthspanInput, sex: Sex, age: Double): Double {
        val old = ((age - 20) / 60).coerceIn(0.0, 1.0)
        return when (i) {
            HealthspanInput.SLEEP_HOURS -> 7.0
            HealthspanInput.SLEEP_REGULARITY -> 70.0
            HealthspanInput.ZONE_LOW -> 100 - 30 * old
            HealthspanInput.ZONE_HIGH -> 10 - 3 * old
            HealthspanInput.STRENGTH -> 40.0
            HealthspanInput.STEPS -> 8000 - 2400 * ((age - 55) / 10).coerceIn(0.0, 1.0)
            HealthspanInput.VO2_MAX -> VO2Max.recommended(age, sex)
            HealthspanInput.RESTING_HR -> if (sex == Sex.MALE) 60.0 else 64.0
            HealthspanInput.LEAN_MASS -> if (sex == Sex.MALE) 80.0 else 67.0
        }
    }

    /** Years one habit adds (+) or takes off (-). */
    fun years(i: HealthspanInput, v: Double, sex: Sex, age: Double, vo2Half: Boolean = false): Double {
        val t = target(i, sex, age)
        fun gain(top: Double, m: Double, cap: Double, pace: Double) = -10 * top * (1 - exp(-minOf(m, cap) / pace))
        return when (i) {
            HealthspanInput.SLEEP_HOURS -> if (v < 7) 1.06 * (7 - maxOf(4.0, v)) else if (v < 9) -0.25 * (1 - (v - 8) * (v - 8)) else 0.0
            HealthspanInput.SLEEP_REGULARITY -> 0.03 * (70 - v.coerceIn(40.0, 100.0))
            HealthspanInput.ZONE_LOW -> 0.65 * (gain(0.40, maxOf(0.0, v), 600.0, 250.0) - gain(0.40, t, 600.0, 250.0))
            HealthspanInput.ZONE_HIGH -> 0.30 * (gain(0.36, maxOf(0.0, v), 150.0, 100.0) - gain(0.36, t, 150.0, 100.0))
            HealthspanInput.STRENGTH -> 3.16 * (exp(-v.coerceIn(0.0, 120.0) / 62) - exp(-t / 62))
            HealthspanInput.STEPS -> 4.1 * (maxOf(0.0, t - maxOf(2000.0, v)) / 1000 * -ln(0.85) + (v.coerceIn(t, t + 2000) - t) / 1000 * ln(0.95))
            HealthspanInput.VO2_MAX -> 8.4 * ln(0.87) * ((v - t) / 3.5).coerceIn(-5.0, 5.0) * (if (vo2Half) 0.5 else 1.0)
            HealthspanInput.RESTING_HR -> 8.1 * ln(1.16) * (v.coerceIn(35.0, 100.0) - t) / 10
            HealthspanInput.LEAN_MASS -> (t - v).coerceIn(-15.0, 15.0).let { 8 * ln(1.11) * it / 10 * (if (it > 0) 1.0 else 0.25) }
        }
    }

    fun score(a: HealthspanAverages, p: HealthspanProfile, vo2Error: Double = 5.0): WateenAgeResult? {
        if (a.values.size < MIN_INPUTS) return null
        val out = mutableListOf<AgeContribution>()
        var variance = 1.5 * 1.5
        for (i in HealthspanInput.entries) {
            val v = a.values[i] ?: continue
            val years = years(i, v, p.sex, p.years, a.vo2FromFormulaOnly)
            out += AgeContribution(i, v, target(i, p.sex, p.years), years)
            variance += (0.35 * years).pow(2)
            if (i == HealthspanInput.VO2_MAX) variance += (8.4 * ln(0.87) / 3.5 * vo2Error * (if (a.vo2FromFormulaOnly) 0.5 else 1.0)).pow(2)
        }
        val gap = out.sumOf { it.years }.coerceIn(-15.0, 20.0)
        return WateenAgeResult(p.years, p.years + gap, sqrt(variance), out.sortedByDescending { abs(it.years) }, a.days, null)
    }

    /** WHOOP Age moves once a week: the end of last Saturday. */
    fun lastUpdate(now: Moment, cal: Cal): Moment = cal.startOfDay(now, -(cal.weekday(now) - 1)) - 1.0

    fun averages(days: List<HealthspanDay>, asOf: Moment, window: Int, p: HealthspanProfile, vo2: VO2Estimate?, cal: Cal = Cal()): HealthspanAverages {
        val from = cal.addingDays(asOf, -window)
        val rows = days.filter { it.day > from && it.day <= asOf }
        fun mean(v: List<Double>) = if (v.size >= 5) Stats.mean(v) else null
        val zones = rows.filter { it.hasZones }.takeIf { it.size >= 7 }
        val strength = rows.mapNotNull { it.strengthMin }.takeIf { it.size >= 7 }
        val values = mapOf(
            HealthspanInput.SLEEP_HOURS to mean(rows.mapNotNull { it.sleepHours }),
            HealthspanInput.SLEEP_REGULARITY to (mean(rows.mapNotNull { it.whoopConsistency ?: it.consistency }) ?: regularity(rows)),
            HealthspanInput.ZONE_LOW to zones?.let { z -> z.sumOf { it.zoneLowMin ?: 0.0 } / z.size * 7 },
            HealthspanInput.ZONE_HIGH to zones?.let { z -> z.sumOf { it.zoneHighMin ?: 0.0 } / z.size * 7 },
            HealthspanInput.STRENGTH to strength?.let { it.sum() / it.size * 7 },
            HealthspanInput.STEPS to mean(rows.mapNotNull { it.steps }),
            HealthspanInput.RESTING_HR to mean(rows.mapNotNull { it.restingHR }),
            HealthspanInput.VO2_MAX to vo2?.value,
            HealthspanInput.LEAN_MASS to p.leanMassPct,
        )
        val withData = rows.filter { it.sleepHours != null || it.restingHR != null || it.steps != null || it.zoneLowMin != null }
        return HealthspanAverages(values.mapNotNull { (k, v) -> v?.let { k to it } }.toMap(),
            vo2 == null || (vo2.uth == null && !vo2.calibrated), withData.distinctBy { cal.startOfDay(it.day) }.size)
    }

    /** Sleep consistency from bed and wake times alone (no naps), averaged: for rows that carry none. */
    fun regularity(rows: List<HealthspanDay>): Double? {
        val sleeps = rows.filter { it.sleepOnset != null && it.wake != null }.map { it.sleepOnset!! to it.wake!! }.sortedBy { it.second.t }
        if (sleeps.size < 5) return null
        val each = sleeps.indices.mapNotNull { SleepConsistency.percent(sleeps.subList(maxOf(0, it - 6), it + 1), sleeps[it].second) }
        return if (each.size >= 4) each.sum() / each.size else null
    }

    /** Wateen Age over 6 months, plus the pace of ageing once the last 30 days hold MIN_DAYS. */
    fun compute(days: List<HealthspanDay>, profile: HealthspanProfile, asOf: Moment, refs: List<VO2Reference> = emptyList(), cal: Cal = Cal()): Pair<WateenAgeResult?, VO2Estimate?> {
        val p = profile.on(asOf)
        val vo2 = VO2Max.estimate(p, days, asOf, refs, cal)
        val error = vo2?.error ?: 5.0
        val long = averages(days, asOf, 180, p, vo2, cal)
        val now = (if (long.days >= MIN_DAYS) score(long, p, error) else null) ?: return null to vo2
        val short = averages(days, asOf, 30, p, vo2, cal)
        val recent = if (short.days >= MIN_DAYS) score(short, p, error) else null
        return now.copy(pace = recent?.let { (1 + (it.gap - now.gap) / 0.5).coerceIn(-1.0, 3.0) }) to vo2
    }
}
