package com.wateen.android.data

import com.wateen.android.WateenApp
import com.wateen.core.analytics.DaySummary
import com.wateen.core.analytics.SleepNight
import com.wateen.core.band.BandRecord
import com.wateen.core.band.RecordCodec
import com.wateen.core.importer.WhoopImport
import com.wateen.core.store.WJson
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Files under the app's files/band (BandStore.swift):
 *   records-YYYYMMDD.bin  decoded per-second records (RecordCodec), append-only
 *   raw-YYYYMMDD.bin      every received frame: u64 ms, u8 channel, u16 length, bytes
 *   nights.json, days.json, whoop-import.json
 * Hello replies and console text are never written raw (they carry the serial
 * and the session token).
 */
object BandStore {
    enum class Channel(val raw: Int) { RESPONSES(3), EVENTS(4), DATA(5), DIAGNOSTICS(7), STANDARD_HR(0x37) }

    private val base: File get() = WateenApp.ctx.filesDir
    /** Where the band writes. Always the real store, demo mode or not. */
    val realFolder: File get() = File(base, "band").also { it.mkdirs() }
    /** Sample data for demo mode, kept apart. */
    val demoFolder: File get() = File(base, "band-demo").also { it.mkdirs() }
    /** What the app reads and shows. */
    val folder: File get() = if (DemoMode.isOn) demoFolder else realFolder

    private val lock = Any()
    private val rawBuffer = ByteArrayOutputStream()
    val calendar: WCalendar get() = WCalendar.current
    private val dayFormat = DateTimeFormatter.ofPattern("yyyyMMdd")

    private fun file(prefix: String, day: Date, dir: File = folder): File =
        File(dir, "$prefix-${dayFormat.format(Instant.ofEpochMilli(day.millis).atZone(calendar.zone))}.bin")

    // MARK: Records

    /** Appends and syncs to disk. True only once the bytes are on disk, the condition for acknowledging history. */
    fun save(records: List<BandRecord>): Boolean {
        if (records.isEmpty()) return true
        synchronized(lock) {
            val cal = calendar
            for ((dayT, recs) in records.groupBy { cal.startOfDay(it.time).t }) {
                if (!append(RecordCodec.encode(recs), file("records", Date(dayT), realFolder))) return false
            }
            return true
        }
    }

    fun records(from: Date, to: Date): List<BandRecord> = synchronized(lock) {
        val out = mutableListOf<BandRecord>()
        val cal = calendar
        var day = cal.startOfDay(from)
        while (day <= to) {
            val f = file("records", day)
            if (f.exists()) out += RecordCodec.decode(f.readBytes()).filter { it.time >= from && it.time <= to }
            day = cal.addingDays(1, day)
        }
        RecordCodec.merge(out)
    }

    // MARK: Raw log

    fun logRaw(bytes: ByteArray, channel: Channel, atMillis: Long = System.currentTimeMillis()) {
        val big: Boolean
        synchronized(lock) {
            for (i in 0 until 8) rawBuffer.write(((atMillis ushr (8 * i)) and 0xFF).toInt())
            rawBuffer.write(channel.raw)
            val n = bytes.size.coerceAtMost(0xFFFF)
            rawBuffer.write(n and 0xFF); rawBuffer.write(n ushr 8)
            rawBuffer.write(bytes)
            big = rawBuffer.size() > 64_000
        }
        if (big) flushRaw()
    }

    fun flushRaw() = synchronized(lock) {
        if (rawBuffer.size() == 0) return@synchronized
        if (append(rawBuffer.toByteArray(), file("raw", Date.now(), realFolder))) rawBuffer.reset()
    }

    /** Writes demo records straight into the demo folder. */
    fun saveDemo(records: List<BandRecord>) {
        val cal = calendar
        for ((dayT, recs) in records.groupBy { cal.startOfDay(it.time).t }) file("records", Date(dayT), demoFolder).writeBytes(RecordCodec.encode(recs))
    }

    fun eraseDemo() { demoFolder.listFiles()?.forEach { it.deleteRecursively() } }

    // MARK: JSON files

    private fun <T> read(name: String, s: KSerializer<T>): T? {
        val f = File(folder, name)
        if (!f.exists()) return null
        return runCatching { WJson.decodeFromString(s, f.readText()) }.getOrNull()
    }

    private fun <T> write(name: String, s: KSerializer<T>, v: T) {
        val f = File(folder, name)
        val tmp = File(folder, "$name.tmp")
        tmp.writeText(WJson.encodeToString(s, v))
        tmp.renameTo(f)
    }

    private val nightList = ListSerializer(SleepNight.serializer())
    private val dayList = ListSerializer(DaySummary.serializer())

    fun nights(): List<SleepNight> = read("nights.json", nightList) ?: emptyList()
    private fun saveNights(all: List<SleepNight>) = write("nights.json", nightList, all.sortedBy { it.outOfBed.t }.takeLast(120))

    /** Adds or replaces the night that ends on the same day. */
    fun upsert(night: SleepNight) {
        val cal = calendar
        saveNights(nights().filter { !cal.isSameDay(it.outOfBed, night.outOfBed) } + night)
    }

    fun days(): List<DaySummary> = read("days.json", dayList) ?: emptyList()

    fun upsert(day: DaySummary) {
        val cal = calendar
        val all = (days().filter { !cal.isSameDay(it.day, day.day) } + day).sortedBy { it.day.t }
        write("days.json", dayList, all.takeLast(400))
    }

    // MARK: Whoop import

    /** Bumped on every import change, so views showing "Imported" / "Skip" redraw. */
    var importStamp by DoublePref("import.whoop.stamp", 0.0)

    /** Keeps the whole import, and adds its nights for baselines without replacing any night the band measured. */
    fun saveImport(data: WhoopImport) {
        write("whoop-import.json", WhoopImport.serializer(), data)
        importStamp = Date.now().t
        val cal = calendar
        val current = nights().filter { it.source != "whoop" }
        val measured = current.filter { !it.isImported }
        val imported = data.nights.filter { n -> measured.none { cal.isSameDay(it.outOfBed, n.outOfBed) } }
        val other = current.filter { a -> a.source == "apple" && imported.none { cal.isSameDay(it.outOfBed, a.outOfBed) } }
        saveNights(measured + imported + other)
    }

    val importDate: Date? get() = File(folder, "whoop-import.json").takeIf { it.exists() }?.let { Date(it.lastModified() / 1000.0) }

    fun savedImport(): WhoopImport? = read("whoop-import.json", WhoopImport.serializer())

    fun removeImport() {
        File(folder, "whoop-import.json").delete()
        importStamp = Date.now().t
        saveNights(nights().filter { it.source != "whoop" })
        // Health Connect nights hidden behind Whoop's come back.
        savedHealthImport()?.let { saveHealthImport(it) }
    }

    // MARK: Health Connect import (the iPhone's Apple Health import)

    private val healthFile get() = File(folder, "apple-health-import.json")

    /** Keeps the import, and fills nights only where neither the band nor Whoop has one. */
    fun saveHealthImport(data: HealthImport) {
        write("apple-health-import.json", HealthImport.serializer(), data)
        importStamp = Date.now().t
        val cal = calendar
        val current = nights().filter { it.source != "apple" }
        val added = data.nights.filter { n -> current.none { cal.isSameDay(it.outOfBed, n.outOfBed) } }
        saveNights(current + added)
    }

    val hasHealthImport: Boolean get() = healthFile.exists()

    fun savedHealthImport(): HealthImport? = read("apple-health-import.json", HealthImport.serializer())

    fun removeHealthImport() {
        healthFile.delete()
        importStamp = Date.now().t
        saveNights(nights().filter { it.source != "apple" })
    }

    // MARK: Files

    val files: List<File> get() { flushRaw(); return realFolder.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList() }
    val totalBytes: Long get() = files.sumOf { it.length() }

    fun eraseAll() = synchronized(lock) {
        rawBuffer.reset()
        realFolder.listFiles()?.forEach { it.deleteRecursively() }
    }

    private fun append(data: ByteArray, f: File): Boolean = runCatching {
        FileOutputStream(f, true).use { o -> o.write(data); o.fd.sync() }
        true
    }.getOrDefault(false)
}
