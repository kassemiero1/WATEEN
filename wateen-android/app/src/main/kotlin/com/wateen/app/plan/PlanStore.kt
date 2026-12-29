package com.wateen.app.plan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import com.wateen.app.design.*
import com.wateen.app.pages.*
import com.wateen.shared.age.HealthspanDay
import com.wateen.shared.health.TrendMetric
import com.wateen.shared.intake.IntakeEntry
import com.wateen.shared.journal.Habit
import com.wateen.shared.journal.JournalEntry
import com.wateen.shared.plan.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.crypto.SecretKey

/**
 * My Plan's data (PlanStore.swift). Only the plan itself is saved. What was reached is read each time from the nights,
 * steps, activities, meals and journal that are already there.
 */
class PlanStore(folder: File, key: () -> SecretKey, log: (String) -> Unit, failed: () -> Unit = {}) {
    private val saved = Kept(File(folder, "plan.sealed"), WeekPlan.serializer(), key, log, failed)
    val plan: WeekPlan? get() = saved.all.firstOrNull()
    /** Null until the days are read. */
    var progress by mutableStateOf<PlanProgress?>(null); private set
    var days by mutableStateOf(emptyList<PlanDay>()); private set
    /** The last 30 days, for choosing a plan (weekly times: per week). Null until read. */
    var before by mutableStateOf<Map<PlanMetric, Double>?>(null); private set
    /** The seventh night is in, or can't be waited for any longer. */
    var over by mutableStateOf(false); private set

    fun load() = saved.load()

    fun save(p: WeekPlan?, cal: Cal = Cal()) {
        if (!saved.change { listOfNotNull(p) }) return
        over = false; progress = p?.let { it.progress(days, it.dayIndex(Moment.now(), cal)) }
    }

    /** Starts today. */
    fun start(kind: PlanKind, goals: List<PlanGoal>, cal: Cal = Cal()) { days = emptyList(); save(WeekPlan(kind, cal.startOfDay(Moment.now()), goals = goals), cal) }

    /** The same plan for another week, a step up where it was met. */
    fun again(levels: PlanLevels, cal: Cal = Cal()) {
        val next = plan?.next(progress ?: return, cal.startOfDay(Moment.now()), levels) ?: return
        days = emptyList(); save(next, cal)
    }

    /** The journal asks about these while the plan runs, chosen there or not. The seventh day is asked about the morning after. */
    fun habits(now: Moment = Moment.now(), cal: Cal = Cal()): List<String> =
        plan?.takeIf { it.dayIndex(now, cal) <= WeekPlan.LENGTH }?.goals.orEmpty().filter { it.kind == GoalKind.HABIT }.map { it.key }

    /** [choosing]: the last 30 days too, for a plan's first numbers. */
    suspend fun refresh(source: PlanSource, choosing: Boolean = false) {
        val plan = plan
        if (plan == null && !choosing) return
        val (read, usual) = withContext(Dispatchers.Default) { plan?.let { source.days(it) }.orEmpty() to if (choosing) source.before() else null }
        // Another plan was started meanwhile: its own refresh follows.
        if (plan != this.plan) return
        usual?.let { before = it }
        if (plan == null) return
        val index = plan.dayIndex(source.now, source.cal)
        val slept = source.lastNight?.let { source.cal.sameDay(it, source.now) } ?: false
        days = read; progress = plan.progress(read, index)
        over = plan.isOver(source.now, slept, source.cal)
    }

    /** For the pictures and tests. */
    internal fun show(p: WeekPlan?, read: List<PlanDay>, today: Int, ended: Boolean, usual: Map<PlanMetric, Double>?) {
        saved.change { listOfNotNull(p) }; days = read; progress = p?.progress(read, today); over = ended; before = usual
    }
}

val LocalPlans = staticCompositionLocalOf<PlanStore> { error("no plans") }

/** Reads a plan's days from what is stored. [lastNight]: when it ended. [life]: Wateen Age's days, only when a weekly time is asked for. */
class PlanSource(
    val now: Moment, val cal: Cal, private val trends: TrendSource, private val steps: Int?, val lastNight: Moment?, private val meals: List<IntakeEntry>, private val journal: List<JournalEntry>,
    private val activities: Activities, private val types: List<ActivityType>, private val words: Words, private val life: suspend () -> List<HealthspanDay>,
) {
    private val today = cal.startOfDay(now)
    private var lived: List<HealthspanDay>? = null
    private suspend fun lived() = lived ?: life().also { lived = it }

    /** By the day it counts for: a night belongs to the day before it. */
    private suspend fun values(m: PlanMetric, count: Int): Map<Moment, Double> {
        suspend fun series(t: TrendMetric, back: Int = 0) = trends.series(t, count, now).associate { cal.startOfDay(it.day, back) to it.value }
        suspend fun each(v: (HealthspanDay) -> Double?) = lived().mapNotNull { d -> v(d)?.let { cal.startOfDay(d.day) to it } }.toMap()
        return when (m) {
            PlanMetric.SLEEP_CONSISTENCY -> series(TrendMetric.CONSISTENCY, -1)
            PlanMetric.SLEEP_PERFORMANCE -> series(TrendMetric.SLEEP_SCORE, -1)
            PlanMetric.SLEEP_TIME -> series(TrendMetric.SLEEP_HOURS, -1).mapValues { it.value * 60 }
            PlanMetric.STEPS -> series(TrendMetric.STEPS).let { s -> steps?.let { s + (today to maxOf(it.toDouble(), s[today] ?: 0.0)) } ?: s }
            PlanMetric.PROTEIN -> meals.filter { it.kind == IntakeEntry.MEAL }.groupBy { cal.startOfDay(it.date) }.mapValues { (_, all) -> all.sumOf { it.protein ?: 0.0 } }
            PlanMetric.ZONES_LOW -> each { it.zoneLowMin }
            PlanMetric.ZONES_HIGH -> each { it.zoneHighMin }
            PlanMetric.STRENGTH -> each { it.strengthMin }
        }
    }

    suspend fun days(plan: WeekPlan): List<PlanDay> {
        val length = maxOf(1, cal.daysBetween(plan.start, today) + 2)
        val read = plan.goals.mapNotNull { it.metric }.toSet().associateWith { values(it, length) }
        val answers = journal.associate { e -> cal.startOfDay(e.day) to e.answers.mapValues { it.value.yes } }
        val sessions = sessions(plan.start)
        return List(WeekPlan.LENGTH) { cal.startOfDay(plan.start, it) }.map { d ->
            PlanDay(read.mapNotNull { (m, v) -> v[d]?.let { m to it } }.toMap(), answers[d].orEmpty(), sessions[d].orEmpty())
        }
    }

    /** Logged activities, and found ones whose type was confirmed or named. */
    private fun sessions(since: Moment): Map<Moment, Map<String, Int>> {
        val names = activities.names.all.associateBy { it.minute }
        fun named(n: String?) = types.firstOrNull { it.name == n || words.tr(it.name) == n }?.id
        val done = activities.manual.all.map { it.start to (types.firstOrNull { t -> t.id == it.type }?.id ?: named(it.name)) } +
            activities.log.all.map { l -> l.start to names[(l.start.t / 60).toLong()]?.let { it.type ?: named(it.name) } }
        return done.filter { it.first >= since && it.second != null }.groupBy { cal.startOfDay(it.first) }.mapValues { (_, all) -> all.groupingBy { it.second!! }.eachCount() }
    }

    suspend fun before(): Map<PlanMetric, Double> {
        val from = cal.startOfDay(today, -30)
        return PlanMetric.entries.mapNotNull { m ->
            // Today is still going.
            val v = values(m, 32).filter { it.key >= from && it.key < today && (m != PlanMetric.PROTEIN || it.value > 0) }.values
            if (v.size < 3) null else m to v.average() * if (m.weekly) 7 else 1
        }.toMap()
    }
}

// Words

/** What a plan's lines are made with. [habits]: the person's own too. */
class PlanWords(val w: Words, private val types: List<ActivityType>, private val habits: List<Habit>) {
    fun type(id: String) = types.firstOrNull { it.id == id }
    /** In English, before it is translated. */
    fun name(g: PlanGoal): String = when (g.kind) {
        GoalKind.METRIC -> g.metric?.title ?: g.key
        GoalKind.HABIT -> PlanHabit.find(g.key)?.title ?: habits.firstOrNull { it.id == g.key }?.title ?: g.key
        GoalKind.ACTIVITY -> type(g.key)?.name ?: g.key
    }
    fun title(g: PlanGoal): String = w.tr(name(g))
    fun icon(g: PlanGoal): Icon = when (g.kind) {
        GoalKind.METRIC -> g.metric?.icon ?: Icon.TARGET
        GoalKind.HABIT -> if (g.avoid) Icon.NO_ENTRY else Icon.CHECK_CIRCLE
        GoalKind.ACTIVITY -> iconOf(type(g.key)?.symbol ?: "")
    }
    fun value(m: PlanMetric, v: Double): String = when (m) {
        PlanMetric.SLEEP_CONSISTENCY, PlanMetric.SLEEP_PERFORMANCE -> percent(v)
        PlanMetric.STEPS -> grouped(v)
        PlanMetric.PROTEIN -> w.tr("%lld g", v.let(Math::round).toInt())
        PlanMetric.SLEEP_TIME, PlanMetric.ZONES_LOW, PlanMetric.ZONES_HIGH, PlanMetric.STRENGTH -> duration(v, w.arabic)
    }
    /** "Sleep consistency 50%+", for Home. */
    fun short(g: PlanGoal): String = g.metric?.let { w.tr("%@ %@+", title(g), value(it, g.target)) } ?: title(g)

    /** "50% or more · 3 of 7", "35m of 1h", "2 of 3 days". */
    fun line(p: GoalProgress): String {
        val got = p.got.toInt(); val need = p.need.toInt()
        return when (p.goal.kind) {
            GoalKind.METRIC -> p.goal.metric?.let { m -> if (m.weekly) w.tr("%@ of %@", value(m, p.got), value(m, p.need)) else w.tr("%@ or more", value(m, p.goal.target)) + " · " + w.tr("%lld of %lld", got, need) } ?: ""
            GoalKind.HABIT -> w.tr("%lld of %lld days", got, need)
            GoalKind.ACTIVITY -> w.tr("%lld of %lld times", got, need)
        }
    }
    /** Inside Home's small ring. */
    fun ring(p: GoalProgress) = if (p.goal.metric?.weekly == true) percent(p.share * 100) else "${p.got.toInt()}/${p.need.toInt()}"
    /** How it went, for the finished week. */
    fun result(p: GoalProgress) = when (p.goal.kind) {
        GoalKind.METRIC -> p.average?.let { a -> p.goal.metric?.let { value(it, a) } } ?: "—"
        GoalKind.HABIT -> w.tr("%lld days", p.got.toInt())
        GoalKind.ACTIVITY -> w.tr("%lld times", p.got.toInt())
    }
    fun mood(p: PlanProgress) = w.tr(if (p.today >= WeekPlan.LENGTH) "Last night still counts." else when (p.mood) {
        PlanMood.STARTING -> "Your week starts now."; PlanMood.ON_TRACK -> "You're on track."; PlanMood.BEHIND -> "A little behind, and there's still time."
    })
    fun left(p: PlanProgress) = if (p.left == 0) w.tr("Waiting for last night") else if (p.left == 1) w.tr("Last day") else w.tr("%lld days left", p.left)
    /** [bed]: tonight's bedtime. */
    fun tip(t: PlanTip, bed: Moment): String? = when (t) {
        PlanTip.None -> null
        is PlanTip.Sleep -> w.tr(if (t.goals == 1) "Be in bed by %@ tonight to help your sleep goal." else "Be in bed by %@ tonight to help your sleep goals.", timeText(bed, w.arabic))
        is PlanTip.Left -> when (t.metric) {
            PlanMetric.STEPS -> w.tr("Walk %@ more steps to meet today's goal.", value(t.metric, t.amount))
            PlanMetric.PROTEIN -> w.tr("Eat %@ more protein to meet today's goal.", value(t.metric, t.amount))
            else -> w.tr("%@: %@ left this week.", w.tr(t.metric.title), value(t.metric, t.amount))
        }
        is PlanTip.Habit -> w.tr("Today: %@.", title(PlanGoal(GoalKind.HABIT, t.id)))
        is PlanTip.Activity -> w.tr("%@: %lld times left this week.", title(PlanGoal(GoalKind.ACTIVITY, t.type)), t.times)
    }

    /** This week's plan and how each goal is going, for Coach. */
    fun facts(plan: WeekPlan, p: PlanProgress, over: Boolean): String {
        val goals = p.goals.joinToString("; ") { r ->
            val g = r.goal; val m = g.metric; val got = r.got.toInt(); val need = r.need.toInt()
            when (g.kind) {
                GoalKind.METRIC -> if (m?.weekly == true) "${name(g)} $got of $need min this week" else "${name(g)} ${g.target.toInt()}${if (m == PlanMetric.SLEEP_TIME) " min" else ""} or more a day, met on $got of $need days"
                GoalKind.HABIT -> "${name(g)}, $got of $need days"
                GoalKind.ACTIVITY -> "${name(g)}, $got of $need times"
            }
        }
        return "Their plan for the week, \"${plan.kind.title}\" (${if (over) "finished" else "day ${minOf(p.today + 1, WeekPlan.LENGTH)} of 7"}, ${p.percent}% done): $goals."
    }
}

val planGreen = Tone(0x0B9A5E, 0x19EC8A)
val planOrange = Tone(0xC46A00, 0xFFA640)

val PlanKind.title get() = when (this) {
    PlanKind.YOUNGER_AGE -> "Younger Wateen Age"; PlanKind.STEADY_SLEEP -> "Steady Sleep"; PlanKind.STRONGER -> "Stronger"
    PlanKind.FITTER_HEART -> "Fitter Heart"; PlanKind.MOVE_MORE -> "Move More"; PlanKind.OWN -> "Your own plan"
}
val PlanKind.line get() = when (this) {
    PlanKind.YOUNGER_AGE -> "Works on the habits adding the most years to yours."; PlanKind.STEADY_SLEEP -> "Same bedtime, better nights"; PlanKind.STRONGER -> "Strength time and enough protein"
    PlanKind.FITTER_HEART -> "Minutes in your heart rate zones"; PlanKind.MOVE_MORE -> "More steps and light activity"; PlanKind.OWN -> "Pick any goals you like"
}
val PlanKind.detail get() = when (this) {
    PlanKind.YOUNGER_AGE -> "Works on the habits adding the most years to yours. Small steps from where you are now."
    PlanKind.STEADY_SLEEP -> "Go to bed and wake up at about the same time. Small steps from where you are now."
    PlanKind.STRONGER -> "Build strength a little at a time, with enough protein to back it up."
    PlanKind.FITTER_HEART -> "Spend a little more of your week with your heart rate up."
    PlanKind.MOVE_MORE -> "Add more steps and some light activity to your days."
    PlanKind.OWN -> "Choose the goals that matter to you this week."
}
val PlanKind.icon get() = when (this) {
    PlanKind.STEADY_SLEEP -> Icon.MOON_LINE; PlanKind.STRONGER -> Icon.DUMBBELL; PlanKind.FITTER_HEART -> Icon.HEART_LINE; PlanKind.MOVE_MORE -> Icon.WALK; else -> Icon.SPARKLES
}
val PlanKind.tint get() = when (this) {
    PlanKind.STEADY_SLEEP -> Palette.sleep; PlanKind.STRONGER -> stronger; PlanKind.FITTER_HEART -> heart; PlanKind.MOVE_MORE -> Palette.activity; else -> planGreen
}
private val stronger = Tone(0x8A4FD0, 0xC58BFF)
private val heart = Tone(0xD93A50, 0xFF6B7A)

val PlanMetric.title get() = when (this) {
    PlanMetric.SLEEP_CONSISTENCY -> "Sleep consistency"; PlanMetric.SLEEP_PERFORMANCE -> "Sleep performance"; PlanMetric.SLEEP_TIME -> "Hours of sleep"; PlanMetric.STEPS -> "Steps"
    PlanMetric.PROTEIN -> "Protein"; PlanMetric.ZONES_LOW -> "HR zones 1-3"; PlanMetric.ZONES_HIGH -> "HR zones 4-5"; PlanMetric.STRENGTH -> "Strength time"
}
val PlanMetric.icon get() = when (this) {
    PlanMetric.SLEEP_CONSISTENCY -> Icon.CLOCK; PlanMetric.SLEEP_PERFORMANCE -> Icon.MOON_LINE; PlanMetric.SLEEP_TIME -> Icon.BED; PlanMetric.STEPS -> Icon.STEPS
    PlanMetric.PROTEIN -> Icon.FORK; PlanMetric.ZONES_LOW, PlanMetric.ZONES_HIGH -> Icon.HEART_CARD; PlanMetric.STRENGTH -> Icon.DUMBBELL
}
