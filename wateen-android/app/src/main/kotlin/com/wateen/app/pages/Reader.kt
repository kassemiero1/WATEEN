package com.wateen.app.pages

import com.wateen.app.band.BandStore
import com.wateen.app.home.Insights
import com.wateen.app.settings.Choices
import com.wateen.shared.health.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** The heart rate activities and calories are measured from. */
val Today.effortRest get() = night?.effortRestHR ?: baseline.effortRestingHR ?: 60.0
fun Today.burnModel(p: Person) = BurnModel.of(effortRest, zones.maxHR, p.age, p.female, p.weightKg, p.heightCm)

/** Works out what the pages show, off the main thread. What takes long is remembered. */
class Reader(private val store: BandStore, private val insights: Insights, private val choices: Choices, private val activities: Activities) {
    private val naps = NapFinder(store)
    @Volatile private var lastPast: PastDay? = null
    /** Finished days' zones and workouts; [forget] when the band has sent more. */
    private val days = ConcurrentHashMap<List<Any?>, StrainDay>()
    fun forget() { days.clear(); lastPast = null }

    private fun noon(label: Moment) = label + 12 * 3600.0
    private val need get() = choices.sleepNeed

    suspend fun past(label: Moment): PastDay? = withContext(Dispatchers.Default) {
        lastPast?.takeIf { Cal().sameDay(it.span.label, label) } ?: insights.past(label, Moment.now())?.also { lastPast = it }
    }

    // Each page twice: at once from what is known, then with everything.

    fun sleep(t: Today, label: Moment?, past: PastDay?, now: Moment, detail: SleepDetail = SleepDetail()): SleepReading {
        val night = if (label == null) t.night else past?.night
        val parts = if (label == null) t.lastNeed else past?.need
        val prior = t.nights.filter { n -> night == null || n.outOfBed < night.outOfBed && n.outOfBed > night.outOfBed - 30 * 86400.0 }.takeLast(30)
        return SleepReading(now, label, night, if (label == null) t.sleep else past?.sleep, parts?.total ?: t.tonightNeed ?: need, parts, prior, detail, t.baseline.lnRMSSD != null, t.nightsLeft, t.baseline.skinTemp, if (label == null) t.nap else past?.nap)
    }
    suspend fun sleepWhole(t: Today, label: Moment?, now: Moment): SleepReading = withContext(Dispatchers.Default) {
        val r = sleep(t, label, label?.let { past(it) }, now)
        r.copy(detail = SleepDetail.load(store, naps, r.night, need, r.need, t.baseline.restingHR?.mean, t.baseline.lnRMSSD?.mean, label?.let(::noon) ?: now, Cal()))
    }

    private val emptyWeek get() = Cal().let { c -> Week((6 downTo 0).map { c.startOfDay(Moment.now(), -it) }, emptyMap(), emptyMap()) }

    fun recovery(t: Today, label: Moment?, past: PastDay?, week: Week = emptyWeek): RecoveryReading {
        val cal = Cal()
        return if (label != null) RecoveryReading(label, past?.night, past?.recovery, past?.sleepPercent, week)
        else RecoveryReading(null, t.night, t.recovery?.score, t.sleepPercent, week, yesterdayStrain = t.days.firstOrNull { cal.sameDay(it.day, cal.startOfDay(t.day.label, -1)) }?.strain, recovery = t.recovery, baseline = t.baseline, nightsLeft = t.nightsLeft)
    }
    suspend fun recoveryWhole(t: Today, label: Moment?, now: Moment) = withContext(Dispatchers.Default) {
        recovery(t, label, label?.let { past(it) }, Week.load(RecoveryReading.metrics, store, need, label?.let(::noon) ?: now, Cal()))
    }

    fun strain(t: Today, label: Moment?, past: PastDay?, now: Moment, week: Week = emptyWeek, history: List<StrainDay> = emptyList()): StrainReading {
        val person = insights.person(now)
        return if (label != null) StrainReading(now, label, past?.strain, past?.score, past?.recovery, past?.steps, past?.kcal, null, past?.workouts.orEmpty(), history, week, past?.zones ?: t.zones, t.baseline, person, t.strain?.zoneMinutes, t.workouts)
        else StrainReading(now, null, t.strain?.strain, t.strain, t.recovery?.score, t.steps, t.burn?.totalKcal, t.burn?.activeKcal, t.workouts, history, week, t.zones, t.baseline, person)
    }
    suspend fun strainWhole(t: Today, label: Moment?, now: Moment) = withContext(Dispatchers.Default) {
        strain(t, label, label?.let { past(it) }, now, Week.load(StrainReading.metrics, store, need, now, Cal()), before(t, 30, now))
    }

    /** The [count] days before the day of [after], oldest first. */
    private fun before(t: Today, count: Int, after: Moment): List<StrainDay> {
        val cal = Cal(); val person = insights.person(after); val rest = t.effortRest
        val settled = cal.startOfDay(Moment.now(), -1)
        return (count downTo 1).map { back ->
            val next = cal.startOfDay(after, 1 - back); val day = cal.startOfDay(after, -back)
            fun read() = StrainDay.before(next, 1, store, rest, person, t.zones, cal).first()
            if (day >= settled) read() else days.getOrPut(listOf(day, rest, t.zones.lowerBounds, t.zones.maxHR, person.age, person.female)) { read() }
        }
    }

    /** A detected activity of today or an earlier day, by when it started. */
    suspend fun workout(t: Today, start: Moment): Pair<DetectedWorkout, HeartZones>? {
        fun List<DetectedWorkout>.at() = firstOrNull { kotlin.math.abs(it.start.since(start)) < 1 }
        t.workouts.at()?.let { return it to t.zones }
        val cal = Cal()
        // After midnight, the day before may still hold it.
        for (label in listOf(cal.startOfDay(start), cal.startOfDay(start, -1))) past(label)?.let { p -> p.workouts.at()?.let { return it to p.zones } }
        return null
    }
    suspend fun stats(t: Today, w: DetectedWorkout, zones: HeartZones): ActivityStats = withContext(Dispatchers.Default) {
        val e = Epoch.build(store.records(w.start, w.end))
        val model = t.burnModel(insights.person(Moment.now()))
        activities.note(listOf(logged(w, e, zones, model)))
        ActivityStats.of(w, e, zones, model, activities.month(w.start))
    }
    /** Today's activities, kept to set the next ones against. */
    fun note(t: Today) {
        val model = t.burnModel(insights.person(t.at))
        activities.note(t.workouts.map { logged(it, Epoch.build(store.records(it.start, it.end)), t.zones, model) }, (t.night?.outOfBed ?: t.day.start).t..t.at.t)
    }

    /** Null without enough heart rate. */
    suspend fun strainOf(start: Moment, minutes: Double): Double? = withContext(Dispatchers.Default) {
        val t = insights.today.value ?: return@withContext null
        val p = insights.person(start)
        val e = Epoch.build(store.records(start, start + minutes * 60))
        if (e.count { it.bpm != null } < 5) null else StrainScore.of(e, t.effortRest, p.age, p.female, t.zones).strain
    }
    fun meter(): WorkoutMeter {
        val now = Moment.now(); val p = insights.person(now); val t = insights.today.value
        val rest = t?.effortRest ?: 60.0; val zones = t?.zones ?: p.zones(rest, p.highestSeen)
        return WorkoutMeter(zones, rest, p.female, BurnModel.of(rest, zones.maxHR, p.age, p.female, p.weightKg, p.heightCm))
    }

    fun trends(t: Today): TrendSource = object : TrendSource {
        override val now = Moment.now(); override val baseline = t.baseline; override val zones = t.zones
        override suspend fun series(m: TrendMetric, days: Int, end: Moment) = withContext(Dispatchers.Default) { Trends.series(m, store, need, days, end, Cal()) }
        override suspend fun strainDays(count: Int, after: Moment) = withContext(Dispatchers.Default) {
            val cal = Cal()
            before(t, count, after).map { d -> if (cal.sameDay(d.day, now)) StrainDay(d.day, t.strain?.zoneMinutes, t.workouts) else d }
        }
    }
}
