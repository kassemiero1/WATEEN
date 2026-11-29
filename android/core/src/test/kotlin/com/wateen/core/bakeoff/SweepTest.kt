package com.wateen.core.bakeoff

import com.wateen.core.analytics.Stats
import com.wateen.core.time.Date
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** SweepTests.swift, plus checks that the batch is the iPhone's size. */
class SweepTest {
    @Test fun bigBatchHasUniqueIDs() {
        val lists = listOf(HRVMethods.all, RHRMethods.all, SleepMethods.all, RecoveryMethods.all, StrainMethods.all,
            RespMethods.all, TempMethods.all, CalorieMethods.all).map { l -> l.map { it.info.id } }
        for (ids in lists) {
            assertEquals(ids.size, ids.toSet().size, "duplicate id in ${ids.first()}")
            assertTrue(ids.none { it.endsWith(Calibration.suffix) })
        }
        // Same counts as the Swift batch, method by method.
        assertEquals(listOf(93, 19, 23, 83, 29, 8, 6, 12), lists.map { it.size })
        assertTrue(lists.sumOf { it.size } > 250)
    }

    @Test fun calibrationFitsLine() {
        val x = listOf(40.0, 50.0, 60.0, 70.0, 80.0)
        val f = Calibration.fit(x, x.map { 5 + 1.2 * it })!!
        assertEquals(5.0, f.first, 0.001)
        assertEquals(1.2, f.second, 0.001)
    }

    @Test fun holdoutAndSimplerWinner() {
        val start = Date(1_800_000_000.0)
        val rows = (0 until 20).map { i ->
            val ref = 50.0 + i % 5
            NightValues(start.addingTimeInterval(i * 86_400.0), reference = ref, values = mapOf("hrv.wateen.1" to ref + 2, "hrv.sweep.x" to ref + 1.9))
        }
        val test = Holdout.testDays(rows)
        assertEquals(5, test.size)
        fun score(id: String): VersionScore {
            val d = rows.filter { it.day.t !in test }.map { it.values[id]!! - it.reference!! }
            return VersionScore(MethodInfo(id, id, "1", ""), d.size, Stats.mean(d.map { abs(it) }), Stats.mean(d), null, 0.2, 5)
        }
        val board = MetricBoard(BakeoffMetric.HRV, listOf(score("hrv.sweep.x"), score("hrv.wateen.1")), rows)
        assertEquals("hrv.wateen.1", board.winner?.info?.id)
    }

    @Test fun scoresExportHasHeaderAndRows() {
        val rows = listOf(NightValues(Date(1_800_000_000.0), reference = 55.0, values = mapOf("hrv.wateen.1" to 57.0)))
        val v = VersionScore(MethodInfo("hrv.wateen.1", "Wateen, v1", "1", ""), 1, 2.0, 2.0, null)
        val csv = ScoresExport.csv(listOf(MetricBoard(BakeoffMetric.HRV, listOf(v), rows)), mapOf(BakeoffMetric.HRV to "hrv.wateen.1"),
            java.time.ZoneId.of("Asia/Riyadh"))
        val lines = csv.trimEnd('\n').split("\n")
        assertEquals(3, lines.size)
        assertTrue(lines[1].startsWith("version,hrv,"))
        assertTrue(lines[1].contains("\"Wateen, v1\""))
        assertTrue(lines[2].startsWith("night,hrv,"))
        assertTrue(lines[2].contains(",57,55,"))
    }

    @Test fun blendAveragesTopThree() {
        val start = Date(1_800_000_000.0)
        val rows = (0 until 6).map { i -> NightValues(start.addingTimeInterval(i * 86_400.0), reference = 50.0,
            values = mapOf("a" to 52.0, "b" to 48.0, "c" to 51.0, "d" to 60.0)) }
        fun v(id: String, miss: Double) = VersionScore(MethodInfo(id, id, "1", ""), 6, miss, null, null)
        val b = Blend.make(BakeoffMetric.HRV, listOf(v("a", 2.0), v("b", 2.0), v("c", 1.0), v("d", 10.0)), rows)!!
        assertEquals(setOf("a", "b", "c"), b.second.toSet())
        assertEquals(50.333, b.third.first().values[Blend.id(BakeoffMetric.HRV)]!!, 0.01)
        val choice = BakeoffChoice(ids = mapOf(BakeoffMetric.HRV to Blend.id(BakeoffMetric.HRV)), blend = mapOf(BakeoffMetric.HRV to listOf("hrv.wateen.1", "hrv.noop.1")))
        assertEquals(2, choice.methods(BakeoffMetric.HRV, HRVMethods.all)?.size)
    }

    @Test fun erfMatchesLibm() {
        val expected = mapOf(
            0.01 to 0.011283415555849616,
            0.1 to 0.1124629160182849,
            0.3 to 0.3286267594591274,
            0.5 to 0.5204998778130465,
            0.8 to 0.7421009647076605,
            0.84 to 0.7651427114549946,
            0.9 to 0.7969082124228322,
            1.0 to 0.8427007929497149,
            1.2 to 0.9103139782296353,
            1.24 to 0.9205051842990297,
            1.5 to 0.9661051464753108,
            2.0 to 0.9953222650189527,
            2.5 to 0.999593047982555,
            2.85 to 0.9999443437200386,
            2.9 to 0.9999589021219005,
            3.0 to 0.9999779095030014,
            3.5 to 0.9999992569016276,
            4.0 to 0.9999999845827421,
            5.0 to 0.9999999999984626,
            5.9 to 0.9999999999999999,
            6.5 to 1.0,
            -0.7 to -0.6778011938374184,
            -1.1 to -0.8802050695740817,
            -2.2 to -0.9981371537020182,
            -3.3 to -0.9999969422902035,
            1e-09 to 1.1283791670955127e-09
        )
        for ((x, y) in expected) assertEquals(y, Erf.erf(x), 2e-16 * maxOf(1.0, abs(y)), "erf($x)")
    }
}
