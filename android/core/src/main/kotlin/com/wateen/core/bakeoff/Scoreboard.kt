package com.wateen.core.bakeoff

import kotlinx.serialization.Serializable

import com.wateen.core.analytics.Epoch
import com.wateen.core.analytics.RecoveryScore
import com.wateen.core.analytics.SleepNeed
import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.SleepStage
import com.wateen.core.analytics.Stats
import com.wateen.core.analytics.StrainScore
import com.wateen.core.analytics.WorkoutDetector
import com.wateen.core.importer.WhoopImport
import com.wateen.core.importer.WhoopWorkout
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import com.wateen.core.time.swiftRounded
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.sqrt

// Bakeoff/Scoreboard.swift, ReferenceStages.swift and ScoresExport.swift.

@Serializable
data class StageSegment(val stage: SleepStage, val start: Date, var end: Date)

@Serializable
data class ReferenceStages(val wakeDay: Date, private val segs: List<StageSegment>, val source: String, val checked: Boolean = false) {
    @kotlinx.serialization.Transient
    val segments: List<StageSegment> = segs.sortedBy { it.start.t }
    val start: Date? get() = segments.minOfOrNull { it.start.t }?.let(::Date)
    val end: Date? get() = segments.maxOfOrNull { it.end.t }?.let(::Date)

    fun minutes(s: SleepStage): Double { var m = 0.0; for (g in segments) if (g.stage == s) m += g.end.timeIntervalSince(g.start) / 60; return m }
    val asleepMinutes: Double get() = minutes(SleepStage.LIGHT) + minutes(SleepStage.DEEP) + minutes(SleepStage.REM)
    fun stage(at: Date): SleepStage? = segments.lastOrNull { it.start <= at && at < it.end }?.stage

    companion object {
        val instructions = """
You read sleep stage charts (hypnograms) from screenshots of a sleep app. Reply with JSON only, no prose:
{"segments":[{"stage":"awake|light|deep|rem","start":"HH:mm","end":"HH:mm"}]}
Rules: list every segment from the first to the last, in time order, with no gaps or overlaps. Use the
time axis labels to place each segment; estimate to the nearest 5 minutes. Use 24-hour times. "Light"
may be labelled Light or Core, "deep" may be SWS or Slow wave. If the image is not a sleep stage chart,
reply {"segments":[]}.""".trimStart('\n')

        fun parse(reply: String, wakeDay: Date, calendar: WCalendar = WCalendar.current): ReferenceStages? {
            val a = reply.indexOf('{')
            val b = reply.lastIndexOf('}')
            if (a < 0 || b <= a) return null
            val list = runCatching { JSONObject(reply.substring(a, b + 1)).getJSONArray("segments") }.getOrNull() ?: return null
            val day = calendar.startOfDay(wakeDay)
            fun time(s: String): Date? {
                val p = s.split(":").mapNotNull { it.toIntOrNull() }
                if (p.size != 2 || p[0] !in 0..23 || p[1] !in 0..59) return null
                val base = if (p[0] >= 15) calendar.addingDays(-1, day) else day
                return calendar.bySetting(p[0], p[1], 0, base)
            }
            fun stage(s: String) = when (s.lowercase()) {
                "awake", "wake", "w" -> SleepStage.AWAKE
                "light", "core", "n1", "n2" -> SleepStage.LIGHT
                "deep", "sws", "slow wave", "n3" -> SleepStage.DEEP
                "rem", "r" -> SleepStage.REM
                else -> null
            }
            val segs = mutableListOf<StageSegment>()
            for (i in 0 until list.length()) {
                val item = list.optJSONObject(i) ?: continue
                val st = item.optString("stage").takeIf { it.isNotEmpty() }?.let(::stage) ?: continue
                val s = item.optString("start").takeIf { it.isNotEmpty() }?.let(::time) ?: continue
                var e = item.optString("end").takeIf { it.isNotEmpty() }?.let(::time) ?: continue
                if (e <= s) e = e.addingTimeInterval(86400.0)
                if (e.timeIntervalSince(s) > 4 * 3600) continue
                segs += StageSegment(st, s, e)
            }
            if (segs.isEmpty()) return null
            return ReferenceStages(day, segs, "screenshot")
        }

        fun from(night: SleepNight, calendar: WCalendar = WCalendar.current): ReferenceStages {
            val segs = mutableListOf<StageSegment>()
            night.stages.forEachIndexed { i, s ->
                val t = night.inBed.addingTimeInterval(i * 30.0)
                val last = segs.lastOrNull()
                if (last != null && last.stage == s && last.end == t) last.end = t.addingTimeInterval(30.0)
                else segs += StageSegment(s, t, t.addingTimeInterval(30.0))
            }
            return ReferenceStages(calendar.startOfDay(night.outOfBed), segs, "apple-health", true)
        }
    }
}

data class StageAgreement(val epochs: Int, val agreement: Double, val kappa: Double?) {
    companion object {
        fun score(night: SleepNight, reference: ReferenceStages): StageAgreement? {
            val pairs = mutableListOf<Pair<SleepStage, SleepStage>>()
            night.stages.forEachIndexed { i, s ->
                reference.stage(night.inBed.addingTimeInterval(i * 30.0 + 15))?.let { pairs += s to it }
            }
            return score(pairs)
        }

        fun score(pairs: List<Pair<SleepStage, SleepStage>>): StageAgreement? {
            if (pairs.size < 20) return null
            val n = pairs.size.toDouble()
            val same = pairs.count { it.first == it.second }.toDouble()
            var expected = 0.0
            for (s in SleepStage.entries) {
                expected += pairs.count { it.first == s } / n * (pairs.count { it.second == s } / n)
            }
            val po = same / n
            return StageAgreement(pairs.size, po, if (expected < 1) (po - expected) / (1 - expected) else null)
        }
    }
}

/** Whoop's numbers for one wake-up day, from any source. */
data class ReferenceDay(
    var wakeDay: Date,
    val values: MutableMap<BakeoffMetric, Double> = linkedMapOf(),
    var stages: ReferenceStages? = null,
    var workouts: MutableList<WhoopWorkout> = mutableListOf(),
    val sources: MutableList<String> = mutableListOf(),
) {
    operator fun get(m: BakeoffMetric) = values[m]
    operator fun set(m: BakeoffMetric, v: Double?) { if (v == null) values.remove(m) else values[m] = v }

    fun fill(o: ReferenceDay) {
        for ((k, v) in o.values) if (values[k] == null) values[k] = v
        if (stages == null || (stages?.checked == false && o.stages?.checked == true)) stages = o.stages ?: stages
        if (workouts.isEmpty()) workouts = o.workouts.toMutableList()
        for (s in o.sources) if (s !in sources) sources += s
    }

    companion object {
        fun merge(lists: List<List<ReferenceDay>>, calendar: WCalendar = WCalendar.current): Map<Double, ReferenceDay> {
            val out = LinkedHashMap<Double, ReferenceDay>()
            for (list in lists) for (r in list) {
                val d = calendar.startOfDay(r.wakeDay)
                val e = out[d.t]
                if (e == null) out[d.t] = r.copy(wakeDay = d, values = r.values.toMutableMap(), workouts = r.workouts.toMutableList(),
                    sources = r.sources.toMutableList()) else e.fill(r)
            }
            return out
        }

        fun from(imp: WhoopImport, calendar: WCalendar = WCalendar.current): List<ReferenceDay> {
            val out = LinkedHashMap<Double, ReferenceDay>()
            for (w in imp.days) {
                val day = calendar.startOfDay(w.wakeOnset ?: w.cycleStart.addingTimeInterval(86400.0))
                val r = ReferenceDay(day, sources = mutableListOf("whoop-export"))
                r[BakeoffMetric.RECOVERY] = w.recovery; r[BakeoffMetric.HRV] = w.hrv; r[BakeoffMetric.RESTING_HR] = w.restingHR
                r[BakeoffMetric.RESPIRATORY_RATE] = w.respiratoryRate; r[BakeoffMetric.SKIN_TEMP] = w.skinTemp; r[BakeoffMetric.SPO2] = w.spo2
                r[BakeoffMetric.SLEEP_TIME] = w.asleepMin; r[BakeoffMetric.IN_BED] = w.inBedMin
                r[BakeoffMetric.EFFICIENCY] = w.efficiency?.let { if (it <= 1) it * 100 else it }
                r[BakeoffMetric.LIGHT_MIN] = w.lightMin; r[BakeoffMetric.DEEP_MIN] = w.deepMin; r[BakeoffMetric.REM_MIN] = w.remMin
                r[BakeoffMetric.AWAKE_MIN] = w.awakeMin
                r[BakeoffMetric.SLEEP_PERFORMANCE] = w.sleepPerformance?.let { if (it <= 1) it * 100 else it }
                r[BakeoffMetric.SLEEP_NEED] = w.sleepNeedMin; r[BakeoffMetric.SLEEP_DEBT] = w.sleepDebtMin
                r[BakeoffMetric.STRAIN] = w.strain; r[BakeoffMetric.CALORIES] = w.kcal
                r[BakeoffMetric.DAY_AVG_HR] = w.avgHR; r[BakeoffMetric.DAY_MAX_HR] = w.maxHR
                out[day.t] = r
            }
            for (wo in imp.workouts) {
                val day = calendar.startOfDay(wo.start)
                out.getOrPut(day.t) { ReferenceDay(day, sources = mutableListOf("whoop-export")) }.workouts += wo
            }
            return out.values.sortedBy { it.wakeDay.t }
        }
    }
}

/** One night of recorded band data, for replay. */
class BakeoffNight(val wakeDay: Date, val sleepWindow: List<Epoch>, val dayEpochs: List<Epoch>)

data class VersionScore(
    val info: MethodInfo,
    val pairs: Int,
    val miss: Double?,
    val bias: Double?,
    val kappa: Double?,
    var missSE: Double? = null,
    var testPairs: Int = 0,
    var testMiss: Double? = null,
) {
    val allPairs get() = pairs + testPairs
    val complexity: Int get() = (if (".sweep." in info.id) 1 else 0) + (if (Blend.marker in info.id) 2 else 0) +
        (if (info.id.endsWith(Calibration.suffix)) 2 else 0)
}

object Holdout {
    const val every = 4
    const val minNights = 8

    fun testDays(rows: List<NightValues>): Set<Double> {
        val paired = rows.filter { it.reference != null && it.values.isNotEmpty() }.map { it.day.t }.sorted()
        if (paired.size < minNights) return emptySet()
        return paired.indices.filter { it % every == every - 1 }.map { paired[it] }.toSet()
    }

    fun errors(id: String, rows: List<NightValues>): List<Double> = rows.mapNotNull { row ->
        val r = row.reference ?: return@mapNotNull null
        val v = row.values[id] ?: return@mapNotNull null
        v - r
    }

    fun se(misses: List<Double>): Double? {
        if (misses.size < 2) return null
        val m = Stats.mean(misses) ?: return null
        var v = 0.0
        for (x in misses) v += (x - m) * (x - m)
        v /= (misses.size - 1)
        return sqrt(v) / sqrt(misses.size.toDouble())
    }
}

data class NightValues(val day: Date, val label: String? = null, val reference: Double?, val values: Map<String, Double>)

class MetricBoard(
    val metric: BakeoffMetric,
    val versions: List<VersionScore>,
    val nights: List<NightValues>,
    var calibration: MutableMap<String, List<Double>> = mutableMapOf(),
    var blends: Map<String, List<String>> = emptyMap(),
) {
    val ranked: List<VersionScore> get() {
        val scored = versions.filter { it.miss != null }.sortedWith(compareBy<VersionScore> { it.miss!! }.thenBy { it.info.id })
        return scored + versions.filter { it.miss == null }
    }

    fun top(n: Int, manual: String?): List<VersionScore> {
        val list = ranked.take(n).toMutableList()
        val id = inUse(manual)?.id
        if (id != null && list.none { it.info.id == id }) versions.firstOrNull { it.info.id == id }?.let { list += it }
        return list
    }

    val pairedNights get() = nights.count { it.reference != null && it.values.isNotEmpty() }
    val whoopNights get() = nights.count { it.reference != null }

    val winner: VersionScore? get() {
        val ok = versions.filter { it.allPairs >= autoPickNights && it.miss != null }
        val best = ok.minByOrNull { it.miss!! } ?: return null
        val limit = best.miss!! + (best.missSE ?: 0.0)
        return ok.filter { it.miss!! <= limit + 1e-9 }
            .minWithOrNull(compareBy<VersionScore> { it.complexity }.thenBy { it.miss!! }.thenBy { it.info.id })
    }

    fun inUse(manual: String?): MethodInfo? {
        if (manual != null) versions.firstOrNull { it.info.id == manual }?.let { return it.info }
        return winner?.info ?: versions.firstOrNull()?.info
    }

    companion object { const val autoPickNights = 10 }
}

object Bakeoff {
    val ownNeed = MethodInfo("need.wateen.1", "Wateen", "1", "Base need + 0.05 h per strain point over 10 + a third of the last 3 nights' shortfall (max 1.5 h).")
    val ownDebt = MethodInfo("debt.wateen.1", "Wateen", "1", "The part of need that comes from the last 3 nights' shortfall (a third of it, max 1.5 h).")
    val ownDayHR = MethodInfo("dayhr.wateen.1", "Wateen", "1", "Over every worn epoch of the wake day.")
    val ownWorkoutHR = MethodInfo("wohr.wateen.1", "Wateen", "1", "Over Whoop's workout window.")
    val ownZones = MethodInfo("zones.wateen.1", "Wateen", "1", "Minutes at 50-60 ... 90-100 % of HR max, compared zone by zone; the number is the total minutes apart, so lower is better.")
    val ownDetect = MethodInfo("detect.wateen.1", "Wateen", "1", "10+ min at 50 %+ of heart-rate reserve; a Whoop workout counts as found when they overlap by half.")

    fun infos(m: BakeoffMetric): List<MethodInfo> = when (m) {
        BakeoffMetric.HRV -> HRVMethods.all.map { it.info }
        BakeoffMetric.RESTING_HR -> RHRMethods.all.map { it.info }
        BakeoffMetric.RESPIRATORY_RATE -> RespMethods.all.map { it.info }
        BakeoffMetric.SKIN_TEMP -> TempMethods.all.map { it.info }
        BakeoffMetric.SPO2 -> emptyList()
        BakeoffMetric.RECOVERY -> RecoveryMethods.all.map { it.info }
        BakeoffMetric.SLEEP_TIME, BakeoffMetric.IN_BED, BakeoffMetric.EFFICIENCY, BakeoffMetric.LIGHT_MIN, BakeoffMetric.DEEP_MIN,
        BakeoffMetric.REM_MIN, BakeoffMetric.AWAKE_MIN, BakeoffMetric.STAGES, BakeoffMetric.SLEEP_PERFORMANCE -> SleepMethods.all.map { it.info }
        BakeoffMetric.SLEEP_NEED -> listOf(ownNeed)
        BakeoffMetric.SLEEP_DEBT -> listOf(ownDebt)
        BakeoffMetric.STRAIN, BakeoffMetric.WORKOUT_STRAIN -> StrainMethods.all.map { it.info }
        BakeoffMetric.CALORIES, BakeoffMetric.WORKOUT_CALORIES -> CalorieMethods.all.map { it.info }
        BakeoffMetric.DAY_AVG_HR, BakeoffMetric.DAY_MAX_HR -> listOf(ownDayHR)
        BakeoffMetric.WORKOUT_AVG_HR, BakeoffMetric.WORKOUT_MAX_HR -> listOf(ownWorkoutHR)
        BakeoffMetric.WORKOUT_ZONES -> listOf(ownZones)
        BakeoffMetric.WORKOUT_FOUND -> listOf(ownDetect)
    }

    /** How many versions are in the bake-off (the same count as the iPhone). */
    val versionCount: Int get() = BakeoffMetric.entries.flatMap { infos(it) }.map { it.id }.distinct().size

    fun run(nights: List<BakeoffNight>, references: Map<Double, ReferenceDay>, profile: BakeoffProfile, needHours: Double,
            calendar: WCalendar = WCalendar.current): List<MetricBoard> {
        val rows = HashMap<BakeoffMetric, MutableList<NightValues>>()
        val stageScores = HashMap<String, MutableList<StageAgreement>>()
        val recInputs = mutableListOf<RecoveryInput>()
        val pastNights = mutableListOf<SleepNight>()
        var lastStrain: Double? = null
        fun add(m: BakeoffMetric, day: Date, ref: Double?, v: Map<String, Double>, label: String? = null) {
            if (v.isNotEmpty() || ref != null) rows.getOrPut(m) { mutableListOf() } += NightValues(day, label, ref, v)
        }

        for (n in nights.sortedBy { it.wakeDay.t }) {
            val day = calendar.startOfDay(n.wakeDay)
            val ref = references[day.t]
            fun r(m: BakeoffMetric) = ref?.values?.get(m)

            val debtHours = minOf(1.5, 0.33 * pastNights.takeLast(3).map { maxOf(0.0, needHours - it.asleepMinutes / 60) }.total())
            val need = SleepNeed.hours(needHours, lastStrain, pastNights)
            add(BakeoffMetric.SLEEP_NEED, day, r(BakeoffMetric.SLEEP_NEED), mapOf(ownNeed.id to need * 60))
            add(BakeoffMetric.SLEEP_DEBT, day, r(BakeoffMetric.SLEEP_DEBT), mapOf(ownDebt.id to debtHours * 60))

            val v = HashMap<BakeoffMetric, MutableMap<String, Double>>()
            fun put(m: BakeoffMetric, id: String, x: Double) { v.getOrPut(m) { linkedMapOf() }[id] = x }
            var base: SleepNight? = null
            for ((info, fn) in SleepMethods.all) {
                val night = fn(n.sleepWindow) ?: continue
                if (info.id == SleepMethods.all[0].info.id) base = night
                put(BakeoffMetric.SLEEP_TIME, info.id, night.asleepMinutes)
                put(BakeoffMetric.IN_BED, info.id, night.outOfBed.timeIntervalSince(night.inBed) / 60)
                put(BakeoffMetric.EFFICIENCY, info.id, night.efficiency * 100)
                put(BakeoffMetric.LIGHT_MIN, info.id, night.minutes[SleepStage.LIGHT] ?: 0.0)
                put(BakeoffMetric.DEEP_MIN, info.id, night.minutes[SleepStage.DEEP] ?: 0.0)
                put(BakeoffMetric.REM_MIN, info.id, night.minutes[SleepStage.REM] ?: 0.0)
                put(BakeoffMetric.AWAKE_MIN, info.id, night.minutes[SleepStage.AWAKE] ?: 0.0)
                put(BakeoffMetric.SLEEP_PERFORMANCE, info.id, minOf(100.0, night.asleepMinutes / (need * 60) * 100))
                val st = ref?.stages
                if (st != null) StageAgreement.score(night, st)?.let { a ->
                    put(BakeoffMetric.STAGES, info.id, a.agreement * 100)
                    stageScores.getOrPut(info.id) { mutableListOf() } += a
                }
            }
            for (mm in listOf(BakeoffMetric.SLEEP_TIME, BakeoffMetric.IN_BED, BakeoffMetric.EFFICIENCY, BakeoffMetric.LIGHT_MIN,
                BakeoffMetric.DEEP_MIN, BakeoffMetric.REM_MIN, BakeoffMetric.AWAKE_MIN, BakeoffMetric.SLEEP_PERFORMANCE)) {
                val refValue = r(mm) ?: (if (mm == BakeoffMetric.SLEEP_TIME) ref?.stages?.asleepMinutes else null)
                add(mm, day, refValue, v[mm] ?: emptyMap())
            }
            if (ref?.stages != null) add(BakeoffMetric.STAGES, day, 100.0, v[BakeoffMetric.STAGES] ?: emptyMap())

            val b = base
            if (b != null && !b.lowQuality) {
                fun each(list: List<Method<NightFn>>): Map<String, Double> {
                    val out = linkedMapOf<String, Double>()
                    for ((info, fn) in list) fn(b, n.sleepWindow)?.let { out[info.id] = it }
                    return out
                }
                add(BakeoffMetric.HRV, day, r(BakeoffMetric.HRV), each(HRVMethods.all))
                add(BakeoffMetric.RESTING_HR, day, r(BakeoffMetric.RESTING_HR), each(RHRMethods.all))
                add(BakeoffMetric.RESPIRATORY_RATE, day, r(BakeoffMetric.RESPIRATORY_RATE), each(RespMethods.all))
                add(BakeoffMetric.SKIN_TEMP, day, r(BakeoffMetric.SKIN_TEMP), each(TempMethods.all))
                val hrv = b.rmssd
                val rhr = b.restingHR
                if (hrv != null && rhr != null) {
                    val input = RecoveryInput(hrv, rhr, b.asleepMinutes / 60, b.efficiency, b.skinTemp)
                    val rec = linkedMapOf<String, Double>()
                    for ((info, fn) in RecoveryMethods.all) fn(input, recInputs, needHours)?.let { rec[info.id] = it }
                    add(BakeoffMetric.RECOVERY, day, r(BakeoffMetric.RECOVERY), rec)
                    recInputs += input
                }
                pastNights += b
            }
            add(BakeoffMetric.SPO2, day, r(BakeoffMetric.SPO2), emptyMap())

            val rest = base?.restingHR ?: recInputs.lastOrNull()?.restingHR ?: 60.0
            val worn = n.dayEpochs.filter { it.bpm != null }
            val st = linkedMapOf<String, Double>()
            val kc = linkedMapOf<String, Double>()
            for ((info, fn) in StrainMethods.all) fn(n.dayEpochs, rest, profile.age, profile.female)?.let { st[info.id] = it }
            for ((info, fn) in CalorieMethods.all) fn(n.dayEpochs, 1440.0, rest, profile)?.let { kc[info.id] = it }
            add(BakeoffMetric.STRAIN, day, r(BakeoffMetric.STRAIN), st)
            add(BakeoffMetric.CALORIES, day, r(BakeoffMetric.CALORIES), kc)
            val bpms = worn.mapNotNull { it.bpm }
            add(BakeoffMetric.DAY_AVG_HR, day, r(BakeoffMetric.DAY_AVG_HR), Stats.mean(bpms)?.let { mapOf(ownDayHR.id to it) } ?: emptyMap())
            add(BakeoffMetric.DAY_MAX_HR, day, r(BakeoffMetric.DAY_MAX_HR), bpms.maxOrNull()?.let { mapOf(ownDayHR.id to it) } ?: emptyMap())
            lastStrain = st[StrainMethods.all[0].info.id]

            val found = WorkoutDetector.detect(n.dayEpochs, rest, profile.age, profile.female)
            for (wo in ref?.workouts ?: emptyList()) {
                val end = wo.end ?: wo.start.addingTimeInterval((wo.durationMin ?: 30.0) * 60)
                val ep = n.dayEpochs.filter { it.start >= wo.start && it.start < end }
                val label = wo.name
                val overlap = found.map { f -> maxOf(0.0, minOf(f.end, end).timeIntervalSince(maxOf(f.start, wo.start))) }.maxOrNull() ?: 0.0
                add(BakeoffMetric.WORKOUT_FOUND, wo.start, 100.0,
                    mapOf(ownDetect.id to if (overlap >= end.timeIntervalSince(wo.start) / 2) 100.0 else 0.0), label)
                if (ep.count { it.bpm != null } < 10) continue
                val s = linkedMapOf<String, Double>()
                val k = linkedMapOf<String, Double>()
                for ((info, fn) in StrainMethods.all) fn(ep, rest, profile.age, profile.female)?.let { s[info.id] = it }
                val mins = end.timeIntervalSince(wo.start) / 60
                for ((info, fn) in CalorieMethods.all) fn(ep, mins, rest, profile)?.let { k[info.id] = it }
                add(BakeoffMetric.WORKOUT_STRAIN, wo.start, wo.strain, s, label)
                add(BakeoffMetric.WORKOUT_CALORIES, wo.start, wo.kcal, k, label)
                val hr = ep.mapNotNull { it.bpm }
                add(BakeoffMetric.WORKOUT_AVG_HR, wo.start, wo.avgHR, Stats.mean(hr)?.let { mapOf(ownWorkoutHR.id to it) } ?: emptyMap(), label)
                add(BakeoffMetric.WORKOUT_MAX_HR, wo.start, wo.maxHR, hr.maxOrNull()?.let { mapOf(ownWorkoutHR.id to it) } ?: emptyMap(), label)
                val z = wo.zoneMinutes
                if (z != null) {
                    val ours = StrainScore(ep, rest, profile.age, profile.female).zoneMinutes
                    var apart = 0.0
                    for (i in 0 until minOf(ours.size, z.size)) apart += abs(ours[i] - z[i])
                    add(BakeoffMetric.WORKOUT_ZONES, wo.start, 0.0, mapOf(ownZones.id to apart), label)
                }
            }
        }

        return BakeoffMetric.entries.map { m ->
            val list = (rows[m] ?: emptyList<NightValues>()).sortedByDescending { it.day.t }
            val test = Holdout.testDays(list)
            val train = list.filter { it.day.t !in test }
            val held = list.filter { it.day.t in test }
            fun score(info: MethodInfo, tr: List<NightValues>, he: List<NightValues>, kappa: Double?, stages: Boolean): VersionScore {
                val diffs = Holdout.errors(info.id, tr)
                val testDiffs = Holdout.errors(info.id, he)
                return VersionScore(info, diffs.size, Stats.mean(diffs.map { abs(it) }), if (stages) null else Stats.mean(diffs), kappa,
                    Holdout.se(diffs.map { abs(it) }), testDiffs.size, Stats.mean(testDiffs.map { abs(it) }))
            }
            val versions = infos(m).map { info ->
                val kappa = if (m == BakeoffMetric.STAGES) Stats.mean((stageScores[info.id] ?: emptyList()).mapNotNull { it.kappa }) else null
                score(info, train, held, kappa, m == BakeoffMetric.STAGES)
            }
            val all = versions.toMutableList()
            var rws = list
            val blendParts = linkedMapOf<String, List<String>>()
            if (m in Calibration.metrics) {
                Blend.make(m, versions, list)?.let { b ->
                    rws = b.third
                    all += score(b.first, rws.filter { it.day.t !in test }, rws.filter { it.day.t in test }, null, false)
                    blendParts[b.first.id] = b.second
                }
            }
            var board = MetricBoard(m, all, rws)
            board.blends = blendParts
            if (m in Calibration.metrics) {
                val extra = Calibration.versions(all, rws.filter { it.day.t !in test }, rws.filter { it.day.t in test })
                board = MetricBoard(m, all + extra.map { it.first }, rws)
                board.blends = blendParts
                for (x in extra) board.calibration[x.first.info.id] = x.second
            }
            board
        }
    }
}

object Blend {
    const val marker = ".blend."
    fun id(m: BakeoffMetric) = m.raw + marker + "top3"

    fun make(m: BakeoffMetric, versions: List<VersionScore>, rows: List<NightValues>): Triple<MethodInfo, List<String>, List<NightValues>>? {
        val top = versions.filter { it.pairs >= 5 && it.miss != null }.sortedBy { it.miss!! }.take(3)
        if (top.size != 3) return null
        val parts = top.map { it.info.id }
        val blendID = id(m)
        val out = rows.map { r ->
            val xs = parts.mapNotNull { r.values[it] }
            if (xs.size != parts.size) return@map r
            val mean = Stats.mean(xs) ?: return@map r
            NightValues(r.day, r.label, r.reference, r.values + (blendID to mean))
        }
        val info = MethodInfo(blendID, "Blend of top 3", "1", "The average of the three closest versions: " + top.joinToString("; ") { it.info.name } + ".")
        return Triple(info, parts, out)
    }
}

object Calibration {
    const val suffix = ".cal"
    val metrics = setOf(BakeoffMetric.HRV, BakeoffMetric.RESTING_HR, BakeoffMetric.RECOVERY, BakeoffMetric.STRAIN,
        BakeoffMetric.RESPIRATORY_RATE, BakeoffMetric.SKIN_TEMP, BakeoffMetric.CALORIES)

    fun fit(x: List<Double>, y: List<Double>): Pair<Double, Double>? {
        if (x.size < 3) return null
        val mx = Stats.mean(x) ?: return null
        val my = Stats.mean(y) ?: return null
        var sxy = 0.0
        var sxx = 0.0
        for (i in x.indices) { if (i >= y.size) break; sxy += (x[i] - mx) * (y[i] - my); sxx += (x[i] - mx) * (x[i] - mx) }
        if (sxx <= 1e-9) return (my - mx) to 1.0
        val b = minOf(3.0, maxOf(0.33, sxy / sxx))
        return (my - b * mx) to b
    }

    fun versions(raw: List<VersionScore>, train: List<NightValues>, test: List<NightValues>): List<Pair<VersionScore, List<Double>>> {
        val top = raw.filter { it.pairs >= 5 && it.miss != null }.sortedBy { it.miss!! }.take(8)
        fun xy(id: String, rows: List<NightValues>) = rows.mapNotNull { r ->
            val ref = r.reference ?: return@mapNotNull null
            val x = r.values[id] ?: return@mapNotNull null
            x to ref
        }
        return top.mapNotNull { v ->
            val pairs = xy(v.info.id, train)
            val misses = mutableListOf<Double>()
            val diffs = mutableListOf<Double>()
            for (i in pairs.indices) {
                val xs = pairs.indices.filter { it != i }.map { pairs[it].first }
                val ys = pairs.indices.filter { it != i }.map { pairs[it].second }
                val f = fit(xs, ys) ?: continue
                val d = f.first + f.second * pairs[i].first - pairs[i].second
                misses += abs(d); diffs += d
            }
            val all = fit(pairs.map { it.first }, pairs.map { it.second }) ?: return@mapNotNull null
            if (misses.isEmpty()) return@mapNotNull null
            val info = MethodInfo(v.info.id + suffix, v.info.name + ", calibrated", v.info.version,
                v.info.note + String.format(java.util.Locale.US, " Then corrected to Whoop's scale: %.2f + %.3f × value, fitted on your training nights.", all.first, all.second))
            val held = xy(v.info.id, test).map { abs(all.first + all.second * it.first - it.second) }
            VersionScore(info, misses.size, Stats.mean(misses), Stats.mean(diffs), null, Holdout.se(misses), held.size, Stats.mean(held)) to
                listOf(all.first, all.second)
        }
    }
}

/** The version id in use per metric. Missing ids mean Wateen's own. */
data class BakeoffChoice(
    val ids: Map<BakeoffMetric, String> = emptyMap(),
    val cal: Map<BakeoffMetric, List<Double>> = emptyMap(),
    val blend: Map<BakeoffMetric, List<String>> = emptyMap(),
) {
    fun <F> methods(m: BakeoffMetric, list: List<Method<F>>): List<F>? {
        val id = baseID(m) ?: return null
        if (Blend.marker in id) {
            val parts = blend[m]
            if (parts.isNullOrEmpty()) return null
            val fns = parts.mapNotNull { p -> list.firstOrNull { it.info.id == p }?.fn }
            return if (fns.size == parts.size) fns else null
        }
        return list.firstOrNull { it.info.id == id }?.let { listOf(it.fn) }
    }

    fun baseID(m: BakeoffMetric): String? = ids[m]?.let { if (it.endsWith(Calibration.suffix)) it.dropLast(Calibration.suffix.length) else it }

    fun adjust(m: BakeoffMetric, x: Double?): Double? {
        if (x == null) return null
        val c = cal[m] ?: return x
        if (c.size != 2 || ids[m]?.endsWith(Calibration.suffix) != true) return x
        return c[0] + c[1] * x
    }

    fun night(epochs: List<Epoch>): SleepNight? {
        val sleepFn = SleepMethods.all.firstOrNull { it.info.id == ids[BakeoffMetric.SLEEP_TIME] }?.fn ?: SleepMethods.all[0].fn
        var n = sleepFn(epochs) ?: return null
        val h = methods(BakeoffMetric.HRV, HRVMethods.all)
        val r = methods(BakeoffMetric.RESTING_HR, RHRMethods.all)
        if (h != null || r != null || cal[BakeoffMetric.HRV] != null || cal[BakeoffMetric.RESTING_HR] != null) {
            val base = n
            n = n.with(
                adjust(BakeoffMetric.HRV, h?.let { fs -> mean(fs.map { it(base, epochs) }) } ?: base.rmssd),
                adjust(BakeoffMetric.RESTING_HR, r?.let { fs -> mean(fs.map { it(base, epochs) }) } ?: base.restingHR),
            )
        }
        return n
    }

    fun respiratoryRate(night: SleepNight, epochs: List<Epoch>): Double? {
        val fns = methods(BakeoffMetric.RESPIRATORY_RATE, RespMethods.all) ?: listOf(RespMethods.all[0].fn)
        return adjust(BakeoffMetric.RESPIRATORY_RATE, mean(fns.map { it(night, epochs) }))
    }

    fun recovery(base: RecoveryScore?, night: SleepNight, history: List<SleepNight>, needHours: Double): RecoveryScore? {
        if (base == null || isOwn(ids[BakeoffMetric.RECOVERY])) return base
        val fns = methods(BakeoffMetric.RECOVERY, RecoveryMethods.all) ?: return base
        val hrv = night.rmssd ?: return base
        val rhr = night.restingHR ?: return base
        val inputs = history.mapNotNull { h ->
            val v = h.rmssd ?: return@mapNotNull null
            val r = h.restingHR ?: return@mapNotNull null
            if (h.lowQuality) null else RecoveryInput(v, r, h.asleepMinutes / 60, h.efficiency, h.skinTemp)
        }
        val t = RecoveryInput(hrv, rhr, night.asleepMinutes / 60, night.efficiency, night.skinTemp)
        val s = adjust(BakeoffMetric.RECOVERY, mean(fns.map { it(t, inputs, needHours) })) ?: return base
        return base.overridingScore(s.swiftRounded().toInt())
    }

    fun strain(base: StrainScore?, epochs: List<Epoch>, restingHR: Double, age: Int, female: Boolean): StrainScore? {
        if (base == null || isOwn(ids[BakeoffMetric.STRAIN])) return base
        val fns = methods(BakeoffMetric.STRAIN, StrainMethods.all) ?: return base
        val s = adjust(BakeoffMetric.STRAIN, mean(fns.map { it(epochs, restingHR, age, female) })) ?: return base
        return base.overridingStrain(s)
    }

    fun toJson(): String {
        val o = JSONObject()
        o.put("ids", JSONObject(ids.mapKeys { it.key.raw }))
        o.put("cal", JSONObject(cal.mapKeys { it.key.raw }.mapValues { org.json.JSONArray(it.value) }))
        o.put("blend", JSONObject(blend.mapKeys { it.key.raw }.mapValues { org.json.JSONArray(it.value) }))
        return o.toString()
    }

    companion object {
        fun mean(xs: List<Double?>): Double? {
            val v = xs.filterNotNull()
            return if (v.size == xs.size) Stats.mean(v) else null
        }

        fun isOwn(id: String?): Boolean = id == null || (".wateen." in id && !id.endsWith(Calibration.suffix))

        fun fromJson(s: String?): BakeoffChoice {
            if (s.isNullOrEmpty()) return BakeoffChoice()
            return runCatching {
                val o = JSONObject(s)
                fun <T> map(key: String, f: (Any) -> T): Map<BakeoffMetric, T> {
                    val j = o.optJSONObject(key) ?: return emptyMap()
                    return j.keys().asSequence().mapNotNull { k -> BakeoffMetric.of(k)?.let { it to f(j.get(k)) } }.toMap()
                }
                fun arr(a: Any) = (a as org.json.JSONArray).let { x -> (0 until x.length()).map { x.get(it) } }
                BakeoffChoice(map("ids") { it as String }, map("cal") { arr(it).map { v -> (v as Number).toDouble() } },
                    map("blend") { arr(it).map { v -> v as String } })
            }.getOrDefault(BakeoffChoice())
        }
    }
}

object ScoresExport {
    fun csv(boards: List<MetricBoard>, inUse: Map<BakeoffMetric, String>, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): String {
        val iso = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")
        fun day(d: Date) = java.time.Instant.ofEpochMilli(d.millis).atZone(zone).format(iso)
        fun esc(s: String) = if (s.any { it == ',' || it == '"' || it == '\n' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
        fun num(d: Double?) = d?.let { g4(it) } ?: ""
        val lines = mutableListOf("kind,metric,day,label,held_out,version_id,version_name,value,whoop,train_miss,train_se,bias,test_miss,train_nights,test_nights,complexity,in_use,calibration")
        for (b in boards) {
            for (v in b.ranked) {
                val cal = b.calibration[v.info.id]?.joinToString(" ") { g4(it) } ?: ""
                lines += listOf("version", b.metric.raw, "", "", "", esc(v.info.id), esc(v.info.name), "", "", num(v.miss), num(v.missSE),
                    num(v.bias), num(v.testMiss), "${v.pairs}", "${v.testPairs}", "${v.complexity}", if (inUse[b.metric] == v.info.id) "1" else "0", cal).joinToString(",")
            }
            val test = Holdout.testDays(b.nights)
            for (n in b.nights.sortedBy { it.day.t }) {
                for ((id, x) in n.values.entries.sortedBy { it.key }) {
                    lines += listOf("night", b.metric.raw, day(n.day), esc(n.label ?: ""), if (n.day.t in test) "1" else "0", esc(id), "",
                        num(x), num(n.reference), "", "", "", "", "", "", "", "", "").joinToString(",")
                }
                val r = n.reference
                if (n.values.isEmpty() && r != null) {
                    lines += listOf("night", b.metric.raw, day(n.day), esc(n.label ?: ""), "0", "", "", "", num(r), "", "", "", "", "", "", "", "", "").joinToString(",")
                }
            }
        }
        return lines.joinToString("\n") + "\n"
    }

    /** C's %.4g. */
    fun g4(x: Double): String {
        if (x == 0.0) return "0"
        val bd = java.math.BigDecimal(x).round(java.math.MathContext(4))
        val exp = bd.precision() - bd.scale() - 1
        return if (exp < -4 || exp >= 4) {
            val s = String.format(java.util.Locale.US, "%.3e", x)
            val (mant, e) = s.split("e")
            val m = mant.trimEnd('0').trimEnd('.')
            val ei = e.toInt()
            m + "e" + (if (ei < 0) "-" else "+") + String.format("%02d", kotlin.math.abs(ei))
        } else bd.stripTrailingZeros().toPlainString()
    }
}
