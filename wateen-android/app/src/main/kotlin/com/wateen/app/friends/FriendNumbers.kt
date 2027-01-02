package com.wateen.app.friends

import com.wateen.app.pages.Activities
import com.wateen.app.pages.ActivityType
import com.wateen.app.pages.ManualActivity
import com.wateen.app.pages.TrendSource
import com.wateen.shared.cycle.CycleModel
import com.wateen.shared.friends.*
import com.wateen.shared.health.*
import com.wateen.shared.intake.IntakeEntry
import com.wateen.shared.journal.Habit
import com.wateen.shared.journal.JournalEntry
import com.wateen.shared.labs.LabReport
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import com.wateen.shared.time.roundedInt
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything a pack could hold, before each friend's choice is applied (FriendNumbers.swift). The numbers are the ones your own pages show. */
class FriendNumbers(
    private val now: Moment, private val today: Today, private val trends: TrendSource, private val nights: List<SleepNight>, private val activities: Activities, private val types: List<ActivityType>,
    private val journal: List<JournalEntry>, private val habits: List<Habit>, private val entries: List<IntakeEntry>, private val cycle: CycleModel?, private val labs: List<LabReport>,
    private val name: String, private val age: Double?, private val weight: Double?, /** Average stress by day. */ private val stress: Map<String, Double>,
    /** What you hid from yourself isn't sent either. */ private val hideRecovery: Boolean = false, private val cal: Cal = Cal(),
) {
    private fun Double?.whole() = this?.roundedInt()
    private fun List<IntakeEntry>.sum(of: (IntakeEntry) -> Double?) = if (isEmpty()) null else sumOf { of(it) ?: 0.0 }.roundedInt()

    suspend fun pack(days: Int): FriendNumbersNow {
        val label = cal.startOfDay(today.day.label); val first = cal.startOfDay(label, -(days - 1))
        suspend fun by(m: TrendMetric) = trends.series(m, days + 1, now).associate { cal.startOfDay(it.day) to it.value }
        val score = if (hideRecovery) emptyMap() else by(TrendMetric.SLEEP_SCORE); val recovery = if (hideRecovery) emptyMap() else by(TrendMetric.RECOVERY)
        val strain = by(TrendMetric.STRAIN); val hrv = by(TrendMetric.HRV); val resting = by(TrendMetric.RESTING_HR); val steps = by(TrendMetric.STEPS); val burned = by(TrendMetric.CALORIES)
        val slept = nights.filter { it.outOfBed >= first }.associateBy { cal.startOfDay(it.outOfBed) }
        val journals = journal.associateBy { cal.startOfDay(it.day) }; val intake = entries.filter { it.date >= first }.groupBy { cal.startOfDay(it.date) }
        val moves = moves(first).groupBy({ it.first }, { it.second })
        // The night that ended this morning is calendar today's, even before the day's label moves on.
        val end = maxOf(label, cal.startOfDay(today.night?.outOfBed ?: label))
        val out = generateSequence(first) { cal.startOfDay(it, 1) }.takeWhile { it <= end }.map { d ->
            val n = slept[d]; val live = d == label; val eaten = intake[d].orEmpty(); val meals = eaten.filter { it.kind == IntakeEntry.MEAL }
            FriendDay(
                day = key(d), sleepScore = score[d].whole()?.coerceIn(0, 100), asleep = n?.asleepMinutes.whole(), awake = n?.minutes?.get(SleepStage.AWAKE).whole(), light = n?.minutes?.get(SleepStage.LIGHT).whole(),
                deep = n?.minutes?.get(SleepStage.DEEP).whole(), rem = n?.minutes?.get(SleepStage.REM).whole(), bed = n?.inBed?.let(::clock), wake = n?.outOfBed?.let(::clock),
                recovery = (if (live && !hideRecovery) today.recovery?.score else null) ?: recovery[d].whole(), strain = ((if (live) today.strain?.strain else null) ?: strain[d])?.let { (it * 10).roundedInt() / 10.0 }, activities = moves[d]?.sortedBy { it.at },
                hrv = hrv[d].whole(), restingHR = resting[d].whole(), stress = (if (live) today.stress?.points?.mapNotNull { it.value }?.ifEmpty { null }?.average() else stress[key(d)])?.let { (it * 10).roundedInt() / 10.0 },
                steps = (if (live) today.steps else null) ?: steps[d].whole(), burned = (if (live) today.burn?.totalKcal.whole() else null) ?: burned[d].whole(),
                journal = journals[d]?.answers?.toSortedMap()?.map { (id, a) -> FriendAnswer(habits.firstOrNull { it.id == id }?.title ?: id, a.yes) }?.ifEmpty { null },
                eaten = meals.sum { it.amount }, protein = meals.sum { it.protein }, carbs = meals.sum { it.carbs }, fat = meals.sum { it.fat },
                water = eaten.filter { it.kind == IntakeEntry.WATER }.sum { it.amount }, caffeine = eaten.filter { it.kind == IntakeEntry.CAFFEINE }.sum { it.amount },
                cycleDay = cycle?.day(d), cyclePhase = cycle?.phase(d)?.name?.lowercase(), weight = weight.takeIf { live },
            )
        }.toList()
        // The newest of each result.
        val results = labs.sortedBy { it.date.t }.flatMap { r -> r.markers.map { it.name to FriendLab(it.name, it.value, it.unit, key(r.date)) } }.toMap().values.sortedBy { it.id }
        val awake = today.asleepNow?.let { n -> FriendNow(n.asleep, n.since?.let { it.t * 1000 }, n.at.t * 1000) }
        return FriendNumbersNow(FriendPack(name = name, age = age, labs = results.ifEmpty { null }, days = out, now = awake, alerts = Alerts.of(today, now, hideRecovery, cal).ifEmpty { null }), key(end))
    }

    /** What you added, and what the band found without it. */
    private fun moves(first: Moment): List<Pair<Moment, FriendActivity>> {
        fun of(type: String?, name: String?, at: Moment, minutes: Double, strain: Double?): Pair<Moment, FriendActivity> {
            val t = types.firstOrNull { it.id == type }
            return cal.startOfDay(at) to FriendActivity(t?.id ?: "other", name?.ifEmpty { null } ?: t?.name ?: "Activity", clock(at), minutes.roundedInt(), strain?.let { (it * 10).roundedInt() / 10.0 })
        }
        val added = activities.manual.all.filter { it.start >= first }; val names = activities.names.all.associateBy { it.minute }
        fun covered(from: Moment, to: Moment) = added.any { a: ManualActivity -> val end = a.start + a.minutes * 60; a.minutes > 0 && minOf(end.t, to.t) - maxOf(a.start.t, from.t) > to.since(from) / 2 }
        val live = today.workouts.associateBy { (it.start.t / 60).toLong() }
        return added.map { a -> of(a.type, a.name.takeIf { n -> types.none { it.name == n } || a.type == null }, a.start, a.minutes, a.strain) } +
            activities.log.all.filter { it.start >= first && !covered(it.start, it.start + it.minutes * 60) }.map { l ->
                val minute = (l.start.t / 60).toLong(); val said = names[minute]
                of(said?.type ?: live[minute]?.let(Activities::guess)?.takeIf { it != "other" }, said?.name, l.start, l.minutes, l.strain)
            }
    }

    companion object {
        private fun at(m: Moment, form: DateTimeFormatter) = form.format(Instant.ofEpochMilli((m.t * 1000).toLong()).atZone(ZoneId.systemDefault()))
        private val days = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.ROOT); private val hours = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)
        /** "yyyy-MM-dd" here. */
        fun key(m: Moment): String = at(m, days)
        fun clock(m: Moment): String = at(m, hours)
    }
}
