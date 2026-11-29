package com.wateen.core.band

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Same expectations as the Swift WateenCore tests, so both apps agree. */
class BandProtocolTest {
    /** The fixed CLIENT_HELLO used by NOOP / whoop-rs / OpenStrap. */
    @Test fun framingMatchesClientHello() {
        val f = BandCommand.Hello.frame(1)
        assertContentEquals(bytesOf(0xAA, 0x01, 0x08, 0x00, 0x00, 0x01, 0xE6, 0x71, 0x23, 0x01, 0x91, 0x01, 0x36, 0x3E, 0x5C, 0x8D), f)
    }

    @Test fun assemblerReassemblesSplitFramesAndSkipsJunk() {
        val a = WhoopFrame.command(26, 7, bytesOf(0))
        val b = WhoopFrame.command(22, 8, bytesOf(0))
        val stream = bytesOf(0x01, 0x02) + a + b
        val asm = FrameAssembler()
        val first = asm.feed(stream.copyOfRange(0, 9))
        val rest = asm.feed(stream.copyOfRange(9, stream.size))
        val all = first + rest
        assertEquals(2, all.size)
        assertEquals(26, all[0].byte10)
        assertEquals(22, all[1].byte10)
        assertEquals(2, asm.droppedBytes)
    }

    @Test fun assemblerRejectsBadCrc() {
        val f = WhoopFrame.command(26, 7, bytesOf(0)).also { it[it.size - 1] = (it[it.size - 1] + 1).toByte() }
        val asm = FrameAssembler()
        assertTrue(asm.feed(f).isEmpty())
        assertEquals(1, asm.badFrames)
    }

    @Test fun standardHeartRateWithRR() {
        // flags: u8 HR + RR present; 62 bpm; RR 1024 ticks = 1000 ms
        val beat = HeartRateDecoder.standard(bytesOf(0x10, 62, 0x00, 0x04), 100)
        assertNotNull(beat)
        assertEquals(62, beat.bpm)
        assertEquals(listOf(1000.0), beat.rrMs)
    }

    @Test fun variantVotes() {
        val mg = BandVariantDetector().apply { modelNumber("MG"); serialNumber("5AM123") }
        assertEquals(BandVariant.MG, mg.variant)
        val five = BandVariantDetector().apply { serialNumber("5AG999"); hardwareRevision("xx-WG50-yy") }
        assertEquals(BandVariant.WHOOP5, five.variant)
        val conflict = BandVariantDetector().apply { modelNumber("MG"); hardwareRevision("WG50") }
        assertEquals(BandVariant.UNKNOWN, conflict.variant)
        assertEquals(BandVariant.UNKNOWN, BandVariantDetector().variant)
    }

    @Test fun helloOpticalDiscriminator() {
        fun body(optical: Int) = ByteArray(100).also { it[0] = 1; it[87] = optical.toByte() }
        assertEquals(BandVariant.MG, BandVariantDetector().apply { helloInfo(HelloInfo(body(0))) }.variant)
        assertEquals(BandVariant.WHOOP5, BandVariantDetector().apply { helloInfo(HelloInfo(body(82))) }.variant)
        assertEquals(BandVariant.UNKNOWN, BandVariantDetector().apply { helloInfo(HelloInfo(body(40))) }.variant)
    }

    @Test fun firmwareLock() {
        assertTrue(FirmwareVersion.parse("50.43.1.0")!!.mayNeedToken)
        assertTrue(!FirmwareVersion.parse("50.42.1.0")!!.mayNeedToken)
        assertNull(FirmwareVersion.parse("x"))
    }

    @Test fun consoleRedactsLongRuns() {
        assertEquals("serial [redacted] ok", ConsoleDecoder.redact("serial 5AM0123456789ABCDEF ok"))
    }
}
