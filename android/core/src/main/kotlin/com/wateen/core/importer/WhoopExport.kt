package com.wateen.core.importer

import kotlinx.serialization.Serializable

import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.SleepStage
import com.wateen.core.time.Date
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// Whoop data export (WhoopExport.swift): a ZIP of CSV files. Columns are
// matched by name, loosely. Nothing here logs in to Whoop.

@Serializable
data class WhoopDay(
    val cycleStart: Date,
    var recovery: Double? = null,
    var restingHR: Double? = null,
    var hrv: Double? = null,
    var skinTemp: Double? = null,
    var spo2: Double? = null,
    var strain: Double? = null,
    var kcal: Double? = null,
    var maxHR: Double? = null,
    var avgHR: Double? = null,
    var sleepOnset: Date? = null,
    var wakeOnset: Date? = null,
    var asleepMin: Double? = null,
    var inBedMin: Double? = null,
    var lightMin: Double? = null,
    var deepMin: Double? = null,
    var remMin: Double? = null,
    var awakeMin: Double? = null,
    var sleepNeedMin: Double? = null,
    var efficiency: Double? = null,
    var respiratoryRate: Double? = null,
    var sleepPerformance: Double? = null,
    var sleepDebtMin: Double? = null,
    var sleepConsistency: Double? = null,
)

@Serializable
data class WhoopNap(
    val onset: Date, val wake: Date?, val asleepMin: Double?, val inBedMin: Double?,
    val lightMin: Double?, val deepMin: Double?, val remMin: Double?, val awakeMin: Double?,
)

@Serializable
data class WhoopWorkout(
    val start: Date,
    val end: Date?,
    val name: String,
    val strain: Double?,
    val kcal: Double?,
    val avgHR: Double?,
    val maxHR: Double?,
    val durationMin: Double?,
    val zoneMinutes: List<Double>?,
)

@Serializable
data class WhoopImport(val days: List<WhoopDay>, val workouts: List<WhoopWorkout>, val journalRows: Int, val naps: List<WhoopNap>?) {
    val first: Date? get() = days.minOfOrNull { it.cycleStart.t }?.let(::Date)
    val last: Date? get() = days.maxOfOrNull { it.cycleStart.t }?.let(::Date)

    val nights: List<SleepNight>
        get() = days.mapNotNull { d ->
            val onset = d.sleepOnset ?: return@mapNotNull null
            val wake = d.wakeOnset ?: return@mapNotNull null
            if (wake <= onset) return@mapNotNull null
            val inBed = d.inBedMin ?: (wake.timeIntervalSince(onset) / 60)
            val asleep = d.asleepMin ?: inBed
            val minutes = buildMap {
                d.lightMin?.let { put(SleepStage.LIGHT, it) }; d.deepMin?.let { put(SleepStage.DEEP, it) }
                d.remMin?.let { put(SleepStage.REM, it) }; d.awakeMin?.let { put(SleepStage.AWAKE, it) }
            }
            val eff = d.efficiency?.let { if (it > 1) it / 100 else it } ?: (if (inBed > 0) asleep / inBed else 0.0)
            SleepNight(onset, wake, emptyList(), asleep, eff, 0.0, 0, minutes, d.hrv, d.restingHR, d.skinTemp, source = "whoop")
        }.sortedBy { it.outOfBed.t }
}

object WhoopExport {
    class NoWhoopFiles : Exception("noWhoopFiles")

    /** files: file name (any folder) -> contents. */
    fun parse(files: Map<String, ByteArray>, zone: ZoneId = ZoneId.systemDefault()): WhoopImport {
        fun file(key: String): String? = files.entries.firstOrNull { it.key.substringAfterLast('/').lowercase().contains(key) }
            ?.let { String(it.value, Charsets.UTF_8) }
        val csv = CSV(zone)
        val cycles = file("physiological_cycles")?.let(csv::parse) ?: emptyList()
        val sleeps = file("sleeps")?.let(csv::parse) ?: emptyList()
        val workouts = file("workouts")?.let(csv::parse) ?: emptyList()
        val journal = file("journal")?.let(csv::parse) ?: emptyList()
        if (cycles.isEmpty() && sleeps.isEmpty() && workouts.isEmpty()) throw NoWhoopFiles()

        val days = LinkedHashMap<Double, WhoopDay>()
        for (r in cycles) {
            val start = r.date("cycle start") ?: continue
            days[start.t] = WhoopDay(
                start, r.num("recovery score"), r.num("resting heart rate"), r.num("heart rate variability"), r.num("skin temp"),
                r.num("blood oxygen"), r.num("day strain"), r.num("energy burned"), r.num("max hr"), r.num("average hr"),
                r.date("sleep onset"), r.date("wake onset"), r.num("asleep duration"), r.num("in bed duration"),
                r.num("light sleep"), r.num("deep"), r.num("rem duration"), r.num("awake duration"), r.num("sleep need"),
                r.num("sleep efficiency"), r.num("respiratory rate"), r.num("sleep performance"), r.num("sleep debt"),
                r.num("sleep consistency"),
            )
        }
        val naps = mutableListOf<WhoopNap>()
        for (r in sleeps) {
            val onset = r.date("sleep onset") ?: continue
            if (r.text("nap")?.lowercase() == "true") {
                naps += WhoopNap(onset, r.date("wake onset"), r.num("asleep duration"), r.num("in bed duration"),
                    r.num("light sleep"), r.num("deep"), r.num("rem duration"), r.num("awake duration"))
                continue
            }
            val start = r.date("cycle start") ?: continue
            val d = days[start.t] ?: WhoopDay(start)
            d.sleepPerformance = d.sleepPerformance ?: r.num("sleep performance")
            d.sleepDebtMin = d.sleepDebtMin ?: r.num("sleep debt")
            d.sleepConsistency = d.sleepConsistency ?: r.num("sleep consistency")
            if (d.sleepOnset == null) {
                d.sleepOnset = onset; d.wakeOnset = r.date("wake onset")
                d.asleepMin = r.num("asleep duration"); d.inBedMin = r.num("in bed duration")
                d.lightMin = r.num("light sleep"); d.deepMin = r.num("deep"); d.remMin = r.num("rem duration")
                d.awakeMin = r.num("awake duration"); d.efficiency = r.num("sleep efficiency")
                d.respiratoryRate = r.num("respiratory rate"); d.sleepNeedMin = r.num("sleep need")
            }
            days[start.t] = d
        }
        val w = workouts.mapNotNull { r ->
            val start = r.date("workout start") ?: return@mapNotNull null
            val end = r.date("workout end")
            val duration = r.num("duration") ?: end?.let { it.timeIntervalSince(start) / 60 }
            val pcts = (1..5).map { r.num("hr zone $it") }
            val zones = duration?.let { dur -> if (pcts.all { it == null }) null else pcts.map { (it ?: 0.0) / 100 * dur } }
            WhoopWorkout(start, end, r.text("activity name") ?: "Workout", r.num("activity strain"), r.num("energy burned"),
                r.num("average hr"), r.num("max hr"), duration, zones)
        }
        return WhoopImport(days.values.sortedBy { it.cycleStart.t }, w.sortedBy { it.start.t }, journal.size,
            if (naps.isEmpty()) null else naps.sortedBy { it.onset.t })
    }
}

class CSVRow(private val fields: Map<String, String>) {
    fun text(key: String): String? {
        val v = fields[key] ?: fields.entries.firstOrNull { it.key.contains(key) }?.value
        return v?.takeIf { it.isNotEmpty() }
    }
    fun num(key: String): Double? = text(key)?.replace("%", "")?.trim()?.toDoubleOrNull()
    var csv: CSV? = null
    fun date(key: String): Date? = text(key)?.let { csv!!.date(it) }
}

class CSV(private val zone: ZoneId = ZoneId.systemDefault()) {
    fun parse(text: String): List<CSVRow> {
        val rows = split(text)
        val header = rows.firstOrNull() ?: return emptyList()
        val keys = header.map { it.trim().lowercase() }
        return rows.drop(1).filter { it.size > 1 }.map { r ->
            val f = LinkedHashMap<String, String>()
            keys.forEachIndexed { i, k -> if (i < r.size) f[k] = r[i].trim() }
            CSVRow(f).also { it.csv = this }
        }
    }

    companion object {
        /** RFC 4180: quoted fields, doubled quotes, newlines inside quotes. */
        fun split(text: String): List<List<String>> {
            val rows = mutableListOf<MutableList<String>>()
            var row = mutableListOf<String>()
            val field = StringBuilder()
            var quoted = false
            var i = 0
            val n = text.length
            while (i < n) {
                val c = text[i]
                if (quoted) {
                    if (c == '"') {
                        if (i + 1 < n && text[i + 1] == '"') { field.append('"'); i += 2; continue }
                        quoted = false
                    } else field.append(c)
                } else if (c == '"') quoted = true
                else if (c == ',') { row += field.toString(); field.clear() }
                else if (c == '\n' || c == '\r') {
                    if (c == '\r' && i + 1 < n && text[i + 1] == '\n') i += 1
                    row += field.toString(); field.clear()
                    rows += row; row = mutableListOf()
                } else field.append(c)
                i += 1
            }
            if (field.isNotEmpty() || row.isNotEmpty()) { row += field.toString(); rows += row }
            rows.firstOrNull()?.let { first -> first.firstOrNull()?.let { h -> if (h.startsWith("﻿")) first[0] = h.drop(1) } }
            return rows
        }
    }

    private val local = listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd'T'HH:mm:ss").map { DateTimeFormatter.ofPattern(it) }
    private val offset = listOf("yyyy-MM-dd'T'HH:mm:ss.SSSZ", "yyyy-MM-dd'T'HH:mm:ssZ").map { DateTimeFormatter.ofPattern(it) }
    private val minutes = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val day = DateTimeFormatter.ofPattern("yyyy-MM-dd")

    /** Export times are local wall-clock times, read in this phone's time zone. */
    fun date(s: String): Date? {
        for (f in local) runCatching { return of(LocalDateTime.parse(s, f)) }
        for (f in offset) runCatching { val o = OffsetDateTime.parse(s, f); return Date(o.toEpochSecond() + o.nano / 1e9) }
        runCatching { return of(LocalDateTime.parse(s, minutes)) }
        runCatching { return of(LocalDate.parse(s, day).atStartOfDay()) }
        return null
    }

    private fun of(l: LocalDateTime): Date { val z = l.atZone(zone); return Date(z.toEpochSecond() + z.nano / 1e9) }
}
