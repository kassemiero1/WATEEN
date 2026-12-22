package com.wateen.app.band

import com.wateen.shared.band.BandRecord
import com.wateen.shared.band.BandVault
import com.wateen.shared.band.Channel
import com.wateen.shared.band.RecordCodec
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.crypto.SecretKey

/**
 * The band's data, as on the iPhone (BandStore.swift) but sealed:
 *   records-YYYYMMDD.sealed  decoded seconds (RecordCodec), one block per save
 *   raw-YYYYMMDD.sealed      every received frame: u64 ms, u8 channel, u16 length, bytes
 */
class BandStore(private val folder: File, private val log: (String) -> Unit = {}, private val master: () -> SecretKey = ::keystoreKey) : BandVault {
    private var key: SecretKey? = null
    private var raw = java.io.ByteArrayOutputStream()

    private fun key(): SecretKey = key ?: run { folder.mkdirs(); dataKey(folder, master).also { key = it } }
    private fun name(prefix: String, day: Moment) =
        prefix + "-" + DateTimeFormatter.ofPattern("yyyyMMdd", Locale.ROOT).withZone(ZoneId.systemDefault()).format(Instant.ofEpochSecond(day.t.toLong())) + ".sealed"
    private fun file(prefix: String, day: Moment) = SealedFile(File(folder, name(prefix, day)), key())

    private fun attempt(what: String, body: () -> Unit): Boolean = try { body(); true } catch (e: Exception) { log("$what couldn't be saved: ${e.javaClass.simpleName}"); false }

    @Synchronized override fun save(records: List<BandRecord>): Boolean = attempt("records") {
        val cal = Cal()
        for ((day, list) in records.groupBy { cal.startOfDay(it.time) }) file("records", day).append(RecordCodec.encode(list))
    }

    fun records(from: Moment, to: Moment): List<BandRecord> {
        val cal = Cal()
        val files = synchronized(this) {
            if (!File(folder, "key.bin").exists()) return emptyList()
            try { key() } catch (e: Exception) { log("the key couldn't be opened: ${e.javaClass.simpleName}"); return emptyList() }
            generateSequence(cal.startOfDay(from)) { cal.startOfDay(it, 1) }.takeWhile { it <= to }.map { file("records", it) }.toList()
        }
        return RecordCodec.merge(files.flatMap { it.blocks() }.flatMap(RecordCodec::decode).filter { it.time >= from && it.time <= to })
    }

    @Synchronized override fun logRaw(bytes: ByteArray, channel: Channel, at: Moment) {
        raw.write(ByteBuffer.allocate(11).order(ByteOrder.LITTLE_ENDIAN).putLong((at.t * 1000).toLong()).put(channel.code.toByte()).putShort(bytes.size.toShort()).array())
        raw.write(bytes)
        if (raw.size() > 64_000) flushRaw()
    }

    @Synchronized override fun flushRaw(): Boolean {
        if (raw.size() == 0) return true
        val saved = attempt("raw") { file("raw", Moment.now()).append(raw.toByteArray()) }
        // Kept for the next try, up to 4 MB: a full phone must not also fill the memory.
        if (saved || raw.size() > 4_000_000) raw = java.io.ByteArrayOutputStream()
        return saved
    }

    @get:Synchronized val bytes: Long get() = folder.listFiles().orEmpty().sumOf { it.length() }

    /** Only when asked. The key stays. */
    @Synchronized fun eraseAll() {
        raw = java.io.ByteArrayOutputStream()
        folder.listFiles().orEmpty().filter { it.name.endsWith(".sealed") }.forEach { it.delete() }
    }
}
