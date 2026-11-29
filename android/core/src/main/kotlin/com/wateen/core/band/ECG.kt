package com.wateen.core.band

// Whoop MG ECG (records R16 raw and R17 filtered), ported from WateenCore/Band/ECG.swift.
//
// Source: NOOP docs/PROTOCOL_ECG.md (firmware 50.42.1.0), cross-checked with
// OpenStrap. Wateen has NOT seen these on a real MG. What is documented:
//   - Commands 123 wrist, 124 start/stop, 125/127 save raw/filtered to
//     history, 126/139 send raw/filtered live. All take revision 1 + one byte.
//   - Records arrive as type 43 (live) or 47 (history), layout byte 9 = 16 raw
//     or 17 filtered.
//   - R17: count u16 at 32 (max 100), i16 samples at 34.
//   - R16: exactly 1,584 bytes, count u16 at 32 (max 500), 3-byte slots at 34.
// Sample rate and volts per count are not known, so Wateen shows the raw
// trace only and never labels a rhythm. Wateen is not a medical device.

enum class ECGWrist(val raw: Int) { RIGHT(1), LEFT(2) }

enum class ECGOutput(val command: Int) { SAVE_RAW(125), LIVE_RAW(126), SAVE_FILTERED(127), LIVE_FILTERED(139) }

class ECGWristCommand(val wrist: ECGWrist) : BandCommand(123) { override val body get() = bytesOf(1, wrist.raw) }
/** 2 starts, 1 stops. */
class ECGGenerationCommand(val on: Boolean) : BandCommand(124) { override val body get() = bytesOf(1, if (on) 2 else 1) }
class ECGOutputCommand(val output: ECGOutput, val on: Boolean) : BandCommand(output.command) { override val body get() = bytesOf(1, if (on) 1 else 0) }

class ECGStatus(val quality: Int, val stateBits: Int, val progress: Int, val hrValue: Int) {
    /** Bit 3: a finger is on the clasp. */
    val present: Boolean get() = stateBits and 0x08 != 0
}

class ECGRecord private constructor(val filtered: Boolean, val live: Boolean, val status: ECGStatus, val samples: IntArray) {
    companion object {
        const val FILTERED_CAPACITY = 100
        const val RAW_CAPACITY = 500
        const val RAW_LENGTH = 1584

        /** Null for anything that isn't an in-bounds R16/R17 frame. */
        fun from(p: WhoopPacket): ECGRecord? {
            if (p.type != 43 && p.type != 47) return null
            val kind = p.seq
            if (kind != 16 && kind != 17) return null
            val r = p.raw
            if (r.size < 38) return null
            val count = r.u16(32)
            val status = ECGStatus(r.u8(21), r.u8(22), r.u8(25), r.u8(27))
            return if (kind == 17) {
                if (count > FILTERED_CAPACITY || r.size < 34 + 2 * count + 4) return null
                ECGRecord(true, p.type == 43, status, IntArray(count) { r.u16(34 + 2 * it).toShort().toInt() })
            } else {
                if (count > RAW_CAPACITY || r.size < RAW_LENGTH) return null
                ECGRecord(false, p.type == 43, status, IntArray(count) { decode18(r.u8(34 + 3 * it), r.u8(35 + 3 * it), r.u8(36 + 3 * it)) })
            }
        }

        /** raw18 = (b0 & 3) << 16 | b1 << 8 | b2, two's complement over 18 bits. */
        fun decode18(b0: Int, b1: Int, b2: Int): Int {
            var v = (b0 and 0x03) shl 16 or (b1 shl 8) or b2
            if (v >= 131_072) v -= 262_144
            return v
        }
    }
}

/**
 * The documented order for one reading, and the cleanup. Only the live
 * filtered trace is turned on: nothing is written into the band's history,
 * so the Whoop app's data stays exactly as it was.
 */
object ECGSessionPlan {
    val outputs = listOf(ECGOutput.LIVE_FILTERED)
    fun start(wrist: ECGWrist): List<BandCommand> = listOf(ECGWristCommand(wrist)) + outputs.map { ECGOutputCommand(it, true) } + ECGGenerationCommand(true)
    fun stop(): List<BandCommand> = listOf<BandCommand>(ECGGenerationCommand(false)) + outputs.map { ECGOutputCommand(it, false) }
}

sealed class ECGOutcome {
    object NotMG : ECGOutcome()
    object NotReady : ECGOutcome()
    object WristRefused : ECGOutcome()
    object StartRefused : ECGOutcome()
    object AcknowledgedNoData : ECGOutcome()
    data class Receiving(val records: Int) : ECGOutcome()
    data class Stopped(val records: Int) : ECGOutcome()
}
