package com.wateen.core.band

// Whoop 5.0 / MG command framing ("Format 1"), ported from
// WateenCore/Band/WhoopFrame.swift. Protocol facts from the public NOOP /
// whoop-rs research (firmware 50.42.1.0), see research/whoop5-ble-protocol.md.
//
//   0     AA            start byte
//   1     01            format
//   2..3  u16           declared length = total length - 8
//   4..5  00 01         header (requests)
//   6..7  u16           CRC16-Modbus over bytes 0...5
//   8     23            packet type 35 = command
//   9     seq
//   10    command number
//   11... body, zero-padded so that (type..body) is a multiple of 4
//   end-4 u32           CRC32 (zlib) over byte 8 up to the CRC

object WhoopFrame {
    const val COMMAND_PACKET_TYPE = 35

    fun command(number: Int, sequence: Int, body: ByteArray): ByteArray {
        var inner = bytesOf(COMMAND_PACKET_TYPE, sequence and 0xFF, number and 0xFF) + body
        while (inner.size % 4 != 0) inner += 0.toByte()
        val declared = inner.size + 4
        var frame = bytesOf(0xAA, 0x01) + declared.le16() + bytesOf(0x00, 0x01)
        frame += crc16Modbus(frame).le16()
        frame += inner
        frame += crc32(inner).le32()
        return frame
    }

    /** CRC16-Modbus: reflected, poly 0xA001, init 0xFFFF. */
    fun crc16Modbus(bytes: ByteArray): Int {
        var crc = 0xFFFF
        for (b in bytes) {
            crc = crc xor (b.toInt() and 0xFF)
            repeat(8) { crc = if (crc and 1 != 0) (crc ushr 1) xor 0xA001 else crc ushr 1 }
        }
        return crc and 0xFFFF
    }

    /** Standard zlib CRC32 (poly 0xEDB88320). */
    fun crc32(bytes: ByteArray): Long {
        var crc = 0xFFFFFFFFL
        for (b in bytes) {
            crc = crc xor (b.toLong() and 0xFF)
            repeat(8) { crc = if (crc and 1L != 0L) (crc ushr 1) xor 0xEDB88320L else crc ushr 1 }
        }
        return crc.inv() and 0xFFFFFFFFL
    }
}

/** The commands the band test uses. Command numbers from BandAlarm.swift. */
sealed class BandCommand(val number: Int) {
    abstract val body: ByteArray

    /** Revision 1 gives the known 16-byte CLIENT_HELLO. */
    object Hello : BandCommand(145) { override val body = bytesOf(1) }
    object Battery : BandCommand(26) { override val body = bytesOf(0) }
    object StartHistory : BandCommand(22) { override val body = bytesOf(0) }
    /** Lets the band delete a history chunk. Guest mode never sends it. */
    class HistoryAck(val token: ByteArray) : BandCommand(23) { override val body = bytesOf(1) + token }

    fun frame(sequence: Int): ByteArray = WhoopFrame.command(number, sequence, body)
}
