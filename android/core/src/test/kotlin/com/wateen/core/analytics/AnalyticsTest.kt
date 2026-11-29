package com.wateen.core.analytics

import com.wateen.core.band.BandCommand
import com.wateen.core.band.BandRecord
import com.wateen.core.band.ConsoleDecoder
import com.wateen.core.band.FirmwareVersion
import com.wateen.core.band.FrameAssembler
import com.wateen.core.band.HeartRateDecoder
import com.wateen.core.band.HistoryDecoder
import com.wateen.core.band.HistoryOffload
import com.wateen.core.band.LockDetector
import com.wateen.core.band.MotionState
import com.wateen.core.band.RecordCodec
import com.wateen.core.band.WhoopFrame
import com.wateen.core.time.Date
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// BandAnalyticsTests.swift, ported test for test.

private fun le16(v: Int) = byteArrayOf((v and 0xFF).toByte(), ((v shr 8) and 0xFF).toByte())
private fun le32(v: Long) = ByteArray(4) { ((v ushr (8 * it)) and 0xFF).toByte() }

fun testFrame(type: Int, seq: Int, payload: ByteArray): ByteArray {
    var inner = byteArrayOf(type.toByte(), seq.toByte()) + payload
    while (inner.size % 4 != 0) inner += 0
    var f = byteArrayOf(0xAA.toByte(), 0x01) + le16(inner.size + 4) + byteArrayOf(0x00, 0x01)
    f += le16(WhoopFrame.crc16Modbus(f))
    f += inner
    f += le32(WhoopFrame.crc32(inner))
    return f
}

private fun put(p: ByteArray, at: Int, bytes: ByteArray) { bytes.forEachIndexed { i, b -> p[at - 10 + i] = b } }

fun r18(unix: Long, hr: Int, rr: List<Int> = emptyList(), tempCenti: Int = 3350, motion: Int = 2): ByteArray {
    val p = ByteArray(120)
    put(p, 15, le32(unix))
    put(p, 22, byteArrayOf(hr.toByte(), rr.size.toByte()))
    rr.forEachIndexed { i, v -> put(p, 24 + 2 * i, le16(v)) }
    put(p, 73, le16(tempCenti))
    put(p, 81, byteArrayOf((motion shl 4).toByte()))
    return testFrame(47, 18, p)
}

fun syntheticDay(start: Date, deepHR: Double = 50.0, hrvAmp: Double = 40.0): List<Epoch> {
    val out = mutableListOf<Epoch>()
    var t = start
    fun add(hr: Double, amp: Double, motion: MotionState, move: Double) {
        val base = 60000 / hr
        val n = (30 * hr / 60).toInt()
        val rr = (0 until n).map { base + (if (it % 2 == 0) amp else -amp) / 2 }
        out += Epoch(t, hr, rr, move, if (motion == MotionState.WAKE) 3 else 0, 33.4, motion)
        t = t.addingTimeInterval(30.0)
    }
    for (i in 0 until 240) add(if (i % 2 == 0) 80.0 else 84.0, 20.0, MotionState.WAKE, 0.2)
    for (cycle in 0 until 5) {
        val deep = if (cycle < 3) 100 else 0
        repeat(deep) { add(deepHR, hrvAmp, MotionState.SLEEP, 0.004) }
        repeat(if (cycle < 3) 40 else 120) { add(deepHR + 6, hrvAmp * 0.6, MotionState.SLEEP, 0.006) }
        for (i in 0 until (if (cycle < 3) 40 else 60)) add(if (i % 2 == 0) deepHR + 8 else deepHR + 14, hrvAmp * 0.3, MotionState.SLEEP, 0.006)
    }
    repeat(60) { add(deepHR + 6, hrvAmp * 0.6, MotionState.SLEEP, 0.006) }
    for (i in 0 until 120) add(if (i % 2 == 0) 85.0 else 90.0, 20.0, MotionState.WAKE, 0.25)
    return out
}

class PacketTest {
    @Test fun assemblerResyncsAndSplits() {
        val f = WhoopFrame.command(145, 1, byteArrayOf(1))
        val a = FrameAssembler()
        assertTrue(a.feed(byteArrayOf(0x00, 0x13) + f.copyOfRange(0, 5)).isEmpty())
        val out = a.feed(f.copyOfRange(5, f.size))
        assertEquals(1, out.size)
        assertTrue(out[0].raw.contentEquals(f))
        assertEquals(2, a.droppedBytes)
    }

    @Test fun historyRecord() {
        val rec = HistoryDecoder.record(FrameAssembler().feed(r18(1_800_000_000, 55, listOf(1100)))[0])!!
        assertEquals(55, rec.bpm)
        assertEquals(1, rec.rr.size)
        assertEquals(MotionState.SLEEP, rec.motion)
        assertEquals(33.5, rec.skinTemp!!, 0.001)
    }

    @Test fun standardHeartRate() {
        val b = HeartRateDecoder.standard(byteArrayOf(0x10, 60, 0x00, 0x04), 0)!!
        assertEquals(60, b.bpm)
        assertEquals(listOf(1000.0), b.rrMs)
        assertEquals(300, HeartRateDecoder.standard(byteArrayOf(0x01, 0x2C, 0x01), 0)!!.bpm)
    }

    @Test fun offloadAcksOnlyAfterSave() {
        val off = HistoryOffload()
        val token = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val end = ByteArray(24); end[0] = 2
        put(end, 21, token)
        val frames = r18(1_800_000_000, 55) + r18(1_800_000_000, 55) + r18(1_800_000_001, 56) + testFrame(49, 0, end)
        var chunk: com.wateen.core.band.HistoryChunk? = null
        for (p in FrameAssembler().feed(frames)) { val e = off.handle(p); if (e is HistoryOffload.Event.Persist) chunk = e.chunk }
        assertEquals(2, chunk?.records?.size)
        assertTrue(chunk!!.token.contentEquals(token))
        assertNull(off.saved(ByteArray(8) { 9 }))
        assertTrue(off.saved(token) is BandCommand.HistoryAck)
        assertNull(off.saved(token))
    }

    @Test fun lockDetector() {
        val d = LockDetector()
        val t0 = Date(1_800_000_000.0)
        d.historyRequested(t0)
        assertEquals(LockDetector.State.Unknown, d.evaluate(t0.addingTimeInterval(10.0), FirmwareVersion.parse("50.43.1.0")))
        assertTrue(d.evaluate(t0.addingTimeInterval(50.0), FirmwareVersion.parse("50.43.1.0")) is LockDetector.State.Locked)
        d.sawHistoryData()
        assertEquals(LockDetector.State.Unlocked, d.evaluate(t0.addingTimeInterval(60.0), null))
    }

    @Test fun firmwareAndRedaction() {
        assertTrue(FirmwareVersion.parse("50.43.0.1")!!.mayNeedToken)
        assertFalse(FirmwareVersion.parse("50.42.1.0")!!.mayNeedToken)
        assertEquals("serial [redacted] ok", ConsoleDecoder.redact("serial 4A7F2C9B10D3E8F6A1 ok"))
    }
}

class AnalyticsTest {
    private val start = Date(1_800_000_000.0)

    @Test fun rmssd() {
        val rr = (0 until 40).map { if (it % 2 == 0) 1000.0 else 1040.0 }
        assertEquals(40.0, HRV.rmssd(rr)!!, 0.001)
        assertEquals(40.0, HRV.rmssd(rr + 3000.0)!!, 0.001)
        assertNull(HRV.rmssd(listOf(1000.0, 1010.0)))
    }

    @Test fun epochsFromRecords() {
        val recs = (0 until 60).map { BandRecord(start.addingTimeInterval(it.toDouble()), 60, listOf(1000.0), steps = it / 10) }
        val e = Epoch.build(recs)
        assertEquals(2, e.size)
        assertEquals(60.0, e[0].bpm)
        assertEquals(30, e[0].rr.size)
        assertEquals(5, e[0].steps + e[1].steps)
    }

    @Test fun sleepNight() {
        val night = SleepAnalyzer.analyze(syntheticDay(start))!!
        val hours = night.asleepMinutes / 60
        assertTrue(hours > 7.5 && hours < 8.6)
        assertEquals(7200.0, night.inBed.timeIntervalSince(start), 120.0)
        assertTrue((night.minutes[SleepStage.DEEP] ?: 0.0) > 100)
        assertTrue((night.minutes[SleepStage.REM] ?: 0.0) > 30)
        assertEquals(50.0, night.restingHR!!, 1.0)
        assertNotNull(night.rmssd)
        assertTrue(night.efficiency > 0.9)
    }

    @Test fun noSleepWhenAwake() {
        val day = (0 until 1000).map { Epoch(start.addingTimeInterval(it * 30.0), 90.0, emptyList(), 0.3, 4, null, MotionState.WAKE) }
        assertNull(SleepAnalyzer.analyze(day))
    }

    @Test fun recoveryFollowsBaseline() {
        val history = (0 until 5).mapNotNull { i ->
            SleepAnalyzer.analyze(syntheticDay(start.addingTimeInterval(i * 86400.0), 50.0 + i % 3, 40.0 + (i % 2) * 6))
        }
        assertEquals(5, history.size)
        val baseline = Baseline(history)
        assertTrue(baseline.isReady)
        assertFalse(Baseline(history.take(2)).isReady)
        val good = SleepAnalyzer.analyze(syntheticDay(start, 47.0, 60.0))!!
        val bad = SleepAnalyzer.analyze(syntheticDay(start, 58.0, 22.0))!!
        val g = RecoveryScore.of(good, baseline, 8.0)!!
        val b = RecoveryScore.of(bad, baseline, 8.0)!!
        assertTrue(g.score > b.score)
        assertEquals(RecoveryScore.Level.HIGH, g.level)
        assertEquals(RecoveryScore.Level.LOW, b.level)
        assertNull(RecoveryScore.of(good, Baseline(emptyList()), 8.0))
    }

    @Test fun strain() {
        val rest = (0 until 120).map { Epoch(start.addingTimeInterval(it * 30.0), 56.0, emptyList(), 0.0, 0, null, MotionState.STILL) }
        assertTrue(StrainScore(rest, 55.0, 30, false).strain < 0.5)
        val run = (0 until 120).map { Epoch(start.addingTimeInterval(it * 30.0), 160.0, emptyList(), 0.5, 5, null, MotionState.WAKE) }
        val s = StrainScore(run, 55.0, 30, false)
        assertTrue(s.strain > 6 && s.strain < 12)
        assertEquals(60.0, s.zoneMinutes[3], 0.01)
    }

    @Test fun sleepNeed() {
        assertEquals(8.0, SleepNeed.hours(8.0, null, emptyList()))
        assertTrue(SleepNeed.hours(8.0, 18.0, emptyList()) > 8)
    }

    @Test fun recordRoundTripAndMerge() {
        val t = Date(1_800_000_000.0)
        val a = BandRecord(t, 55, listOf(1090.0, 1102.0), 12, 0, 33.42, MotionState.SLEEP, 0.004)
        val b = BandRecord(t.addingTimeInterval(1.0), null)
        val back = RecordCodec.decode(RecordCodec.encode(listOf(a, b)))
        assertEquals(2, back.size)
        assertEquals(55, back[0].bpm)
        assertEquals(listOf(1090.0, 1102.0), back[0].rr)
        assertEquals(12, back[0].steps)
        assertEquals(MotionState.SLEEP, back[0].motion)
        assertEquals(33.42, back[0].skinTemp!!, 0.001)
        assertEquals(0.004, back[0].accel!!, 0.0001)
        assertNull(back[1].bpm); assertNull(back[1].steps); assertNull(back[1].motion)
        assertEquals(55, RecordCodec.merge(listOf(a, BandRecord(t, 57))).first().bpm)
    }

    @Test fun bakeoffRunsEveryVersionOnASyntheticWeek() {
        val nights = (0 until 6).map { i ->
            val s = start.addingTimeInterval(i * 86400.0)
            com.wateen.core.bakeoff.BakeoffNight(s.addingTimeInterval(86400.0), syntheticDay(s, 50.0 + i % 3, 40.0 + (i % 2) * 6), emptyList())
        }
        val boards = com.wateen.core.bakeoff.Bakeoff.run(nights, emptyMap(), com.wateen.core.bakeoff.BakeoffProfile(30, false, 75.0, 175.0), 8.0)
        val hrv = boards.first { it.metric == com.wateen.core.bakeoff.BakeoffMetric.HRV }
        assertTrue(hrv.nights.isNotEmpty())
        assertTrue(hrv.nights.first().values.size > 50)
    }
}
