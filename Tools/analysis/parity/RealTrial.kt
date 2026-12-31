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
 * The app's own scores for every saved night, tuned as the app tunes itself. Used like BaselineTrial.kt.
 * Also needs in TRIAL: n.json and d.json (the backup's nights.json and days.json), w_bk.json (its whoop-import.json, for FIT=24).
 * AGE, FEMALE, KG, CM, NEED (hours), SEEN (highest heart rate), ZONE, OUT (file name). Never commit data.
 */
class RealTrial {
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
        // SLEEP=again: every band night measured again from its records with this version's rules.
        if (System.getenv("SLEEP") == "again") store.n = store.n.map { n -> if (n.isImported) n else
            SleepAnalyzer.throughHole(n, Epoch.build(store.records(n.inBed - 7 * 3600.0, n.outOfBed + 7 * 3600.0))) ?:
            SleepAnalyzer.analyze(Epoch.build(store.records(n.inBed - 5 * 3600.0, n.outOfBed + 5400.0)))?.takeIf { it.inBed < n.outOfBed && n.inBed < it.outOfBed } ?:
            SleepAnalyzer.analyze(Epoch.build(store.records(n.inBed - 3600.0, n.outOfBed + 3600.0)), minHours = 1.0)?.takeIf { it.inBed < n.outOfBed && n.inBed < it.outOfBed } ?: n }
        val now = recs.last().time; val naps = NapFinder(store); val before = store.n
        var p = Person(System.getenv("AGE").toInt(), System.getenv("FEMALE") == "1", System.getenv("KG").toDouble(), System.getenv("CM").toDouble(), System.getenv("NEED").toDouble(), highestSeen = System.getenv("SEEN")?.toDoubleOrNull(), whoopWorkouts = exp.workouts)
        val t0 = System.nanoTime(); val t = WhoopTuner.fit(Tuned(), 1.0, store, p, now, cal)!!
        println("tuned $t"); WhoopTuner.need(t.tuning)?.let { p = p.copy(sleepNeed = it) }
        WhoopTuner.again(t, store, naps, p, now, cal); println("took ${(System.nanoTime() - t0) / 1e9} s")
        store.n.filter { n -> before.none { it.inBed == n.inBed } }.forEach { println("NIGHT CHANGED ${it.inBed.t} ${it.outOfBed.t} asleep ${it.asleepMinutes} hrv ${it.rmssd} rhr ${it.restingHR}") }
        println("nights ${before.size} -> ${store.n.size}")
        for (n in store.n.filter { !it.isImported }) { val d = PastDay.of(store, naps, p, cal.startOfDay(n.outOfBed), now, cal) ?: continue
            out.append("${n.outOfBed.t},${d.score?.strain},${d.need?.total?.times(60)},${d.sleep?.score},${d.own?.score},${n.asleepMinutes},${n.rmssd},${n.restingHR},${d.need?.debt?.times(60)},${d.need?.nap?.times(60)},${d.sleep?.regularity},${d.kcal}\n")
            d.workouts.forEach { w -> out.append("W,${w.start.t},${w.end.t},${w.strain},${EnergyBurn.of(Epoch.build(store.records(w.start, w.end)), w.minutes * 60, p.burnModel(d.zones.restingHR, d.zones.maxHR)).totalKcal}\n") } }
        val ds = fresh.days.sortedBy { it.cycleStart.t }
        for ((d, nx) in ds.zipWithNext()) { if (d.strain == null) continue
            val ep = Epoch.build(store.records(d.cycleStart, nx.cycleStart)).filter { it.start >= d.cycleStart && it.start < nx.cycleStart }
            val lab = cal.startOfDay(d.wakeOnset ?: d.cycleStart); val pd = PastDay.of(store, naps, p, lab, now, cal)
            val sp = pd?.span; val cov = ep.count { it.bpm != null } * 30.0 / nx.cycleStart.since(d.cycleStart)
            out.append("C,${d.cycleStart.t},$cov\n"); println("cover %.2f cyc %.0f-%.0f span %s-%s wh %s own %s".format(cov, d.cycleStart.t, nx.cycleStart.t, sp?.let { "%+.0f".format((it.start.t - d.cycleStart.t) / 60) }, sp?.end?.let { "%+.0f".format((it.t - nx.cycleStart.t) / 60) }, d.strain, pd?.score?.strain)) }
        dir.resolve("fresh.json").writeText(j.encodeToString(WhoopImport.serializer(), fresh)); dir.resolve(System.getenv("OUT")).writeText(out.toString())
    }
}
