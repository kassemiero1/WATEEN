package com.wateen.shared.health

import com.wateen.shared.band.MotionState
import com.wateen.shared.imports.WhoopDay
import com.wateen.shared.imports.WhoopWorkout
import com.wateen.shared.time.Moment
import kotlin.math.ln
import kotlin.math.pow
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
        // The night's ends moved by the stillness rule alone are no reason to touch a saved one.
        assertNull(SleepAnalyzer.rejoined(SleepAnalyzer.analyze(e, edges = false)!!, e))
    }

    /** Lying completely still from epoch 300 with a high heart rate, asleep later, a restless end, up at 1400 (made-up night). */
    private fun quietNight(moves: Boolean = true) = List(1500) { i ->
        val lying = i in 300 until 1300; val restless = i in 1300 until 1400
        val turn = i in 700 until 706; val deep = i in 420 until 620
        val hr = when { turn -> 78.0; i < 300 || i >= 1400 -> 92.0; i < 340 -> 76.0; deep -> 54.0; restless -> 60.0; else -> if (i / 6 % 2 == 0) 56.0 else 61.0 }
        val move = when { turn -> 0.2; restless -> if (i % 4 == 0) 0.02 else 0.006; lying -> 0.006; else -> 0.2 }
        Epoch(start + i * 30.0, hr, List(30) { 60000 / hr + (if (it % 2 == 0) 20 else -20) }, if (moves) move else null, 0, 34.0,
            if (!moves) null else if (lying || restless) MotionState.SLEEP else MotionState.WAKE)
    }

    /** The app wasn't running from half-minute 800 to 1160 of the quiet night. */
    @Test fun sleepRunsThroughHoursWithoutRecords() {
        val all = quietNight(); val whole = SleepAnalyzer.analyze(all)!!
        fun hole(steps: Int = 25, awakeAfter: Boolean = false, shift: Double = 0.0) = all.withIndex().filter { it.index !in 800 until 1160 }.map { (i, x) ->
            val y = if (i == 1160) x.copy(steps = steps, motion = if (awakeAfter) MotionState.WAKE else x.motion) else x
            if (i >= 1160) y.copy(start = y.start + shift) else y
        }
        val n = SleepAnalyzer.analyze(hole())!!
        assertEquals(whole.inBed, n.inBed); assertEquals(whole.outOfBed, n.outOfBed); assertEquals(whole.asleepMinutes, n.asleepMinutes)
        assertEquals(n.asleepMinutes, SleepStage.entries.filter { it != SleepStage.AWAKE }.sumOf { n.minutes[it]!! })
        // Judged on what was measured.
        assertTrue(!n.lowQuality); assertEquals(1.0, n.coverage!!, 0.01); assertEquals(whole.restingHR!!, n.restingHR!!, 3.0)
        // Walked in between, up after it, or away too long: the night ends at the hole.
        for (e in listOf(hole(steps = 300), hole(awakeAfter = true), hole(shift = 4 * 3600.0))) assertEquals(start + 800 * 30.0, SleepAnalyzer.analyze(e)?.outOfBed)
        // A night saved cut off is whole again; others are left alone.
        val cut = SleepAnalyzer.analyze(hole(steps = 300))!!
        assertEquals(whole.outOfBed, SleepAnalyzer.throughHole(cut, hole())?.outOfBed)
        assertNull(SleepAnalyzer.throughHole(cut, hole(steps = 300))); assertNull(SleepAnalyzer.throughHole(n, hole())); assertNull(SleepAnalyzer.throughHole(whole, all))
    }

    /** BandAnalyticsTests' syntheticDay: awake 2 hours, asleep about 8, awake. */
    private fun syntheticDay(): List<Epoch> {
        val out = mutableListOf<Epoch>()
        fun add(hr: Double, amp: Double, motion: MotionState, move: Double) { val base = 60000 / hr
            out += Epoch(start + out.size * 30.0, hr, List((30 * hr / 60).toInt()) { base + (if (it % 2 == 0) amp else -amp) / 2 }, move, if (motion == MotionState.WAKE) 3 else 0, 33.4, motion) }
        repeat(240) { add(if (it % 2 == 0) 80.0 else 84.0, 20.0, MotionState.WAKE, 0.2) }
        for (c in 0 until 5) {
            repeat(if (c < 3) 100 else 0) { add(50.0, 40.0, MotionState.SLEEP, 0.004) }
            repeat(if (c < 3) 40 else 120) { add(56.0, 24.0, MotionState.SLEEP, 0.006) }
            repeat(if (c < 3) 40 else 60) { add(if (it % 2 == 0) 58.0 else 64.0, 12.0, MotionState.SLEEP, 0.006) }
        }
        repeat(60) { add(56.0, 24.0, MotionState.SLEEP, 0.006) }; repeat(120) { add(if (it % 2 == 0) 85.0 else 90.0, 20.0, MotionState.WAKE, 0.25) }
        return out
    }

    /** The band off for 2 hours in the middle of the night. */
    @Test fun aGapEndsTheNight() {
        val from = start + 7200.0 + 4 * 3600.0; val day = syntheticDay().filter { it.start < from || it.start >= from + 7200.0 }
        fun hours(e: List<Epoch>) = SleepAnalyzer.analyze(e)!!.asleepMinutes / 60
        assertTrue(hours(day.map { if (it.start < from && it.start >= from - 60.0) it.copy(motion = MotionState.WAKE, movement = 0.2) else it }) < 5)
        assertTrue(hours(day.map { it.copy(movement = null, steps = 0, skinTemp = null, motion = null) }) < 5)
        assertTrue(hours(day) > 6.5) // Asleep on both sides without a step: only the records are missing.
    }

    @Test fun sleepRunsFromStillnessToStillness() {
        val e = quietNight(); val n = SleepAnalyzer.analyze(e)!!; val plain = SleepAnalyzer.analyze(e, edges = false)!!
        // From the last movement, though the heart was still fast; to the last 5 still minutes, not the restless end.
        assertEquals(300 * 30.0, n.inBed.since(start)); assertEquals(1300 * 30.0, n.outOfBed.since(start)); assertEquals(n.inBed, n.fellAsleep)
        // Turning over with a raised heart rate is the only time awake.
        assertEquals(3.0, n.minutes[SleepStage.AWAKE]); assertEquals(497.0, n.asleepMinutes); assertEquals(1, n.wakeups); assertEquals(0.994, n.efficiency, 1e-9)
        assertEquals(n.asleepMinutes, SleepStage.entries.filter { it != SleepStage.AWAKE }.sumOf { n.minutes[it]!! })
        // Deep sleep from the steady minutes: 200 half-minutes flat less the edges, plus the flat start.
        assertTrue(n.minutes[SleepStage.DEEP]!! in 85.0..125.0, "${n.minutes}")
        // Everything recovery reads from the body stays as first measured.
        assertEquals(plain, n.copy(inBed = plain.inBed, outOfBed = plain.outOfBed, stages = plain.stages, asleepMinutes = plain.asleepMinutes,
            efficiency = plain.efficiency, latencyMinutes = plain.latencyMinutes, wakeups = plain.wakeups, minutes = plain.minutes))
    }

    @Test fun withoutStillnessTheOldEndsStay() {
        // Never 5 minutes without a small movement, and a band that sends no movement at all.
        val restless = quietNight().mapIndexed { i, x -> if (i % 5 == 0) x.copy(movement = maxOf(0.02, x.movement!!)) else x }
        assertEquals(SleepAnalyzer.analyze(restless, edges = false), SleepAnalyzer.analyze(restless))
        val live = quietNight(moves = false)
        assertEquals(SleepAnalyzer.analyze(live, edges = false), SleepAnalyzer.analyze(live))
        assertEquals(31.5, SleepAnalyzer.deepMinutes(0.0)); assertEquals(98.8, SleepAnalyzer.deepMinutes(100.0), 1e-9)
    }

    /** testStillUpFlagKeepsASleepWhole in Swift: an hour flagged "up" in a still, slow sleep keeps it whole; still
     *  minutes with only the flag after it end the sleep shown, as on WHOOP, but not the one first found. */
    @Test fun theUpFlagKeepsASleepWhole() {
        val e = mutableListOf<Epoch>()
        fun add(minutes: Int, bpm: Double, motion: MotionState, movement: Double) =
            repeat(minutes * 2) { e += Epoch(start + e.size * 30.0, bpm, movement = movement, motion = motion) }
        add(60, 95.0, MotionState.WAKE, 0.2); add(216, 64.0, MotionState.SLEEP, 0.007); add(600, 100.0, MotionState.WAKE, 0.2)
        add(200, 63.0, MotionState.SLEEP, 0.007); add(60, 62.0, MotionState.UP, 0.007); add(90, 62.0, MotionState.SLEEP, 0.007)
        add(25, 66.0, MotionState.UP, 0.007); add(60, 100.0, MotionState.WAKE, 0.2)
        val evening = start + (60 + 216 + 600) * 60.0
        for ((edges, end) in listOf(false to 350.0, true to 375.0)) {
            val n = SleepAnalyzer.analyze(e, edges = edges)!!
            assertEquals(0.0, n.inBed.since(evening), 60.0); assertEquals(end, n.outOfBed.since(evening) / 60, 1.0)
            assertTrue(n.asleepMinutes > 300)
        }
    }

    private fun sleep(day: Int, hour: Int, hours: Double) = (start + day * 86400.0 + hour * 3600.0).let {
        SleepNight(it, it + hours * 3600, emptyList(), hours * 60, 1.0, 0.0, 0, emptyMap(), null, null, null) }

    /** LiveOnlySleepTests in Swift: with no movement data, the quiet evening before stays out of the night. */
    @Test fun heartRateAloneDoesNotJoinTheEvening() {
        val out = mutableListOf<Epoch>()
        fun add(hr: Double, amp: Double) { val base = 60000 / hr
            out += Epoch(start + out.size * 30.0, hr, List((30 * hr / 60).toInt()) { base + (if (it % 2 == 0) amp else -amp) / 2 }) }
        repeat(240) { add(if (it % 2 == 0) 80.0 else 84.0, 20.0) }
        for (cycle in 0 until 5) {
            repeat(if (cycle < 3) 100 else 0) { add(50.0, 40.0) }
            repeat(if (cycle < 3) 40 else 120) { add(56.0, 24.0) }
            repeat(if (cycle < 3) 40 else 60) { add(if (it % 2 == 0) 58.0 else 64.0, 12.0) }
        }
        repeat(60) { add(56.0, 24.0) }
        repeat(120) { add(if (it % 2 == 0) 85.0 else 90.0, 20.0) }
        val night = SleepAnalyzer.analyze(out)!!
        assertEquals(true, night.liveOnly); assertTrue(night.asleepMinutes / 60 in 6.5..8.8, "${night.asleepMinutes / 60} h")
    }

    @Test fun consistencyComparesTheDaysMinuteByMinute() {
        val early = sleep(1, 22, 4.0); val later = sleep(3, 0, 4.0)
        fun of(n: SleepNight, before: List<SleepNight>, naps: List<Nap> = emptyList()) = SleepScore(n, before, 8.0, naps).regularity
        assertEquals(57.87, of(later, listOf(early))!!, 0.05)
        assertEquals(66.99, of(later, listOf(early), listOf(Nap(start + 2 * 86400.0 + 22 * 3600.0, start + 2 * 86400.0 + 23 * 3600.0)))!!, 0.05)
        // Nearer days count more, a day with no sleep recorded is left out, and over 4 days ago is too old.
        assertEquals(100 * ((0.7 + 0.49 * 20 / 24) / (0.7 + 0.49)).pow(3), of(sleep(5, 0, 4.0), listOf(early, later))!!, 0.05)
        assertNull(of(sleep(9, 0, 4.0), listOf(early, later)))
        assertEquals(100.0, of(sleep(4, 0, 4.0), listOf(later))!!, 1e-9)
    }

    /** WHOOP mornings from known numbers, as WhoopTuningTests.recoveryDays. */
    private fun mornings(truth: WhoopTuning): List<WhoopDay> {
        val hrv = listOf(50, 55, 48, 60, 45, 52, 58, 41, 63, 49, 54, 47, 57, 44, 51).map { it.toDouble() }
        val rhr = listOf(62, 61, 64, 60, 66, 63, 61, 67, 59, 64, 62, 65, 60, 66, 63).map { it.toDouble() }
        val perf = listOf(70, 80, 60, 90, 50, 75, 85, 45, 95, 65, 78, 55, 88, 52, 72).map { it.toDouble() }
        val resp = listOf(15.0, 15.4, 14.8, 15.9, 14.6, 15.2, 15.6, 14.5, 16.0, 15.1, 14.9, 15.7, 15.3, 14.7, 15.5)
        fun z(v: List<Double>, i: Int, floor: Double) = v.subList(0, i).let { (v[i] - it.average()) / maxOf(Stats.sd(it)!!, floor) }
        return hrv.indices.map { i ->
            val y = if (i < 3) null else truth.recovery(z(hrv.map { ln(it) }, i, RecoveryScore.FLOOR_LN_RMSSD), z(rhr, i, RecoveryScore.FLOOR_RHR),
                perf[i], z(resp, i, RecoveryScore.FLOOR_BREATHING)).coerceIn(1.0, 99.0)
            WhoopDay(start + i * 86400.0, recovery = y, hrv = hrv[i], restingHR = rhr[i], sleepPerformance = perf[i], respiratoryRate = resp[i])
        }
    }

    /** Recovery leaves out what sleep consistency gave the sleep score. */
    @Test fun recoveryLeavesOutSleepConsistency() {
        assertEquals(80.0, WhoopTuning.forRecovery(80.0, 60.0), 0.001); assertEquals(76.2, WhoopTuning.forRecovery(80.0, 80.0), 0.001)
        val t = WhoopTuning.STANDARD
        assertEquals(WhoopTuning.forRecovery(t.sleepScore(90.0, 85.0, 90.0), 85.0), WhoopTuning.forRecovery(t.sleepScore(90.0, null, 90.0), null), 0.001)
        // An export with a consistency on every morning gives the weights as one without, once its part is out of the score.
        val days = mornings(WhoopTuning(recoveryMiddle = 0.8))
        val a = WhoopTuningFit.fit(days, emptyList(), emptyList())
        val b = WhoopTuningFit.fit(days.mapIndexed { i, d -> val r = 40.0 + 3 * i; d.copy(sleepConsistency = r, sleepPerformance = d.sleepPerformance!! + 0.19 * (r - 60)) }, emptyList(), emptyList())
        assertEquals(a.recoveryMiddle!!, b.recoveryMiddle!!, 1e-9); assertEquals(a.wSleep, b.wSleep, 1e-9)
    }

    @Test fun recoveryMovesTowardTheExport() {
        val level = WhoopTuningFit.fit(mornings(WhoopTuning(recoveryMiddle = 0.8)), emptyList(), emptyList())
        assertEquals(0.74, level.recoveryMiddle!!, 0.04); assertEquals(0.3, level.wHRV, 0.03)
        val c = WhoopTuningFit.fit(mornings(WhoopTuning(wHRV = 0.5, wSleep = 0.7, wBreathing = 0.1)), emptyList(), emptyList())
        assertEquals(12, c.recoveryPoints); assertTrue(c.wHRV > 0.3 && c.wSleep > 0.5 && c.recoveryErr[1] < c.recoveryErr[0], "$c")
        assertEquals(0, WhoopTuningFit.fit(mornings(WhoopTuning.STANDARD), emptyList(), emptyList()).recoveryPoints)
    }

    @Test fun caloriesCountHardMinutesAndRestPast24Hours() {
        val m = BurnModel.of(60.0, null, 30, false, 80.0, 180.0)
        assertEquals(0.0, m.activePerMin(98.0)); assertEquals(332.45, 30 * m.activePerMin(150.0), 0.1); assertEquals(1.0, BurnModel.effort(0.9))
        assertEquals(2098.0, EnergyBurn.of(emptyList(), 27 * 3600.0, m).restingKcal)
        val whoop = List(3) { WhoopWorkout(start + it * 86400.0, null, "Activity", 7.2, 215.0, 132.0, 160.0, 26.0, null) }
        assertEquals(0.943, BurnModel.of(55.0, null, 25, false, 75.0, 180.0).calibrated(whoop).scale, 0.002)
    }
}
