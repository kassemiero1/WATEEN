package com.wateen.android.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wateen.core.analytics.Epoch
import com.wateen.core.healthspan.HealthspanAverages
import com.wateen.core.healthspan.HealthspanDay
import com.wateen.core.healthspan.HealthspanProfile
import com.wateen.core.healthspan.VO2Estimate
import com.wateen.core.healthspan.VO2Max
import com.wateen.core.healthspan.VO2Reference
import com.wateen.core.healthspan.WateenAge
import com.wateen.core.healthspan.WateenAgeResult
import com.wateen.core.nutrition.BiologicalSex
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File

// Wateen Age data (Android twin of Wateen/Features/Healthspan/HealthspanData.swift):
// one HealthspanDay per day from the band (nights, zones and steps from stored
// heart rate) and a Whoop export. Zone days are cached once finished.

object HealthspanPrefs {
    var leanMassPct by DoublePref("profile.leanMassPct", 0.0)
    var refsJson by StringPref("vo2.references", "[]")
    private val json = Json { ignoreUnknownKeys = true }
    var refs: List<VO2Reference>
        get() = runCatching { json.decodeFromString(ListSerializer(VO2Reference.serializer()), refsJson) }.getOrDefault(emptyList())
        set(v) { refsJson = json.encodeToString(ListSerializer(VO2Reference.serializer()), v) }

    val profile: HealthspanProfile get() {
        val female = S.sex == Sex.WOMAN
        return HealthspanProfile(S.age, if (female) BiologicalSex.FEMALE else BiologicalSex.MALE,
            S.heightCm.takeIf { it > 0 } ?: 175.0, S.weightKg.takeIf { it > 0 } ?: 75.0, leanMassPct.takeIf { it > 0 })
    }
}

private val strengthWords = listOf("weightlifting", "powerlifting", "strength", "functional fitness", "crossfit", "calisthenics",
    "resistance", "gym", "olympic", "kettlebell", "bodybuilding", "رفع", "قوة", "حديد", "مقاومة", "جيم")

fun isStrength(name: String) = name.lowercase().let { n -> strengthWords.any { n.contains(it) } }

object Healthspan {
    var age by mutableStateOf<WateenAgeResult?>(null); private set
    var vo2 by mutableStateOf<VO2Estimate?>(null); private set
    var averages by mutableStateOf<HealthspanAverages?>(null); private set
    private var lastRun = 0L

    val dataDays: Int get() = averages?.days ?: 0

    suspend fun refresh(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - lastRun < 600_000) return
        val p = HealthspanPrefs.profile
        val refs = HealthspanPrefs.refs
        val out = withContext(Dispatchers.IO) {
            val cal = WCalendar.current
            val d = HealthspanBuilder.build(p, Date.now(), cal)
            val r = WateenAge.compute(d, p, Date.now(), refs, cal)
            Triple(r, WateenAge.averages(d, Date.now(), 180, p, r.vo2, cal), d)
        }
        age = out.first.age; vo2 = out.first.vo2; averages = out.second
        lastRun = System.currentTimeMillis()
    }
}

object HealthspanBuilder {
    @kotlinx.serialization.Serializable
    data class ZoneDay(val low: Double, val high: Double, val maxHR: Double? = null, val steps: Int? = null)

    private val cacheSer = MapSerializer(String.serializer(), ZoneDay.serializer())
    private val cacheFile: File get() = File(BandStore.folder, "healthspan-zones.json")

    fun build(p: HealthspanProfile, now: Date, cal: WCalendar): List<HealthspanDay> {
        val start = cal.addingDays(-181, cal.startOfDay(now))
        val map = HashMap<Double, HealthspanDay>()
        fun add(d: HealthspanDay) {
            val k = cal.startOfDay(d.day)
            val row = d.copy(day = k)
            map[k.t] = map[k.t]?.merged(row) ?: row
        }
        val nights = BandStore.nights().filter { it.outOfBed >= start }
        for (n in nights) add(HealthspanDay(n.outOfBed, n.asleepMinutes / 60, n.fellAsleep, n.outOfBed, restingHR = n.restingHR))
        val rhr = nights.mapNotNull { n -> n.restingHR?.let { cal.startOfDay(n.outOfBed).t to it } }.toMap()
        for ((day, z) in zoneDays(start, now, rhr, p.age, cal)) {
            add(HealthspanDay(Date(day), steps = z.steps?.toDouble(), zoneLowMin = z.low, zoneHighMin = z.high, maxHR = z.maxHR))
        }

        val strength = HashMap<Double, Double>()
        val whoop = BandStore.savedImport()
        if (whoop != null) {
            val zones = HashMap<Double, Triple<Double, Double, Double?>>()
            for (wo in whoop.workouts) {
                val k = cal.startOfDay(wo.start).t
                val z = wo.zoneMinutes ?: emptyList()
                val prev = zones[k] ?: Triple(0.0, 0.0, null)
                zones[k] = Triple(prev.first + z.take(3).sum(), prev.second + z.drop(3).sum(), listOfNotNull(prev.third, wo.maxHR).maxOrNull())
                if (isStrength(wo.name)) strength[k] = (strength[k] ?: 0.0) + (wo.durationMin ?: 0.0)
            }
            for (d in whoop.days.filter { it.cycleStart >= start }) {
                val z = zones[cal.startOfDay(d.cycleStart).t] ?: Triple(0.0, 0.0, null)
                add(HealthspanDay(d.wakeOnset ?: d.cycleStart, d.asleepMin?.let { it / 60 }, d.sleepOnset, d.wakeOnset,
                    d.sleepConsistency, d.restingHR, null, z.first, z.second, null, listOfNotNull(d.maxHR, z.third).maxOrNull()))
            }
            if (whoop.workouts.isNotEmpty()) for (k in map.keys.toList()) map[k] = map[k]!!.copy(strengthMin = strength[k] ?: 0.0)
        }
        return map.values.sortedBy { it.day.t }
    }

    private fun zoneDays(start: Date, now: Date, rhr: Map<Double, Double>, age: Int, cal: WCalendar): Map<Double, ZoneDay> {
        val json = Json { ignoreUnknownKeys = true }
        val cache = runCatching { json.decodeFromString(cacheSer, cacheFile.readText()) }.getOrDefault(emptyMap()).toMutableMap()
        val today = cal.startOfDay(now)
        val out = HashMap<Double, ZoneDay>()
        val fallback = rhr.values.sorted().let { if (it.isEmpty()) 60.0 else it[it.size / 2] }
        var changed = false
        var day = start
        while (day <= today) {
            val next = cal.addingDays(1, day)
            val key = day.t.toLong().toString()
            val cached = cache[key]
            if (cached != null && day < today) out[day.t] = cached
            else {
                val all = BandStore.records(day, next).sortedBy { it.time.t }
                val recs = all.filter { it.bpm != null }
                if (recs.size >= 600) {
                    val bpms = recs.map { it.bpm!!.toDouble() }
                    val seen = if (bpms.size >= 5) (0..bpms.size - 5).maxOf { i -> (i until i + 5).minOf { bpms[it] } } else null
                    // Karvonen zones, like HeartZones.swift: max HR = highest seen if above Tanaka, else Tanaka.
                    val rest = maxOf(30.0, rhr[day.t] ?: fallback)
                    val top = maxOf(rest + 20, maxOf(VO2Max.ageMax(age), seen?.takeIf { it <= 230 } ?: 0.0))
                    val z1 = rest + 0.5 * (top - rest); val z4 = rest + 0.8 * (top - rest)
                    var low = 0.0; var high = 0.0
                    for (i in 0 until recs.size - 1) {
                        val dt = minOf(10.0, recs[i + 1].time.t - recs[i].time.t)
                        val b = recs[i].bpm!!.toDouble()
                        if (dt <= 0 || b < z1) continue
                        if (b >= z4) high += dt else low += dt
                    }
                    val steps = Epoch.build(all).sumOf { it.steps }
                    val z = ZoneDay(low / 60, high / 60, seen, steps)
                    out[day.t] = z
                    if (day < today) { cache[key] = z; changed = true }
                }
            }
            day = next
        }
        if (changed) runCatching { cacheFile.writeText(json.encodeToString(cacheSer, cache)) }
        return out
    }
}
