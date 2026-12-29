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
/** Wateen Age on a backup, zone minutes in activities against all day. Same settings as RealTrial.kt. Never commit data. */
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
        for (w in listOf(null, whoop)) for (all in listOf(true, false)) {
            val z = (0..40).mapNotNull { i -> val d = cal.startOfDay(first, i); val n = cal.startOfDay(d, 1); val r = recs.filter { it.time >= d && it.time < n }
                val every = if (all) listOf(d..n) else emptyList()
                ZoneSpan.of(d, r, p.zones(rest[d] ?: 64.0, p.highestSeen), ZoneSpan.RULE, age, false, every) }
            val strength: Map<Moment, Double>? = null
            for (back in listOf(6, 2)) { val now = cal.startOfDay(recs.last().time, -back) + 14 * 3600.0
                val ds = Healthspan.days(nights.filter { it.outOfBed <= now }, sums.filter { it.day <= now }.map { d -> d.copy(steps = steps[d.day] ?: d.steps) }, z.filter { it.day <= now }, strength, cal.addingDays(now, -181), cal, w)
                val (a, v) = WateenAge.compute(ds, prof, now, emptyList(), cal)
                println("cover age back $back whoop ${w != null} ${if (all) "ALL DAY " else "ACTIVITY"} gap ${a?.gap?.let { "%.2f".format(it) }} pace ${a?.pace} vo2 ${"%.1f".format(v?.value ?: 0.0)} " + a?.contributions?.sortedBy { it.input }?.joinToString { "${it.input} ${"%.1f".format(it.value)} ${"%+.2f".format(it.years)}" }) }
        }
    }
}
