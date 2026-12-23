package com.wateen.shared.health

import com.wateen.shared.cycle.CycleModel
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import com.wateen.shared.time.rounded
import kotlinx.serialization.Serializable

// Port of BandInsights.compute: the band's saved records become last night's sleep, recovery and today's strain.

/** About the person. The starting values are the iPhone's, used until they say otherwise. */
data class Person(
    val age: Int, val female: Boolean = false, val weightKg: Double = 75.0, val heightCm: Double = 175.0, val sleepNeed: Double = 8.0,
    val maxHR: Double? = null, val highestSeen: Double? = null, val zoneBounds: List<Double>? = null, val cycle: CycleModel? = null,
) {
    fun zones(resting: Double, highest: Double?) = HeartZones(resting.rounded(), HeartZones.maxHR(age, maxHR, highest), zoneBounds)
}

/** Everything Home shows about today. Null means there's no reading. */
@Serializable
data class Today(
    val at: Moment, val day: TrackingDay.Span,
    val night: SleepNight?, val sleep: SleepScore?, val lastNeed: NightNeed?, val tonightNeed: Double?,
    val recovery: RecoveryScore?, val baseline: Baseline, val strain: StrainScore?, val zones: HeartZones,
    val steps: Int?, val burn: EnergyBurn?, val stress: StressDay?, val nap: Nap?, val workouts: List<DetectedWorkout>,
    val nights: List<SleepNight>, val days: List<DaySummary>, val zoneDays: List<ZoneDay>, val health: HealthCheck?,
    /** The highest heart rate held for 2 minutes so far, to remember. */
    val highestSeen: Double?,
) {
    /** Nights still needed before Recovery has a baseline (3 with HRV and 3 with resting HR). */
    val nightsLeft: Int get() = if (baseline.isReady) 0 else maxOf(1, 3 - minOf(baseline.hrvNights, baseline.rhrNights))
    /** Without the saved lists, for the copy Home opens on; [filled] puts them back. */
    fun light() = copy(nights = emptyList(), days = emptyList(), zoneDays = emptyList())
    fun filled(store: DayStore) = copy(nights = store.nights(), days = store.days(), zoneDays = store.zones())
    /** Still the day at [now]: yesterday's numbers must never look like today's. */
    fun stillOn(now: Moment, nights: List<SleepNight>, cal: Cal) = at <= now && now.since(at) < 86400 && TrackingDay.current(now, nights, cal).label == day.label
    val sleepPercent: Int? get() = sleep?.score?.coerceIn(0, 100)

    /** The last 7 days, this one last. */
    fun week(cal: Cal): List<DaySummary> = (6 downTo 0).map { back ->
        val d = cal.startOfDay(day.label, -back)
        days.firstOrNull { cal.sameDay(it.day, d) } ?: DaySummary(d, null, null)
    }

    companion object {
        fun of(store: DayStore, naps: NapFinder, person: Person, now: Moment, cal: Cal): Today {
            val midnight = cal.startOfDay(now)
            // Last night is looked for from 6 PM yesterday. The day itself can start before that.
            val windowStart = midnight - 6 * 3600.0
            val records = store.records(minOf(windowStart, TrackingDay.current(now, store.nights(), cal).start), now)
            val all = Epoch.build(records)
            val epochs = all.filter { it.start >= windowStart }
            findNights(store, epochs, windowStart, midnight, cal)

            val history = store.nights()
            val span = TrackingDay.current(now, history, cal)
            // The sleep that started this day; none when the day fell back to the calendar.
            val night = TrackingDay.night(span.label, history, cal)?.takeIf { it.outOfBed <= now && it.fellAsleep <= span.start + 60.0 }
            val past = history.filter { n -> night == null || !cal.sameDay(n.outOfBed, night.outOfBed) }
            val baseline = if (person.cycle != null && night != null) Baseline.cycleAware(past, person.cycle, night.inBed).first else Baseline(past)
            val summaries = store.days()
            val strainOfDay = { d: Moment -> summaries.firstOrNull { cal.sameDay(it.day, d) }?.strain }
            val lastNeed = night?.let { NightNeed.of(it, history, person.sleepNeed, strainOfDay, naps, cal) }
            val recovery = night?.let { RecoveryScore.of(it, baseline, lastNeed!!.total, past.takeLast(4), cal = cal) }

            // Strain, steps, calories and activities count from falling asleep.
            val dayEpochs = all.filter { it.start >= span.start }
            val awake = dayEpochs.filter { it.start >= (night?.outOfBed ?: span.start) }
            val resting = night?.effortRestHR ?: baseline.effortRestingHR ?: 60.0
            val highest = highest(epochs, person.highestSeen)
            val zones = person.zones(baseline.effortRestingHR ?: resting, highest)
            val worn = dayEpochs.count { it.bpm != null } >= 20
            val strain = if (worn) StrainScore.of(dayEpochs, resting, person.age, person.female, zones) else null
            val hasSteps = dayEpochs.any { it.steps > 0 } || records.any { it.steps != null && it.time >= span.start }
            val steps = if (hasSteps) dayEpochs.sumOf { it.steps } else null
            val model = BurnModel.of(resting, zones.maxHR, person.age, person.female, person.weightKg, person.heightCm)
            val burn = if (worn) EnergyBurn.of(dayEpochs, now.since(span.start), model) else null
            val napsToday = if (night == null) emptyList() else NapDetector.finished(all.filter { it.start >= night.outOfBed + 1800.0 })
            val stress = baseline.lnRMSSD?.let { StressMonitor.day(awake, baseline.effortRestingHR ?: resting, it.mean) }

            // Long sleeps close to a longer one are naps, and come off tonight's need with today's.
            val split = MainSleep.split(history)
            val lastMain = split.mains.lastOrNull()
            val napped = split.naps.filter { s -> lastMain != null && s.inBed >= lastMain.outOfBed }
            val napsForNeed = if (napped.isEmpty() || lastMain == null) napsToday
                else naps.between(lastMain.outOfBed + 1800.0, napped.last().outOfBed, napped) + napsToday
            val tonightNeed = if (history.isEmpty()) null else NightNeed.lessNap(
                SleepNeed.hours(person.sleepNeed, strain?.strain, split.mains, naps.chain(split.mains, split.naps), cal, strainOfDay), napsForNeed.sumOf { it.minutes })

            val workouts = WorkoutDetector.detect(awake, resting, person.age, person.female, zones = zones)
            if (strain != null || recovery != null) store.save(DaySummary(span.label, strain?.strain, recovery?.score, steps = steps, kcal = burn?.totalKcal), cal)
            strain?.let { store.save(ZoneDay(span.label, it.zoneMinutes), cal) }

            val need = lastNeed?.total ?: tonightNeed ?: person.sleepNeed
            val vitals = Vital.Kind.entries.map { Vital.of(it, history, now, cal) }
            return Today(now, span, night, night?.let { SleepScore(it, history.takeLast(7).dropLast(1), need, cal = cal) }, lastNeed, tonightNeed,
                recovery, baseline, strain, zones, steps, burn, stress, napsToday.maxByOrNull { it.minutes }, workouts,
                history, store.days(), store.zones(), HealthCheck.of(night, history, baseline, vitals, cal), highest)
        }

        /** The longest sleep in the window, then any long sleep after it, each saved. */
        private fun findNights(store: DayStore, epochs: List<Epoch>, windowStart: Moment, midnight: Moment, cal: Cal) {
            val history = store.nights()
            var rest = epochs
            repeat(3) {
                var n = SleepAnalyzer.analyze(rest) ?: return
                val after = n.outOfBed + 1800.0
                rest = rest.filter { it.start >= after }
                if (n.outOfBed <= midnight - 3 * 3600.0) return@repeat
                // Cut by the window's start: read up to 6 more hours back for the whole sleep.
                var whole = false
                val cut = n.inBed <= windowStart + 60.0
                if (cut) {
                    val full = SleepAnalyzer.analyze(Epoch.build(store.records(windowStart - 6 * 3600.0, n.outOfBed + 1800.0)))
                    if (full != null && full.inBed < n.inBed && full.outOfBed > n.inBed && full.outOfBed >= n.outOfBed - 1800.0) { n = full; whole = true }
                }
                // Still cut: keep the whole one saved before.
                if (whole || !cut || history.none { it.inBed < windowStart && it.outOfBed > n.inBed }) store.save(n, cal)
            }
        }

        /** The highest heart rate held for 2 minutes (4 blocks), so one bad beat can't raise it. */
        private fun highest(epochs: List<Epoch>, seen: Double?): Double? {
            val top = epochs.windowed(4) { w -> if (w.all { it.bpm != null }) w.minOf { it.bpm!! } else null }.filterNotNull().maxOrNull()
            return if (top != null && top in 100.0..230.0 && top > (seen ?: 0.0)) top.rounded() else seen
        }
    }
}
