package com.wateen.shared
import com.wateen.shared.band.*
import com.wateen.shared.health.*
import com.wateen.shared.imports.*
import com.wateen.shared.time.*
import java.io.File
import kotlin.math.*
import kotlin.test.*
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
/**
 * Copy into wateen-android/shared/src/jvmTest/kotlin/com/wateen/shared/, run :shared:jvmTest --tests "*BaselineTrial*", then remove it.
 * TRIAL_BK: an unzipped Wateen backup. TRIAL_WH: an unzipped WHOOP export. TRIAL: where baseline.csv goes.
 * Signals and detection straight from the raw records, nothing taken from what the app saved. Real data: never in a repository.
 */
class BaselineTrial {
    @Test fun go() {
        val dir = File(System.getenv("TRIAL")); val bk = File(System.getenv("TRIAL_BK")); val j = Json { ignoreUnknownKeys = true }
        val cal = Cal(TimeZone.of(System.getenv("ZONE"))); val out = StringBuilder()
        val recs = RecordCodec.merge(bk.resolve("band").listFiles()!!.filter { it.name.startsWith("records-") }.sortedBy { it.name }.flatMap { RecordCodec.decode(it.readBytes()) })
        val times = DoubleArray(recs.size) { recs[it].time.t }
        fun at(t: Double): Int { val i = times.binarySearch(t); var k = if (i < 0) -i - 1 else i; while (k > 0 && times[k - 1] >= t) k--; return k }
        fun get(a: Double, b: Double) = recs.subList(at(a), at(b + 1e-6))
        val w = WhoopExport.parse(File(System.getenv("TRIAL_WH")).listFiles()!!.associate { it.name to it.readText() }, cal)
        val days = w.days.sortedBy { it.cycleStart.t }
        fun cover(a: Double, b: Double) = get(a, b).count { it.bpm != null } / max(1.0, b - a)
        for (d in days) { val on = d.sleepOnset ?: continue; val off = d.wakeOnset ?: continue
            val ep = Epoch.build(get(on.t - 5 * 3600, off.t + 5400)); var n = SleepAnalyzer.analyze(ep) ?: continue
            SleepAnalyzer.rejoined(n, ep)?.let { n = it }
            if (min(n.outOfBed.t, off.t) - max(n.inBed.t, on.t) < 0.3 * off.since(on)) { out.append("MISSED,${on.t},${off.t},${cover(on.t, off.t)}\n"); continue }
            val m = n.minutes
            out.append("N,${off.t},${cover(on.t, off.t)},${n.fellAsleep.t},${n.outOfBed.t},${n.asleepMinutes},${m[SleepStage.LIGHT]},${m[SleepStage.DEEP]},${m[SleepStage.REM]},${m[SleepStage.AWAKE]},${n.efficiency},${n.rmssd},${n.restingHR},${n.respiratoryRate},${n.skinTemp}\n") }
        for ((d, nx) in days.zipWithNext()) { val r = get(d.cycleStart.t, nx.cycleStart.t).filter { it.bpm != null }; val span = nx.cycleStart.since(d.cycleStart)
            if (r.isEmpty()) continue
            out.append("H,${d.cycleStart.t},${r.size / span},${Epoch.averageHR(Epoch.build(r))},${r.maxOf { it.bpm!! }}\n")
            val mains = days.mapNotNull { x -> x.sleepOnset?.let { a -> x.wakeOnset?.let { b -> a to b } } }.sortedBy { it.first.t }
            val wake = d.wakeOnset ?: continue; val until = nx.sleepOnset ?: nx.cycleStart
            for (p in NapDetector.all(Epoch.build(get(wake.t + 1800, until.t)))) out.append("P,${p.start.t},${p.end.t},${p.asleepMinutes}\n") }
        w.naps.orEmpty().forEach { p -> out.append("WP,${p.onset.t},${p.wake?.t},${p.asleepMin},${p.wake?.let { cover(p.onset.t, it.t) }}\n") }
        w.workouts.forEach { x -> val e = x.end ?: x.start + (x.durationMin ?: 0.0) * 60; val r = get(x.start.t, e.t).filter { it.bpm != null }
            out.append("WW,${x.start.t},${e.t},${x.avgHR},${x.maxHR},${cover(x.start.t, e.t)},${Epoch.averageHR(Epoch.build(r))},${r.maxOfOrNull { it.bpm!! }}\n") }
        dir.resolve("baseline.csv").writeText(out.toString()); println("took ok ${out.lines().size}")
    }
}
