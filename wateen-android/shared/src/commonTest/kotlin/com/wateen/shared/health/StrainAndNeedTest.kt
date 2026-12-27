package com.wateen.shared.health

import com.wateen.shared.band.MotionState
import com.wateen.shared.imports.WhoopDay
import com.wateen.shared.time.Moment
import kotlin.test.*

/** The same numbers as WhoopTuningTests, CoreTests and BandAnalyticsTests in Swift. */
class StrainAndNeedTest {
    private val start = Moment(1_800_000_000.0 - 978_307_200.0)

    @Test fun strainRisesFrom0WithoutAJump() {
        val s = WhoopTuning.STANDARD
        assertEquals(13.525, s.strain(200.0), 0.001); assertEquals(0.0, s.strain(0.0)); assertEquals(0.0, s.load(0.0))
        for (l in listOf(0.01, 1.0, 5.41, 5.43, 123.0, 900.0)) assertEquals(l, s.load(s.strain(l)), 1e-6)
        val edge = WhoopTuning.LIGHTEST_LOAD; val step = 1e-4
        assertEquals((s.strain(edge) - s.strain(edge - step)) / step, (s.strain(edge + step) - s.strain(edge)) / step, 1e-3)
    }

    @Test fun debtAsWhoopShowedIt() {
        assertEquals(126.0, SleepDebt.carried(8 + 37 / 60.0, 4 + 25 / 60.0) * 60, 0.01) // 7 Dec 2026: 2:06
        assertEquals(122.5, SleepDebt.carried(8 + 1 / 60.0, 3 + 56 / 60.0) * 60, 0.01)  // 6 Dec 2026: 2:02
        assertEquals(127.0 / 60, SleepDebt.carried(10.0, 2.0)); assertEquals(0.0, SleepDebt.carried(8.0, 9.0))
        assertEquals(59.0, SleepNeed.strainHours(17.9) * 60, 0.2)
    }

    @Test fun theBaselineFollowsTheNewestNights() {
        val days = (0 until 13).map { i -> val t = start + i * 86400.0
            WhoopDay(t, sleepOnset = t, wakeOnset = t + 8 * 3600.0, sleepDebtMin = 0.0, sleepNeedMin = if (i < 8) 464.0 else 482.0) }
        assertEquals(482.0, WhoopTuningFit.fit(days, emptyList(), emptyList()).sleepBaseHours!! * 60, 0.6)
    }

    private fun splitNight(awake: Int): List<Epoch> {
        val out = mutableListOf<Epoch>()
        fun add(n: Int, hr: Double, motion: MotionState, move: Double) = repeat(n) { i ->
            val bpm = hr + (if (i % 2 == 0) 0.5 else -0.5); val base = 60000 / bpm
            out += Epoch(start + out.size * 30.0, bpm, List(30) { base + (if (it % 2 == 0) 20 else -20) }, move, 0, 34.0, motion)
        }
        add(240, 96.0, MotionState.WAKE, 0.2); add(170, 79.0, MotionState.SLEEP, 0.006); add(awake, 108.0, MotionState.WAKE, 0.5)
        add(800, 63.0, MotionState.SLEEP, 0.006); add(100, 90.0, MotionState.WAKE, 0.2)
        return out
    }

    @Test fun aShortWakeUpDoesNotCutTheNight() {
        val e = splitNight(14); val whole = assertNotNull(SleepAnalyzer.analyze(e))
        assertEquals(0.0, whole.inBed.since(start + 240 * 30.0), 300.0); assertEquals(485.0, whole.asleepMinutes, 3.0)
        assertEquals(400.0, SleepAnalyzer.analyze(splitNight(80))!!.asleepMinutes, 3.0)
        assertEquals(whole.inBed, SleepAnalyzer.rejoined(whole.copy(inBed = whole.inBed + 92 * 60.0, asleepMinutes = 400.0), e)?.inBed)
        assertNull(SleepAnalyzer.rejoined(whole, e))
    }
}
