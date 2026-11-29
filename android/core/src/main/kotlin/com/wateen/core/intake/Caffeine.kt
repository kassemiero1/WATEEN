package com.wateen.core.intake

import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max

// Ported from WateenCore/Intake/Caffeine.swift. Times are epoch milliseconds.

data class CaffeineDose(val milligrams: Double, val timeMs: Long)

/**
 * How much caffeine is still in the body: each drink counts in full from the
 * moment it's logged, then halves every [halfLifeHours]. Absorption is left
 * out on purpose ("I just had 400 mg" reads 400). An estimate.
 */
class CaffeineModel(val halfLifeHours: Double = 5.0) {
    private val eliminationRate: Double get() = ln(2.0) / halfLifeHours

    /** How far back drinks still matter: 7 half-lives, at least 36 h. */
    val lookbackMs: Long get() = (max(36.0, halfLifeHours * 7) * 3_600_000).toLong()

    /** Milligrams at [atMs] from doses taken at or before it. */
    fun amount(atMs: Long, doses: List<CaffeineDose>): Double {
        val ke = eliminationRate
        return doses.sumOf { d ->
            val t = (atMs - d.timeMs) / 3_600_000.0
            if (t < 0) 0.0 else d.milligrams * exp(-ke * t)
        }
    }

    /** Sampled curve for charts. */
    fun curve(fromMs: Long, toMs: Long, stepMs: Long = 600_000, doses: List<CaffeineDose>): List<Pair<Long, Double>> {
        if (toMs <= fromMs) return emptyList()
        return (fromMs..toMs step stepMs).map { it to amount(it, doses) }
    }

    /** First time at or after [atMs] when the level is below [threshold]; [atMs] if already below. */
    fun timeBelow(threshold: Double, atMs: Long, doses: List<CaffeineDose>, horizonHours: Double = 48.0): Long? {
        val taken = doses.filter { it.timeMs <= atMs }
        val now = amount(atMs, taken)
        if (now < threshold) return atMs
        val hours = ln(now / threshold) / eliminationRate
        if (hours > horizonHours) return null
        return atMs + (hours * 3_600_000).toLong() + 1000
    }
}

/** Common drinks with typical caffeine content (mg per serving). */
data class CaffeinePreset(val id: String, val name: String, val milligrams: Double) {
    companion object {
        val all = listOf(
            CaffeinePreset("espresso", "Espresso", 63.0),
            CaffeinePreset("coffee", "Coffee", 95.0),
            CaffeinePreset("arabic", "Arabic coffee", 30.0),
            CaffeinePreset("tea", "Tea", 47.0),
            CaffeinePreset("energy", "Energy drink", 80.0),
            CaffeinePreset("cola", "Cola", 34.0),
        )
    }
}
