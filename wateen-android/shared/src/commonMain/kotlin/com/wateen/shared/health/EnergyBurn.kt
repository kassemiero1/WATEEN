package com.wateen.shared.health

import com.wateen.shared.imports.WhoopWorkout
import com.wateen.shared.time.rounded
import kotlin.math.abs
import kotlinx.serialization.Serializable

// Port of EnergyBurn.swift.

class BurnModel private constructor(
    val bmrPerMin: Double, val restingHR: Double, val maxHR: Double, val perReserve: Double, val scale: Double,
) {
    fun share(hr: Double): Double = ((hr - restingHR) / (maxHR - restingHR)).coerceIn(0.0, 1.0)
    fun activePerMin(hr: Double): Double = perReserve * effort(share(hr))
    fun kcal(avgHR: Double, minutes: Double): Double = ((bmrPerMin + activePerMin(avgHR)) * minutes).rounded()

    /** Scaled to the calories WHOOP gave for the same workouts (needs 3). */
    fun calibrated(to: List<WhoopWorkout>): BurnModel {
        val ratios = to.mapNotNull { w ->
            val hr = w.avgHR ?: return@mapNotNull null
            val mins = w.durationMin ?: w.end?.let { it.since(w.start) / 60 } ?: return@mapNotNull null
            val observed = (w.kcal ?: return@mapNotNull null) - bmrPerMin * mins
            val predicted = activePerMin(hr) / scale * mins
            if (mins >= 10 && share(hr) >= 0.3 && predicted > 20 && observed > 0) observed / predicted else null
        }
        if (ratios.size < 3) return this
        val s = Stats.median(ratios)!!.coerceIn(0.5, 1.5)
        return BurnModel(bmrPerMin, restingHR, maxHR, perReserve / scale * s, s)
    }

    companion object {
        const val AWAKE_OFFSET = 5.0

        fun of(restingHR: Double, maxHR: Double?, age: Int, female: Boolean, weightKg: Double, heightCm: Double,
               vo2max: Double? = null, scale: Double = 1.0): BurnModel {
            val rest = restingHR + AWAKE_OFFSET
            val vo2 = vo2max ?: normVO2max(age, female)
            return BurnModel(bmr(age, female, weightKg, heightCm) / 1440, rest, maxOf(maxHR ?: HeartZones.ageMax(age), rest + 40),
                maxOf(0.0, vo2 - 3.5) * weightKg * 5 / 1000 * scale, scale)
        }
        /** Mifflin-St Jeor, kcal a day. */
        fun bmr(age: Int, female: Boolean, weightKg: Double, heightCm: Double): Double =
            10 * weightKg + 6.25 * heightCm - 5 * age + (if (female) -161 else 5)
        fun normVO2max(age: Int, female: Boolean): Double {
            val a = age.coerceIn(18, 80)
            return if (female) 44.5 - 0.30 * a else 51.5 - 0.33 * a
        }
        /** No work under 25 % of reserve, full from 50 %. */
        fun effort(f: Double): Double { val t = ((f - 0.25) / 0.25).coerceIn(0.0, 1.0); return f * t * t * (3 - 2 * t) }
    }
}

@Serializable
data class EnergyBurn(val activeKcal: Double, val restingKcal: Double) {
    val totalKcal: Double get() = activeKcal + restingKcal

    companion object {
        fun of(epochs: List<Epoch>, elapsedSeconds: Double, model: BurnModel): EnergyBurn {
            val e = epochs.filter { it.bpm != null }.sortedBy { it.start.t }
            var active = 0.0
            for (i in e.indices) {
                val near = e.subList(maxOf(0, i - 1), minOf(e.size - 1, i + 1) + 1)
                    .filter { abs(it.start.since(e[i].start)) <= 60 }.mapNotNull { it.bpm }.sorted()
                active += model.activePerMin(near[near.size / 2]) * (Epoch.LENGTH / 60)
            }
            return EnergyBurn(active.rounded(), (model.bmrPerMin * 1440 * (elapsedSeconds / 86400).coerceIn(0.0, 1.0)).rounded())
        }
    }
}
