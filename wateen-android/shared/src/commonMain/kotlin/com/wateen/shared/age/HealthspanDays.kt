package com.wateen.shared.age

import com.wateen.shared.band.BandRecord
import com.wateen.shared.health.Nap
import com.wateen.shared.health.SleepConsistency
import com.wateen.shared.health.DaySummary
import com.wateen.shared.health.Epoch
import com.wateen.shared.health.WorkoutDetector
import com.wateen.shared.health.HeartZones
import com.wateen.shared.health.SleepNight
import com.wateen.shared.imports.HealthExportDay
import com.wateen.shared.imports.WhoopImport
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.serialization.Serializable

// What Wateen Age is worked out from, a row a day (HealthspanData.swift).

/** A day's minutes in zones 1-3 and 4-5 during activities, as WHOOP Age counts them. [stamp] changes when more of the day's records arrive. */
@Serializable
data class ZoneSpan(val day: Moment, val low: Double, val high: Double, val maxHR: Double?, val stamp: String = "") {
    companion object {
        /** Opens the stamp of minutes counted in activities only. Those before it (29 Dec 2026) covered the whole day. */
        const val RULE = "activity"
        /** [logged]: activities added by hand. Null under 600 readings. */
        fun of(day: Moment, records: List<BandRecord>, zones: HeartZones, stamp: String = "", age: Int = 30, female: Boolean = false, logged: List<ClosedRange<Moment>> = emptyList()): ZoneSpan? {
            val r = records.filter { it.bpm != null }.sortedBy { it.time.t }
            if (r.size < 600) return null
            val active = WorkoutDetector.detect(Epoch.build(r), zones.restingHR, age, female, zones = zones).map { it.start..it.end } + logged
            var low = 0.0; var high = 0.0
            for (i in 1 until r.size) {
                val dt = minOf(10.0, r[i].time.since(r[i - 1].time))
                val z = zones.zone(r[i - 1].bpm!!.toDouble())
                if (dt > 0 && z != null && active.any { r[i - 1].time in it }) { if (z <= 2) low += dt else high += dt }
            }
            // The highest held for 5 readings, so one odd reading doesn't count.
            val top = (0..r.size - 5).maxOf { i -> (i until i + 5).minOf { r[it].bpm!! } }
            return ZoneSpan(day, low / 60, high / 60, top.toDouble(), stamp)
        }
    }
}

/** Wateen Age as it stood at the end of one week, with the last 30 days' averages then and the six months'. It shows for the week after. */
data class AgeWeek(val end: Moment, val age: WateenAgeResult, val recent: HealthspanAverages, val average: HealthspanAverages) {
    /** The Sunday it shows from. */
    fun shownFrom(cal: Cal): Moment = WateenAge.lastUpdate(end + 1.0, cal) + 1.0
}

/** Everything the Wateen Age page shows. */
class Healthspan(val age: WateenAgeResult?, val vo2: VO2Estimate?, val averages: HealthspanAverages, val weeks: List<AgeWeek>, val profile: HealthspanProfile, val now: Moment) {
    companion object {
        /** How many days back it looks. */
        const val DAYS = 181
        // WHOOP's list of what counts as strength activity (white paper, table 1), its Strength Trainer and other names for the same.
        private val strengthWords = listOf("weightlifting", "powerlifting", "strength", "functional", "crossfit", "calisthenics", "resistance", "gym", "olympic", "kettlebell", "bodybuilding",
            "barre", "pilates", "yoga", "barry", "f45", "box fitness", "hiit", "baby wearing", "toddler wearing", "babywearing", "ruck", "solidcore",
            "رفع", "قوة", "حديد", "مقاومة", "جيم", "يوغا", "بيلاتس")
        private val strengthTypes = setOf("gym", "powerlifting", "functional", "crossfit", "calisthenics", "core", "pilates", "yoga", "hiit")
        /** [type]: Wateen's own activity type, so a renamed session still counts. */
        fun isStrength(name: String, type: String? = null) = type in strengthTypes || name.lowercase().let { n -> strengthWords.any { it in n } }

        /** [strength]: minutes by day of what was added by hand. A recorded day without any counts as 0, as WHOOP has it. */
        fun days(nights: List<SleepNight>, summaries: List<DaySummary>, zones: List<ZoneSpan>, strength: Map<Moment, Double>, from: Moment, cal: Cal, whoop: WhoopImport? = null, apple: List<HealthExportDay> = emptyList(), naps: (SleepNight) -> List<Nap> = { emptyList() }): List<HealthspanDay> {
            val map = HashMap<Double, HealthspanDay>()
            fun add(d: HealthspanDay) { val k = cal.startOfDay(d.day); val row = d.copy(day = k); map[k.t] = map[k.t]?.merged(row) ?: row }
            for (n in nights) if (n.outOfBed >= from) add(HealthspanDay(n.outOfBed, n.asleepMinutes / 60, n.fellAsleep, n.outOfBed,
                consistency = SleepConsistency.percent(n, nights.filter { it.outOfBed <= n.inBed }.sortedBy { it.outOfBed.t }.takeLast(8), naps(n)), restingHR = n.restingHR))
            for (d in summaries) if (d.day >= from) add(HealthspanDay(d.day, steps = d.steps?.toDouble()))
            for (z in zones) if (z.day >= from) z.stamp.startsWith(ZoneSpan.RULE).let { counted -> add(HealthspanDay(z.day, zoneLowMin = z.low.takeIf { counted }, zoneHighMin = z.high.takeIf { counted }, maxHR = z.maxHR)) }
            // The WHOOP export fills what the band has no reading for.
            val workouts = whoop?.workouts.orEmpty().groupBy { cal.startOfDay(it.start).t }
            for (d in whoop?.days.orEmpty()) if (d.cycleStart >= from) {
                val done = workouts[cal.startOfDay(d.cycleStart).t].orEmpty()
                add(HealthspanDay(d.wakeOnset ?: d.cycleStart, d.asleepMin?.let { it / 60 }, d.sleepOnset, d.wakeOnset, d.sleepConsistency, restingHR = d.restingHR,
                    zoneLowMin = done.sumOf { it.zoneMinutes.orEmpty().take(3).sum() }, zoneHighMin = done.sumOf { it.zoneMinutes.orEmpty().drop(3).sum() },
                    maxHR = (done.map { it.maxHR } + d.maxHR).filterNotNull().maxOrNull()))
            }
            for (d in apple) if (d.day >= from) add(HealthspanDay(d.day, restingHR = d.restingHR, steps = d.steps))
            val byDay = HashMap<Double, Double>()
            strength.forEach { (day, minutes) -> byDay[day.t] = minutes }
            for ((day, all) in workouts) byDay[day] = (byDay[day] ?: 0.0) + all.filter { isStrength(it.name) }.sumOf { it.durationMin ?: 0.0 }
            return map.values.map { it.copy(strengthMin = byDay[it.day.t] ?: 0.0) }.sortedBy { it.day.t }
        }

        /** Worked out once a week, on Sunday, as WHOOP Age is. An age that has only just unlocked doesn't wait for it. */
        fun of(days: List<HealthspanDay>, p: HealthspanProfile, now: Moment, refs: List<VO2Reference>, cal: Cal): Healthspan {
            val vo2 = WateenAge.compute(days, p, now, refs, cal).second
            fun at(end: Moment, refs: List<VO2Reference>): AgeWeek? = WateenAge.compute(days, p, end, refs, cal).let { (a, v) ->
                a?.let { AgeWeek(end, it, WateenAge.averages(days, end, 30, p, v, cal), WateenAge.averages(days, end, 180, p, v, cal)) }
            }
            // A number typed in this week counts straight away.
            fun held(end: Moment) = refs.map { if (it.date > end) it.copy(date = end) else it }
            val sunday = WateenAge.lastUpdate(now, cal)
            val first = at(sunday, held(sunday)) ?: at(now, refs) ?: return Healthspan(null, vo2, WateenAge.averages(days, now, 180, p, vo2, cal), emptyList(), p, now)
            // This week and up to eight before it, stopping where there wasn't enough data yet.
            val weeks = mutableListOf(first)
            for (back in 1..8) cal.addingDays(sunday, -7 * back).let { end -> at(end, refs.filter { it.date <= end }) }?.let { weeks += it } ?: break
            return Healthspan(first.age, vo2, first.average, weeks, p.on(first.end), now)
        }
    }
}
