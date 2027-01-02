package com.wateen.shared.health

import com.wateen.shared.time.Moment
import com.wateen.shared.time.rounded
import kotlin.test.*

/** Hours without records, filled in from the steps counted through them. HoleFillTests.swift has the same cases. Made-up days. */
class HoleFillTest {
    private val t0 = Moment(1_800_000_000.0)
    private fun at(h: Double) = t0 + h * 3600
    private fun day(open: Boolean = false) = TrackingDay.Span(t0, t0, if (open) null else at(24.0))
    private fun cut(from: Double, to: Double, steps: Int) = Triple(from, to, steps)

    /** Half minutes without the [missing] hours; the first one after a hole holds its steps. */
    private fun epochs(from: Double = -12.0, to: Double = 48.0, bpm: Double? = 70.0, missing: List<Triple<Double, Double, Int>> = emptyList()) =
        ((from * 120).toInt() until (to * 120).toInt()).mapNotNull { k ->
            val h = k / 120.0
            if (missing.any { h >= it.first && h < it.second }) null else Epoch(at(h), bpm, steps = missing.firstOrNull { h == it.second }?.third ?: 0)
        }
    private fun fill(vararg missing: Triple<Double, Double, Int>, open: Boolean = false): List<HoleFill.Hole> {
        val all = epochs(missing = missing.toList())
        return HoleFill.toFill(all.filter { it.start >= t0 && it.start < at(24.0) }, day(open), at(if (open) 24.0 else 60.0)) { all }
    }
    private fun same(want: List<HoleFill.Hole>, got: List<HoleFill.Hole>, why: String = "") {
        assertEquals(want.size, got.size, why)
        want.zip(got).forEach { (a, b) -> assertEquals(a.hours, b.hours, 1e-9, why); assertEquals(a.steps, b.steps, 1e-6, why) }
    }
    private fun hole(hours: Double, steps: Double) = HoleFill.Hole(hours, steps)

    @Test fun checkNumbers() {
        for ((h, want) in listOf(hole(6.0, 0.0) to (4.662000 to 1.575864), hole(5.0, 1000.0) to (27.174667 to 3.794664), hole(2.0, 3000.0) to (48.249204 to 11.664077))) {
            assertEquals(want.first, HoleFill.load(listOf(h)), 1e-6); assertEquals(want.second, HoleFill.effort(listOf(h)), 1e-6)
        }
    }

    @Test fun aFinishedDayWithATenthMissingIsFilled() {
        same(listOf(hole(5.0, 1000.0)), fill(cut(10.0, 15.0, 1000)))
        same(listOf(hole(2.4, 50.0)), fill(cut(10.0, 12.4, 50)), "10 % exactly")
        same(listOf(hole(1.5, 30.0), hole(1.0, 20.0)), fill(cut(3.0, 4.5, 30), cut(10.0, 11.0, 20)), "two that add up")
    }

    @Test fun whatChangesNothing() {
        same(emptyList(), fill(cut(10.0, 10 + 0.099 * 24, 900)), "9.9 % missing")
        same(emptyList(), fill(), "a full day")
        same(emptyList(), fill(cut(10.0, 15.0, 1000), open = true), "the day still going")
        same(emptyList(), fill(cut(0.1, 24.0, 1000)), "fewer than 20 heart rates")
        // Off the wrist: records without a heart rate.
        val off = epochs().map { if (it.start >= at(8.0) && it.start < at(18.0)) it.copy(bpm = null) else it }
        same(emptyList(), HoleFill.toFill(off.filter { it.start >= t0 && it.start < at(24.0) }, day(), at(60.0)) { off })
        // Breaks under two minutes, however many.
        val gappy = epochs(0.0, 24.0).filterIndexed { i, _ -> i % 5 < 2 }
        same(emptyList(), HoleFill.toFill(gappy, day(), at(60.0)) { gappy })
        val s = StrainScore.of(epochs(0.0, 24.0, 130.0), 60.0, 30, false); assertEquals(s, s.adding(emptyList()))
    }

    @Test fun aHoleAcrossTheEdgeIsSplit() {
        // Four of six hours before the next sleep, with the same share of the steps.
        same(listOf(hole(4.0, 400.0)), fill(cut(20.0, 26.0, 600)))
        same(listOf(hole(4.0, 400.0)), fill(cut(-2.0, 4.0, 600)))
        // Nothing came after it: no steps known.
        same(listOf(hole(4.0, 0.0)), fill(cut(20.0, 48.0, 600)))
    }

    @Test fun loadStrainAndActiveCaloriesRiseTheRestStays() {
        val e = epochs(0.0, 0.5, 130.0); val h = listOf(hole(5.0, 1000.0)); val model = BurnModel.of(60.0, 190.0, 30, false, 75.0, 175.0)
        val s = StrainScore.of(e, 60.0, 30, false); val f = s.adding(h)
        assertEquals(s.load + 27.174667, f.load, 1e-6); assertEquals(StrainScore.fromLoad(f.load), f.strain); assertTrue(f.strain > s.strain)
        assertEquals(s.trimp, f.trimp); assertEquals(s.zoneMinutes, f.zoneMinutes)
        val k = EnergyBurn.of(e, 86400.0, model); val g = k.adding(h, model)
        assertEquals((k.activeKcal + model.perReserve * 3.794664).rounded(), g.activeKcal); assertEquals(k.restingKcal, g.restingKcal)
    }
}
