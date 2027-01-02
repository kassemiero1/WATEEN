package com.wateen.shared.health

import com.wateen.shared.time.Moment
import com.wateen.shared.time.rounded
import kotlin.math.pow

/**
 * Hours without records. The band's step counter keeps running while nothing reaches Wateen, so the steps through
 * them are measured. When a finished day misses 10 % or more of its records, the load and the active calories of the
 * missing hours are estimated from those steps. Port of HoleFill.swift, where the evidence is.
 */
object HoleFill {
    /** A stretch with no records at all. Records without a heart rate are a band that was taken off: not a hole. */
    data class Hole(val hours: Double, val steps: Double)

    private const val SHORTEST = 120.0
    /** The share of a day that has to be missing before anything is added. */
    const val LEAST = 0.1
    /** How far the records are read past a day's edges, so a hole there has its real ends and steps. */
    const val BEFORE = 12 * 3600.0
    const val AFTER = 24 * 3600.0

    /**
     * The holes to fill in a day: none while it is still going, with fewer than 20 heart rates, or with less than 10 %
     * missing. [around]: epochs from [BEFORE] the day to [AFTER] it, used only to find the holes and built only when
     * the day's own [epochs] already show 10 % missing: more records can only shrink a hole.
     */
    fun toFill(epochs: List<Epoch>, day: TrackingDay.Span, now: Moment, around: () -> List<Epoch>): List<Hole> {
        if (day.end == null || epochs.count { it.bpm != null } < 20) return emptyList()
        val end = day.until(now); val long = LEAST * end.since(day.start)
        fun enough(h: List<Hole>) = h.sumOf { it.hours } * 3600 >= long
        if (!enough(holes(epochs, day.start, end))) return emptyList()
        return holes(around(), day.start, end).takeIf(::enough).orEmpty()
    }

    /** Holes between [from] and [to]. [epochs] may run past both: a hole across an edge counts for the part inside, with the same share of its steps. */
    fun holes(epochs: List<Epoch>, from: Moment, to: Moment): List<Hole> {
        if (epochs.isEmpty()) return emptyList()
        val out = mutableListOf<Hole>()
        fun add(a: Moment, b: Moment, steps: Int) {
            val whole = b.since(a); val part = minOf(b.t, to.t) - maxOf(a.t, from.t)
            if (part >= SHORTEST && whole > 0) out += Hole(part / 3600, steps * part / whole)
        }
        if (epochs.first().start > from) add(from, epochs.first().start, epochs.first().steps)
        // The steps of a hole land in the first epoch after it (Epoch.build).
        for ((a, b) in epochs.zipWithNext()) add(a.start + Epoch.LENGTH, b.start, b.steps)
        val over = epochs.last().start + Epoch.LENGTH
        if (over < to) add(over, to, 0)
        return out
    }

    /** The strain load to add. */
    fun load(holes: List<Hole>): Double = holes.sumOf { it.hours * (0.777 + 0.0672 * (it.steps / it.hours).pow(0.8)) }
    /** The active calories to add, in minutes at the model's full effort (times [BurnModel.perReserve]). */
    fun effort(holes: List<Hole>): Double = holes.sumOf { it.hours * (0.1527 + 0.0005 * (it.steps / it.hours).pow(1.2)) } * 1.72
}

/** With the load of hours without records. TRIMP and zone minutes stay as measured. */
fun StrainScore.adding(holes: List<HoleFill.Hole>): StrainScore =
    if (holes.isEmpty()) this else (load + HoleFill.load(holes)).let { copy(strain = StrainScore.fromLoad(it), load = it) }

/** With the active calories of hours without records. Resting calories already cover the whole day. */
fun EnergyBurn.adding(holes: List<HoleFill.Hole>, model: BurnModel): EnergyBurn =
    if (holes.isEmpty()) this else copy(activeKcal = (activeKcal + model.perReserve * HoleFill.effort(holes)).rounded())
