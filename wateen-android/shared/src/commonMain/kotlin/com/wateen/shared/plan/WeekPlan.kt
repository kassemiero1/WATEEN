package com.wateen.shared.plan

import com.wateen.shared.age.HealthspanInput
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port of WeekPlan.swift, which says how a plan works: one at a time, seven days, each goal a small
// step from the last 30 days, a day being its activity and the night after it.

@Serializable
enum class PlanKind {
    @SerialName("youngerAge") YOUNGER_AGE, @SerialName("steadySleep") STEADY_SLEEP, @SerialName("stronger") STRONGER,
    @SerialName("fitterHeart") FITTER_HEART, @SerialName("moveMore") MOVE_MORE, @SerialName("own") OWN,
}

/** What a goal can measure. Sleep and the weekly times are in minutes. [nudge]: a tap on - or +. [grain]: what a suggestion is rounded to. [least]: the smallest step. */
enum class PlanMetric(val raw: String, val nudge: Double, val from: Double, val to: Double, internal val grain: Double, internal val least: Double) {
    SLEEP_CONSISTENCY("sleepConsistency", 1.0, 20.0, 100.0, 1.0, 3.0),
    SLEEP_PERFORMANCE("sleepPerformance", 1.0, 20.0, 100.0, 1.0, 2.0),
    SLEEP_TIME("sleepTime", 5.0, 240.0, 600.0, 5.0, 10.0),
    STEPS("steps", 500.0, 1000.0, 30_000.0, 100.0, 500.0),
    PROTEIN("protein", 5.0, 20.0, 300.0, 5.0, 5.0),
    ZONES_LOW("zonesLow", 10.0, 10.0, 600.0, 5.0, 15.0),
    ZONES_HIGH("zonesHigh", 5.0, 5.0, 300.0, 5.0, 5.0),
    STRENGTH("strength", 5.0, 5.0, 600.0, 5.0, 20.0);

    /** Added up over the week instead of met day by day. */
    val weekly get() = this == ZONES_LOW || this == ZONES_HIGH || this == STRENGTH
    val sleep get() = this == SLEEP_CONSISTENCY || this == SLEEP_PERFORMANCE || this == SLEEP_TIME

    /** Where to start with nothing to go by. */
    internal fun first(good: Double): Double = when (this) {
        SLEEP_CONSISTENCY -> 60.0
        SLEEP_PERFORMANCE -> 70.0
        SLEEP_TIME -> min(good, 420.0)
        STEPS -> 6000.0
        PROTEIN -> 0.8 * good
        ZONES_LOW -> 60.0
        ZONES_HIGH -> 10.0
        STRENGTH -> 30.0
    }

    companion object { fun of(raw: String): PlanMetric? = entries.firstOrNull { it.raw == raw } }
}

/** The good level each metric works towards; two of them are the person's own. */
data class PlanLevels(val proteinGoal: Double = 140.0, val sleepNeedMin: Double = 480.0) {
    fun good(m: PlanMetric): Double = when (m) {
        PlanMetric.SLEEP_CONSISTENCY -> 80.0
        PlanMetric.SLEEP_PERFORMANCE -> 90.0
        PlanMetric.SLEEP_TIME -> min(540.0, max(420.0, sleepNeedMin))
        PlanMetric.STEPS -> 10_000.0
        PlanMetric.PROTEIN -> max(40.0, proteinGoal)
        PlanMetric.ZONES_LOW -> 180.0
        PlanMetric.ZONES_HIGH -> 45.0
        PlanMetric.STRENGTH -> 120.0
    }

    /** A fifth of the way from [now] to the good level. At or above it, the good level holds. */
    fun step(m: PlanMetric, now: Double?): Double {
        val top = good(m)
        val to = if (now == null) m.first(top) else if (now >= top) top else min(top, now + max(m.least, 0.2 * (top - now)))
        return min(m.to, max(m.from, floor(to / m.grain + 0.5) * m.grain))
    }
}

@Serializable
enum class GoalKind { @SerialName("metric") METRIC, @SerialName("habit") HABIT, @SerialName("activity") ACTIVITY }

/** [key]: the PlanMetric, the journal's habit or the activity's type. [days]: days to meet it on, or times. [avoid]: met by answering no. [before]: the last 30 days when the plan started. */
@Serializable
data class PlanGoal(val kind: GoalKind, val key: String, val target: Double = 0.0, val days: Int = 7, val avoid: Boolean = false, val before: Double? = null) {
    val id get() = kind.name.lowercase() + "." + key
    val metric: PlanMetric? get() = if (kind == GoalKind.METRIC) PlanMetric.of(key) else null

    companion object {
        fun metric(m: PlanMetric, target: Double, before: Double? = null) = PlanGoal(GoalKind.METRIC, m.raw, target = target, before = before)
        fun habit(h: PlanHabit, days: Int = 3) = PlanGoal(GoalKind.HABIT, h.id, days = days, avoid = h.avoid)
        fun activity(type: String, times: Int = 2) = PlanGoal(GoalKind.ACTIVITY, type, days = times)
    }
}

/** A journal habit that makes sense as a goal, with the goal's own words. */
data class PlanHabit(val id: String, val title: String, val avoid: Boolean) {
    companion object {
        val all = listOf(
            PlanHabit("late-meal", "No late meals", true),
            PlanHabit("screens-bed", "No phone in bed", true),
            PlanHabit("late-sleep", "In bed by 1 AM", true),
            PlanHabit("sweets-late", "No sweets at night", true),
            PlanHabit("heavy-dinner", "No heavy dinner", true),
            PlanHabit("late-workout", "No late workouts", true),
            PlanHabit("work-late", "No late work", true),
            PlanHabit("gaming", "No late gaming", true),
            PlanHabit("smoking", "No smoking", true),
            PlanHabit("shisha", "No shisha", true),
            PlanHabit("alcohol", "No alcohol", true),
            PlanHabit("water-goal", "Drink enough water", false),
            PlanHabit("outdoors", "Time outdoors", false),
            PlanHabit("stretching", "Stretching", false),
            PlanHabit("meditation", "Breathing or meditation", false),
            PlanHabit("read-bed", "Read in bed", false),
            PlanHabit("dark-room", "Dark, cool room", false),
            PlanHabit("social", "Time with people", false),
        )
        /** Offered only to someone who already tracks them. */
        val askedOnly = setOf("smoking", "shisha", "alcohol")
        fun find(id: String): PlanHabit? = all.firstOrNull { it.id == id }
    }
}

/** One date of the plan: its activity and the night after it. [habits]: journal answers. [sessions]: of each activity type. */
data class PlanDay(val values: Map<PlanMetric, Double> = emptyMap(), val habits: Map<String, Boolean> = emptyMap(), val sessions: Map<String, Int> = emptyMap())

enum class PlanMark { OPEN, MET, MISSED }

/** [got]: days met, times done, or the week's total. [average]: this week's, or its total. */
data class GoalProgress(val goal: PlanGoal, val marks: List<PlanMark>, val got: Double, val need: Double, val average: Double? = null) {
    val share: Double get() = if (need > 0) min(1.0, got / need) else 0.0
}

/** What would help most now. */
sealed interface PlanTip {
    /** Tonight's sleep helps this many goals. */
    data class Sleep(val goals: Int) : PlanTip
    /** Left today (steps, protein) or this week (the weekly times). */
    data class Left(val metric: PlanMetric, val amount: Double) : PlanTip
    data class Habit(val id: String) : PlanTip
    data class Activity(val type: String, val times: Int) : PlanTip
    data object None : PlanTip
}

enum class PlanMood { STARTING, ON_TRACK, BEHIND }

/** [today]: which day of the plan it is, from 0; 7 or more: the week is behind you. [dayShares]: how much of each day's goals was met. */
data class PlanProgress(val today: Int, val goals: List<GoalProgress>, val percent: Int, val dayShares: List<Double>, val mood: PlanMood) {
    /** Days left, today included. */
    val left: Int get() = max(0, WeekPlan.LENGTH - today)
}

@Serializable
data class WeekPlan(val kind: PlanKind, val start: Moment, val week: Int = 1, val goals: List<PlanGoal>) {
    /** 0 on its first day. */
    fun dayIndex(now: Moment, cal: Cal): Int = max(0, cal.daysBetween(start, now))

    /** Over once the seventh night is in, or at noon after it. */
    fun isOver(now: Moment, lastNightIn: Boolean, cal: Cal): Boolean {
        val i = dayIndex(now, cal)
        return i > LENGTH || (i == LENGTH && (lastNightIn || goals.none { it.metric?.sleep == true } || cal.minuteOfDay(now) >= 720))
    }

    /** [days]: the plan's seven days in order. Days that haven't come are empty. */
    fun progress(days: List<PlanDay>, today: Int): PlanProgress {
        val week = List(LENGTH) { days.getOrNull(it) ?: PlanDay() }
        val rows = goals.mapNotNull { g ->
            when (g.kind) {
                GoalKind.METRIC -> {
                    val m = g.metric ?: return@mapNotNull null
                    val v = week.map { it.values[m] }
                    val known = v.filterNotNull()
                    if (m.weekly) {
                        val sum = known.sum()
                        GoalProgress(g, v.map { if ((it ?: 0.0) >= 1) PlanMark.MET else PlanMark.OPEN }, sum, g.target, if (known.isEmpty()) null else sum)
                    } else {
                        // A night is settled as soon as it is in; a day's steps and protein when the day is over.
                        val marks = v.mapIndexed { i, x -> if (x == null) PlanMark.OPEN else if (x >= g.target) PlanMark.MET else if (m.sleep || i < today) PlanMark.MISSED else PlanMark.OPEN }
                        // The day that is still going would pull the average down.
                        val whole = if (m.sleep) known else v.filterIndexed { i, _ -> i < today }.filterNotNull()
                        GoalProgress(g, marks, marks.count { it == PlanMark.MET }.toDouble(), g.days.toDouble(), if (whole.isEmpty()) null else whole.sum() / whole.size)
                    }
                }
                GoalKind.HABIT -> {
                    val marks = week.map { d -> d.habits[g.key]?.let { if (it != g.avoid) PlanMark.MET else PlanMark.MISSED } ?: PlanMark.OPEN }
                    GoalProgress(g, marks, marks.count { it == PlanMark.MET }.toDouble(), g.days.toDouble())
                }
                GoalKind.ACTIVITY -> {
                    val n = week.map { it.sessions[g.key] ?: 0 }
                    GoalProgress(g, n.map { if (it > 0) PlanMark.MET else PlanMark.OPEN }, n.sum().toDouble(), g.days.toDouble())
                }
            }
        }
        // A daily goal counts seven days, a weekly time as much as one, a habit the days it asks for.
        fun weight(g: PlanGoal) = if (g.metric?.weekly == true) 7.0 else g.days.toDouble()
        val all = rows.sumOf { weight(it.goal) }
        val share = if (all > 0) rows.sumOf { weight(it.goal) * it.share } / all else 0.0
        val shares = List(LENGTH) { d ->
            val met = rows.count { it.marks[d] == PlanMark.MET }
            val missed = rows.count { it.marks[d] == PlanMark.MISSED }
            if (met + missed == 0) 0.0 else met.toDouble() / (met + missed)
        }
        val mood = if (today == 0) PlanMood.STARTING else if (share >= 0.75 * min(today, LENGTH) / LENGTH) PlanMood.ON_TRACK else PlanMood.BEHIND
        return PlanProgress(today, rows, (share * 100 + 0.5).toInt(), shares, mood)
    }

    /** In the evening tonight's sleep comes first; before that, whatever is furthest behind. */
    fun tip(p: PlanProgress, days: List<PlanDay>, evening: Boolean): PlanTip {
        if (p.today >= LENGTH) return PlanTip.None
        val nights = p.goals.count { it.goal.metric?.sleep == true }
        if (evening && nights > 0) return PlanTip.Sleep(nights)
        val now = days.getOrNull(p.today) ?: PlanDay()
        val worst = p.goals.filter { g ->
            val m = g.goal.metric
            if (g.share >= 1) false
            else if (m != null) !m.sleep && (m.weekly || (now.values[m] ?: 0.0) < g.goal.target)
            else g.marks[p.today] == PlanMark.OPEN
        }.minByOrNull { it.share } ?: return if (nights > 0) PlanTip.Sleep(nights) else PlanTip.None
        return when (worst.goal.kind) {
            GoalKind.METRIC -> {
                val m = worst.goal.metric ?: return PlanTip.None
                PlanTip.Left(m, max(1.0, ceil(worst.goal.target - if (m.weekly) worst.got else now.values[m] ?: 0.0)))
            }
            GoalKind.HABIT -> PlanTip.Habit(worst.goal.key)
            GoalKind.ACTIVITY -> PlanTip.Activity(worst.goal.key, max(1, worst.goal.days - worst.got.toInt()))
        }
    }

    /** The week after: a step up where the goal was mostly met, the same again where it wasn't. */
    fun next(p: PlanProgress, start: Moment, levels: PlanLevels): WeekPlan = WeekPlan(kind, start, week + 1, p.goals.map { r ->
        val g = r.goal
        when (g.kind) {
            GoalKind.METRIC -> g.metric?.let { m ->
                val up = r.share >= if (m.weekly) 1.0 else 5.0 / 7
                g.copy(target = if (up) max(g.target, levels.step(m, g.target)) else g.target, before = r.average ?: g.before)
            } ?: g
            GoalKind.HABIT -> if (r.share >= 1) g.copy(days = min(LENGTH, g.days + 1)) else g
            GoalKind.ACTIVITY -> g
        }
    })

    companion object {
        const val LENGTH = 7

        /** The goals a plan starts with. [before]: the last 30 days (weekly times: per week). */
        fun goals(kind: PlanKind, before: Map<PlanMetric, Double>, levels: PlanLevels, younger: List<PlanMetric> = emptyList()): List<PlanGoal> {
            fun g(vararg m: PlanMetric) = m.map { PlanGoal.metric(it, levels.step(it, before[it]), before[it]) }
            fun h(id: String) = listOfNotNull(PlanHabit.find(id)?.let { PlanGoal.habit(it) })
            return when (kind) {
                PlanKind.STEADY_SLEEP -> g(PlanMetric.SLEEP_CONSISTENCY, PlanMetric.SLEEP_PERFORMANCE) + h("late-meal")
                PlanKind.STRONGER -> g(PlanMetric.STRENGTH, PlanMetric.PROTEIN)
                PlanKind.FITTER_HEART -> g(PlanMetric.ZONES_LOW, PlanMetric.ZONES_HIGH)
                PlanKind.MOVE_MORE -> g(PlanMetric.STEPS, PlanMetric.ZONES_LOW) + h("outdoors")
                PlanKind.YOUNGER_AGE -> g(*younger.toTypedArray())
                PlanKind.OWN -> emptyList()
            }
        }

        /** The habits adding the most years to Wateen Age that a week can work on, three at most. */
        fun younger(parts: Map<HealthspanInput, Double>): List<Pair<PlanMetric, Double>> = listOf(
            HealthspanInput.STRENGTH to PlanMetric.STRENGTH, HealthspanInput.SLEEP_HOURS to PlanMetric.SLEEP_TIME,
            HealthspanInput.SLEEP_REGULARITY to PlanMetric.SLEEP_CONSISTENCY, HealthspanInput.STEPS to PlanMetric.STEPS,
            HealthspanInput.ZONE_LOW to PlanMetric.ZONES_LOW, HealthspanInput.ZONE_HIGH to PlanMetric.ZONES_HIGH,
        ).mapNotNull { (i, m) -> parts[i]?.takeIf { it >= 0.05 }?.let { m to it } }.sortedByDescending { it.second }.take(3)
    }
}
