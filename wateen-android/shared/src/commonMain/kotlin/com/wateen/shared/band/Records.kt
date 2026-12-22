package com.wateen.shared.band

import com.wateen.shared.time.Moment
import com.wateen.shared.time.roundedInt

// RecordCodec.swift and HistoryOffload.swift.

private class ByteSink {
    private var bytes = ByteArray(256)
    var size = 0; private set
    fun write(b: Int) { if (size == bytes.size) bytes = bytes.copyOf(size * 2); bytes[size++] = b.toByte() }
    fun write(b: ByteArray) = b.forEach { write(it.toInt()) }
    fun toByteArray(): ByteArray = bytes.copyOf(size)
}

/** About 20 bytes per second of data, append-only. Same layout as the iPhone's records.bin. */
object RecordCodec {
    fun encode(records: List<BandRecord>): ByteArray {
        val out = ByteSink()
        for (r in records) {
            val b = ByteSink()
            b.write(maxOf(0.0, r.time.t).toLong().coerceAtMost(0xFFFFFFFFL).le32())
            b.write((r.bpm ?: 0).coerceIn(0, 255))
            val rr = r.rr.take(8)
            b.write(rr.size)
            for (v in rr) b.write(v.roundedInt().coerceIn(0, 0xFFFF).le16())
            b.write((r.steps ?: 0xFFFF).coerceIn(0, 0xFFFF).le16())
            b.write(r.activity?.coerceIn(0, 255) ?: 0xFF)
            val t = r.skinTemp?.let { (it * 100).roundedInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()) } ?: Short.MIN_VALUE.toInt()
            b.write((t and 0xFFFF).le16())
            b.write(r.motion?.raw ?: 0xFF)
            b.write((r.accel?.toFloat() ?: Float.NaN).toRawBits().toLong().and(0xFFFFFFFFL).le32())
            val bytes = b.toByteArray()
            out.write(bytes.size)
            out.write(bytes)
        }
        return out.toByteArray()
    }

    fun decode(d: ByteArray): List<BandRecord> {
        val out = mutableListOf<BandRecord>()
        var i = 0
        while (i < d.size) {
            val n = d.u8(i); i += 1
            if (n < 16 || i + n > d.size) break
            val r = d.copyOfRange(i, i + n); i += n
            val rrCount = r.u8(5)
            if (6 + rrCount * 2 + 10 > n) continue
            val rr = (0 until rrCount).map { r.u16(6 + 2 * it).toDouble() }
            var o = 6 + rrCount * 2
            val steps = r.u16(o); o += 2
            val activity = r.u8(o); o += 1
            val temp = r.u16(o).toShort().toInt(); o += 2
            val motion = r.u8(o); o += 1
            val accel = Float.fromBits(r.u32(o).toInt())
            out += BandRecord(
                time = Moment(r.u32(0).toDouble()),
                bpm = if (r.u8(4) == 0) null else r.u8(4), rr = rr,
                steps = if (steps == 0xFFFF) null else steps,
                activity = if (activity == 0xFF) null else activity,
                skinTemp = if (temp == Short.MIN_VALUE.toInt()) null else temp / 100.0,
                motion = if (motion == 0xFF) null else MotionState.of(motion),
                accel = if (accel.isNaN()) null else accel.toDouble(),
            )
        }
        return out
    }

    /** One record per second; a history record (has motion) beats a live one. */
    fun merge(records: List<BandRecord>): List<BandRecord> {
        val best = HashMap<Long, BandRecord>()
        for (r in records) {
            val k = maxOf(0.0, r.time.t).toLong()
            val e = best[k]
            if (e != null && e.motion != null && r.motion == null) continue
            best[k] = r
        }
        return best.values.sortedBy { it.time.t }
    }
}

class HistoryChunk(val records: List<BandRecord>, val rawFrames: List<ByteArray>, val token: ByteArray)

/** Save-then-ack history offload. The ack is only released after the chunk is saved. */
class HistoryOffload {
    sealed class Event {
        class Persist(val chunk: HistoryChunk) : Event()
        class Finished(val totalRecords: Int) : Event()
    }

    private var records = mutableListOf<BandRecord>()
    private var raw = mutableListOf<ByteArray>()
    private val seen = HashSet<Double>()
    private var awaitingSave: ByteArray? = null
    var totalRecords = 0; private set
    var unknownLayouts = 0; private set
    var lastFrameAt: Moment? = null; private set

    fun handle(p: WhoopPacket, now: Moment = Moment.now()): Event? {
        lastFrameAt = now
        if (p.kind == WhoopPacket.Kind.HISTORY) {
            raw += p.raw
            val r = HistoryDecoder.record(p)
            if (r != null) { if (seen.add(r.time.t)) records += r } else unknownLayouts += 1
            return null
        }
        val meta = HistoryMeta.from(p) ?: return null
        raw += p.raw
        return when (meta) {
            is HistoryMeta.End -> {
                val chunk = HistoryChunk(records, raw, meta.token)
                totalRecords += records.size
                records = mutableListOf(); raw = mutableListOf()
                awaitingSave = meta.token
                Event.Persist(chunk)
            }
            HistoryMeta.Complete -> Event.Finished(totalRecords)
            else -> null
        }
    }

    fun saved(token: ByteArray): BandCommand? {
        val a = awaitingSave ?: return null
        if (!a.contentEquals(token)) return null
        awaitingSave = null
        return BandCommand.HistoryAck(token)
    }

    fun isIdle(now: Moment, limit: Double = 60.0): Boolean {
        val last = lastFrameAt ?: return false
        return now.since(last) > limit
    }
}

