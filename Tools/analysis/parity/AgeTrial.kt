package com.wateen.shared
import com.wateen.shared.age.*
import com.wateen.shared.band.*
import com.wateen.shared.health.*
import com.wateen.shared.imports.*
import com.wateen.shared.time.*
import java.io.File
import kotlin.test.*
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
/** Wateen Age on a backup, against the years on WHOOP's own page. Same settings as RealTrial.kt. Never commit data. */
class AgeTrial {
    @Test fun go() {
        val dir = File(System.getenv("TRIAL")); val j = Json { ignoreUnknownKeys = true }; val cal = Cal(TimeZone.of(System.getenv("ZONE")))
        val recs = File(System.getenv("TRIAL_BK")).resolve("band").listFiles()!!.filter { it.name.startsWith("records-") }.sortedBy { it.name }.flatMap { RecordCodec.decode(it.readBytes()) }.let { RecordCodec.merge(it) }
        val nights = j.decodeFromString<List<SleepNight>>(dir.resolve("n.json").readText()); val sums = j.decodeFromString<List<DaySummary>>(dir.resolve("d.json").readText())
        val steps = Epoch.build(recs).groupBy { cal.startOfDay(it.start) }.mapValues { (_, e) -> e.sumOf { it.steps } }
        val whoop = WhoopExport.parse(File(System.getenv("TRIAL_WH")).listFiles()!!.associate { it.name to it.readText() }, cal)
        val age = System.getenv("AGE").toInt(); val p = Person(age, false, System.getenv("KG").toDouble(), System.getenv("CM").toDouble(), 8.0, highestSeen = System.getenv("SEEN").toDouble())
        val rest = nights.mapNotNull { n -> n.effortRestHR?.let { cal.startOfDay(n.outOfBed) to it } }.toMap()
        val prof = HealthspanProfile(age, Sex.MALE, System.getenv("CM").toDouble(), System.getenv("KG").toDouble(), null)
        val first = cal.startOfDay(recs.first().time)
        val z = (0..40).mapNotNull { i -> val d = cal.startOfDay(first, i); val n = cal.startOfDay(d, 1)
            ZoneSpan.of(d, recs.filter { it.time >= d && it.time < n }, p.zones(rest[d] ?: 64.0, p.highestSeen), ZoneSpan.RULE, age, false) }
        // VO2REF: WHOOP's VO2 max, typed in once.
        val typed = System.getenv("VO2REF")?.toDouble()
        for (w in listOf(null, whoop)) for (ref in listOf(null, typed)) for (back in listOf(6, 0)) {
            val now = cal.startOfDay(recs.last().time, -back) + 14 * 3600.0
            val ds = Healthspan.days(nights.filter { it.outOfBed <= now }, sums.filter { it.day <= now }.map { d -> d.copy(steps = steps[d.day] ?: d.steps) }, z.filter { it.day <= now }, emptyMap(), cal.addingDays(now, -181), cal, w)
            val refs = listOfNotNull(ref?.let { VO2Reference(now, it, VO2Reference.Kind.WHOOP) })
            for ((name, a) in listOf("today" to WateenAge.compute(ds, prof, now, refs, cal).first, "week " to Healthspan.of(ds, prof, now, refs, cal).age))
                println("cover age back $back $name whoop ${w != null} ref ${ref != null} gap ${a?.gap?.let { "%.2f".format(it) }} pace ${a?.pace?.let { "%.1f".format(it) }} days ${a?.days} " + a?.contributions?.sortedBy { it.input }?.joinToString { "${it.input} ${"%.1f".format(it.value)} ${"%+.2f".format(it.years)}" })
        }
    }
}
