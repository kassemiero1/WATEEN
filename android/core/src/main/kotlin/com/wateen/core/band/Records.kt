package com.wateen.core.band

import com.wateen.core.analytics.Epoch
import com.wateen.core.analytics.SleepAnalyzer
import com.wateen.core.analytics.SleepNight
import com.wateen.core.time.Date
import com.wateen.core.time.swiftRounded
import java.io.ByteArrayOutputStream

// RecordCodec.swift, HistoryOffload.swift and Replay.swift.

/** About 20 bytes per second of data, append-only. Same layout as the iPhone's records.bin. */
object RecordCodec {
    fun encode(records: List<BandRecord>): ByteArray {
        val out = ByteArrayOutputStream()
        for (r in records) {
            val b = ByteArrayOutputStream()
            b.write(maxOf(0.0, r.time.t).toLong().coerceAtMost(0xFFFFFFFFL).le32())
            b.write((r.bpm ?: 0).coerceIn(0, 255))
            val rr = r.rr.take(8)
            b.write(rr.size)
            for (v in rr) b.write(v.swiftRounded().toInt().coerceIn(0, 0xFFFF).le16())
            b.write((r.steps ?: 0xFFFF).coerceIn(0, 0xFFFF).le16())
            b.write(r.activity?.coerceIn(0, 255) ?: 0xFF)
            val t = r.skinTemp?.let { (it * 100).swiftRounded().toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()) } ?: Short.MIN_VALUE.toInt()
            b.write((t and 0xFFFF).le16())
            b.write(r.motion?.raw ?: 0xFF)
            b.write(java.lang.Float.floatToRawIntBits(r.accel?.toFloat() ?: Float.NaN).toLong().and(0xFFFFFFFFL).le32())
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
            val accel = java.lang.Float.intBitsToFloat(r.u32(o).toInt())
            out += BandRecord(
                time = Date(r.u32(0).toDouble()),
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
    var lastFrameAt: Date? = null; private set

    fun handle(p: WhoopPacket, now: Date = Date.now()): Event? {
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

    fun isIdle(now: Date, limit: Double = 60.0): Boolean {
        val last = lastFrameAt ?: return false
        return now.timeIntervalSince(last) > limit
    }
}

class RawLogEntry(val time: Date, val channel: Int, val bytes: ByteArray)

object RawLog {
    const val standardHR = 0x37

    fun encode(entries: List<RawLogEntry>): ByteArray {
        val d = ByteArrayOutputStream()
        for (e in entries) {
            val ms = (e.time.t * 1000).toLong()
            for (k in 0 until 8) d.write(((ms ushr (8 * k)) and 0xFF).toInt())
            d.write(e.channel)
            d.write(e.bytes.size.coerceAtMost(0xFFFF).le16())
            d.write(e.bytes)
        }
        return d.toByteArray()
    }

    fun decode(b: ByteArray): List<RawLogEntry> {
        val out = mutableListOf<RawLogEntry>()
        var i = 0
        while (i + 11 <= b.size) {
            var ms = 0L
            for (k in 0 until 8) ms = ms or (b.u8(i + k).toLong() shl (8 * k))
            val ch = b.u8(i + 8)
            val n = b.u8(i + 9) or (b.u8(i + 10) shl 8)
            if (i + 11 + n > b.size) break
            out += RawLogEntry(Date(ms / 1000.0), ch, b.copyOfRange(i + 11, i + 11 + n))
            i += 11 + n
        }
        return out
    }

    fun decodeHex(text: String, start: Date = Date(0.0)): List<RawLogEntry> {
        val out = mutableListOf<RawLogEntry>()
        val lines = text.split('\n', '\r').filter { it.isNotEmpty() }
        lines.forEachIndexed { n, line ->
            val cleaned = line.replace("0x", "")
            val runs = cleaned.split(Regex("[^0-9A-Fa-f :]+")).filter { it.isNotEmpty() }
            val last = runs.map { r -> r.filter { it.isLetterOrDigit() && it.lowercaseChar() in "0123456789abcdef" } }
                .filter { it.length >= 8 && it.length % 2 == 0 }.lastOrNull() ?: return@forEachIndexed
            val bytes = last.chunked(2).mapNotNull { it.toIntOrNull(16)?.toByte() }.toByteArray()
            out += RawLogEntry(start.addingTimeInterval(n.toDouble()), 5, bytes)
        }
        return out
    }

    fun read(data: ByteArray): List<RawLogEntry> {
        val isText = data.isNotEmpty() && data.all { val v = it.toInt() and 0xFF; (v in 0x20 until 0x7F) || v == 0x0A || v == 0x0D || v == 0x09 }
        return if (isText) decodeHex(String(data, Charsets.UTF_8)) else decode(data)
    }
}

class ReplayResult {
    var entries = 0
    var frames = 0
    val framesByType = sortedMapOf<Int, Int>()
    var badFrames = 0
    var droppedBytes = 0
    val unknownLayouts = sortedMapOf<Int, Int>()
    var historyStarts = 0
    var historyEnds = 0
    var records = mutableListOf<BandRecord>()
    var beats = 0
    var epochs: List<Epoch> = emptyList()
    var night: SleepNight? = null
    var first: Date? = null
    var last: Date? = null

    val summary: List<String> get() {
        val out = mutableListOf("$entries log entries, $frames valid frames, $badFrames failed CRC, $droppedBytes stray bytes")
        if (framesByType.isNotEmpty()) out += "Frame types: " + framesByType.entries.joinToString(", ") { "${it.key}×${it.value}" }
        if (unknownLayouts.isNotEmpty()) out += "Unknown history layouts: " + unknownLayouts.entries.joinToString(", ") { "R${it.key}×${it.value}" }
        out += "${records.size} history seconds, $beats live beats, ${epochs.size} epochs"
        if (historyStarts + historyEnds > 0) out += "History batches: $historyStarts started, $historyEnds ended"
        night?.let { n ->
            out += String.format(java.util.Locale.US, "Sleep found: %.1f h asleep, efficiency %.0f %%", n.asleepMinutes / 60, n.efficiency * 100)
            n.qualityNote?.let { out += it }
        }
        return out
    }
}

object Replay {
    fun run(entries: List<RawLogEntry>): ReplayResult {
        val r = ReplayResult()
        r.entries = entries.size
        val assemblers = HashMap<Int, FrameAssembler>()
        val beats = mutableListOf<BandRecord>()
        for (e in entries) {
            if (r.first == null || e.time < r.first!!) r.first = e.time
            if (r.last == null || e.time > r.last!!) r.last = e.time
            if (e.channel == RawLog.standardHR) {
                HeartRateDecoder.standard(e.bytes, e.time.t.toLong())?.let {
                    beats += BandRecord(Date(it.timeUnix.toDouble()), it.bpm, it.rrMs); r.beats += 1
                }
                continue
            }
            val a = assemblers.getOrPut(e.channel) { FrameAssembler() }
            for (p in a.feed(e.bytes)) {
                r.frames += 1
                r.framesByType[p.type] = (r.framesByType[p.type] ?: 0) + 1
                when (p.kind) {
                    WhoopPacket.Kind.HISTORY -> {
                        val rec = HistoryDecoder.record(p)
                        if (rec != null) r.records += rec
                        else if (p.seq !in HistoryDecoder.known) r.unknownLayouts[p.seq] = (r.unknownLayouts[p.seq] ?: 0) + 1
                    }
                    WhoopPacket.Kind.REALTIME_HR -> HeartRateDecoder.realtime(p)?.let {
                        beats += BandRecord(Date(it.timeUnix.toDouble()), it.bpm, it.rrMs); r.beats += 1
                    }
                    else -> when (HistoryMeta.from(p)) {
                        HistoryMeta.Start -> r.historyStarts += 1
                        is HistoryMeta.End -> r.historyEnds += 1
                        else -> {}
                    }
                }
            }
        }
        for (a in assemblers.values) { r.badFrames += a.badFrames; r.droppedBytes += a.droppedBytes }
        val all = if (r.records.isEmpty()) beats else RecordCodec.merge(r.records)
        r.epochs = Epoch.build(all)
        r.night = SleepAnalyzer.analyze(r.epochs)
        return r
    }

    fun run(data: ByteArray): ReplayResult = run(RawLog.read(data))
}
