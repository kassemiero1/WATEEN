package com.wateen.shared
import com.wateen.shared.band.*
import com.wateen.shared.health.*
import com.wateen.shared.imports.*
import com.wateen.shared.time.*
import java.io.File
import kotlin.test.*
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
/**
 * The saved days of a backup, before and after SavedDays brings them up to date. Used like BaselineTrial.kt.
 * Also needs in TRIAL: n.json and d.json (the backup's nights.json and days.json), w_bk.json (its whoop-import.json, for FIT=24).
 * AGE, FEMALE, KG, CM, NEED (hours), SEEN (highest heart rate), ZONE, OUT (file name). Never commit data.
 */
class FinishTrial {
    @Test fun go() {
        val dir = File(System.getenv("TRIAL")); val bk = File(System.getenv("TRIAL_BK")); val j = Json { ignoreUnknownKeys = true }
        val cal = Cal(TimeZone.of(System.getenv("ZONE"))); val out = StringBuilder()
        val recs = bk.resolve("band").listFiles()!!.filter { it.name.startsWith("records-") }.sortedBy { it.name }.flatMap { RecordCodec.decode(it.readBytes()) }.let { all -> val u = RecordCodec.merge(all); println("cover: ${all.size} records, ${u.size} different seconds"); u }
        val times = DoubleArray(recs.size) { recs[it].time.t }
        fun at(t: Double): Int { val i = times.binarySearch(t); var k = if (i < 0) -i - 1 else i; while (k > 0 && times[k - 1] >= t) k--; return k }
        val fresh = WhoopExport.parse(File(System.getenv("TRIAL_WH")).listFiles()!!.associate { it.name to it.readText() }, cal)
        val exp = if (System.getenv("FIT") == "24") j.decodeFromString<WhoopImport>(dir.resolve("w_bk.json").readText()) else fresh
        val store = object : DayStore {
            var n = j.decodeFromString<List<SleepNight>>(dir.resolve("n.json").readText()); var d = j.decodeFromString<List<DaySummary>>(dir.resolve("d.json").readText()); var z = emptyList<ZoneDay>()
            override fun records(from: Moment, to: Moment) = recs.subList(at(from.t), at(to.t + 1e-6))
            override fun stamp(from: Moment, to: Moment) = "${at(from.t)}-${at(to.t)}"
            override fun nights() = n; override fun days() = d; override fun zones() = z; override fun whoop() = exp
            override fun save(night: SleepNight, cal: Cal) = Upsert.night(n, night, cal)?.let { n = it; true } ?: false
            override fun save(day: DaySummary, cal: Cal): Boolean { d = Upsert.day(d, day, cal); return true }
            override fun save(zones: ZoneDay, cal: Cal) = true
        }
        val now = recs.last().time; val naps = NapFinder(store); val before = store.n
        var p = Person(System.getenv("AGE").toInt(), System.getenv("FEMALE") == "1", System.getenv("KG").toDouble(), System.getenv("CM").toDouble(), System.getenv("NEED").toDouble(), highestSeen = System.getenv("SEEN")?.toDoubleOrNull(), whoopWorkouts = exp.workouts)
        val t = WhoopTuner.fit(Tuned(), 1.0, store, p, now, cal)!!; WhoopTuner.need(t.tuning)?.let { p = p.copy(sleepNeed = it) }
        val phone = store.d
        // What Build 456 does to saved days once, after its formula change, so only the repair differs below.
        WhoopTuner.again(Tuned(), store, naps, p, now, cal)
        val was = store.d; out.append("when,which,strain,recovery,steps,kcal\n")
        // As the phone would: a few days in each pass until nothing is left.
        var marks = emptyList<SavedDays.Mark>(); var passes = 0; val t0 = System.nanoTime()
        while (true) { marks = SavedDays.update(marks, store, naps, p, now, cal) ?: break; passes++ }
        println("took $passes passes, ${(System.nanoTime() - t0) / 1e9} s")
        for ((n, l) in listOf("phone" to phone, "before" to was, "after" to store.d)) for (d in l) if (d.source == null) out.append("${d.day.t},$n,${d.strain},${d.recovery},${d.steps},${d.kcal}\n")
        dir.resolve(System.getenv("OUT")).writeText(out.toString())
    }
}
