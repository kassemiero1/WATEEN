package com.wateen.shared.health

import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment

/** One earlier day from what was saved that day. A number with nothing saved stays empty. Port of DayHistory.swift, without WHOOP imports. */
data class PastDay(
    val span: TrackingDay.Span, val night: SleepNight?, val sleep: SleepScore?, val need: NightNeed?, val recovery: Int?, val strain: Double?,
    val workouts: List<DetectedWorkout>, val nap: Nap?, val steps: Int?, val kcal: Double?, val zones: HeartZones,
    /** The band recorded heart rate that day. */
    val measured: Boolean,
    val score: StrainScore? = null,
) {
    val sleepPercent: Int? get() = sleep?.score?.coerceIn(0, 100)

    companion object {
        /** null for days still to come. */
        fun of(store: DayStore, naps: NapFinder, person: Person, label: Moment, now: Moment, cal: Cal): PastDay? {
            val nights = store.nights().sortedBy { it.outOfBed.t }
            val span = TrackingDay.span(label, nights, cal, now) ?: return null
            val end = span.until(now)
            val night = TrackingDay.night(span.label, nights, cal)
            val before = nights.filter { it.outOfBed < (night?.outOfBed ?: span.start) }
            val baseline = Baseline(before)
            val days = store.days()
            val saved = days.firstOrNull { cal.sameDay(it.day, span.label) }
            val need = night?.let { n -> NightNeed.of(n, nights, person.sleepNeed, { d -> days.firstOrNull { cal.sameDay(it.day, d) }?.strain }, naps, cal) }
            val sleep = night?.let { SleepScore(it, before.filter { n -> !n.isImported && !n.lowQuality }.takeLast(4), need!!.total, cal = cal) }
            val recovery = night?.let { RecoveryScore.of(it, baseline, need!!.total, before.takeLast(4), cal = cal) }

            val epochs = Epoch.build(store.records(span.start, end))
            val measured = epochs.count { it.bpm != null } >= 20
            val resting = night?.effortRestHR ?: baseline.effortRestingHR ?: 60.0
            val zones = person.zones(baseline.effortRestingHR ?: resting, person.highestSeen)
            val strain = if (measured) StrainScore.of(epochs, resting, person.age, person.female, zones) else null
            val awake = epochs.filter { it.start >= (night?.outOfBed ?: span.start) }
            val workouts = if (measured) WorkoutDetector.detect(awake, resting, person.age, person.female, zones = zones) else emptyList()
            val since = night?.let { n -> epochs.filter { it.start >= n.outOfBed + 1800.0 } }.orEmpty()
            val nap = (if (span.end == null) NapDetector.finished(since) else NapDetector.all(since)).maxByOrNull { it.minutes }
            val burn = if (measured) EnergyBurn.of(epochs, end.since(span.start), BurnModel.of(resting, zones.maxHR, person.age, person.female, person.weightKg, person.heightCm)) else null
            return PastDay(span, night, sleep, need, saved?.recovery ?: recovery?.score, strain?.strain ?: saved?.strain, workouts, nap,
                if (epochs.any { it.steps > 0 }) epochs.sumOf { it.steps } else saved?.steps, burn?.totalKcal ?: saved?.kcal, zones, measured, strain)
        }
    }
}
