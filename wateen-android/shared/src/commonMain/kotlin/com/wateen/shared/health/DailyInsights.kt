package com.wateen.shared.health

import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import com.wateen.shared.time.rounded
import com.wateen.shared.time.roundedInt
import kotlin.math.abs
import kotlinx.serialization.Serializable

// Port of DailyInsights.swift. The water and protein cards wait for Nutrition.

/** What the rules look at. */
data class InsightContext(
    val recovery: Int? = null, val recoveryYesterday: Int? = null,
    /** Every recovery so far, oldest first, today's included. */
    val recoveries: List<Int> = emptyList(),
    val hrv: Double? = null, val hrvMax30: Double? = null, val restingHR: Double? = null, val rhrNormal: Double? = null, val breathing: Double? = null,
    val asleep: Double? = null, val need: Double? = null, val efficiency: Double? = null, val deep: Double? = null, val deepUsual: Double? = null,
    val rem: Double? = null, val remUsual: Double? = null, val wakeups: Int? = null, val lateMinutes: Double? = null,
    val strain: Double? = null, val target: ClosedFloatingPointRange<Double>? = null, val strainMax: Double? = null, val quietDays: Boolean = false,
    val zones13: Double = 0.0, val zones45: Double = 0.0, val steps: Int? = null, val stressHigh: Double = 0.0, val stressLowShare: Double? = null,
    val workoutsToday: Int = 0, val workoutSeenBefore: Boolean = false, val nap: Double? = null, val nightsMeasured: Int = 0, val baselineReady: Boolean = false,
    val streak: Int = 0, val streakAtRisk: Boolean = false, val ramadan: Boolean = false,
) {
    val greenEver: Int get() = recoveries.count { it >= 67 }

    companion object {
        fun of(t: Today, memory: InsightMemory, now: Moment, cal: Cal, ramadan: Boolean): InsightContext {
            val recoveries = t.days.filter { it.recovery != null }.sortedBy { it.day.t }.map { it.recovery!! }
            val n = t.night
            val month = t.nights.filter { it.outOfBed > now - 30 * 86400.0 }
            val earlier = month.filter { n == null || !cal.sameDay(it.outOfBed, n.outOfBed) }
            fun usual(stage: SleepStage) = earlier.mapNotNull { it.minutes[stage] }.takeIf { it.size >= 4 }?.average()
            // Minutes after 6 PM, so 11 PM and 1 AM compare correctly.
            fun evening(m: Moment) = ((cal.minuteOfDay(m) - 18 * 60 + 1440) % 1440).toDouble()
            val beds = earlier.takeLast(14).map { evening(it.inBed) }
            val lastDays = t.week(cal).dropLast(1).takeLast(3)
            val zones = t.strain?.zoneMinutes?.takeIf { it.size >= 5 }
            val s = t.stress
            val stressed = s?.let { it.highMinutes + it.mediumMinutes + it.lowMinutes } ?: 0.0
            val worn = Streak.wornDays(t, cal)
            val streak = Streak.of(worn, now, cal)
            return InsightContext(
                t.recovery?.score, if (recoveries.size >= 2) recoveries[recoveries.size - 2] else null, recoveries,
                n?.rmssd, earlier.mapNotNull { it.rmssd }.maxOrNull(), n?.restingHR, t.baseline.restingHR?.mean, n?.respiratoryRate,
                n?.let { it.asleepMinutes / 60 }, t.lastNeed?.total ?: t.tonightNeed, n?.efficiency, n?.minutes?.get(SleepStage.DEEP), usual(SleepStage.DEEP),
                n?.minutes?.get(SleepStage.REM), usual(SleepStage.REM), n?.wakeups, if (n != null && beds.size >= 4) evening(n.inBed) - beds.average() else null,
                t.strain?.strain, t.recovery?.let { StrainPlanner.target(it.score) }, t.days.filter { !cal.sameDay(it.day, t.day.label) }.mapNotNull { it.strain }.maxOrNull(),
                lastDays.size == 3 && lastDays.all { it.strain != null && it.strain < 6 },
                zones?.take(3)?.sum() ?: 0.0, zones?.let { it[3] + it[4] } ?: 0.0, t.steps, s?.highMinutes ?: 0.0, if (stressed >= 240) s!!.lowMinutes / stressed else null,
                t.workouts.size, memory.firstWorkout.let { it != null && it != cal.startOfDay(now).t }, t.nap?.minutes,
                t.nights.count { !it.isImported && !it.lowQuality }, t.baseline.isReady,
                streak, streak > 0 && cal.startOfDay(now) !in worn && cal.minuteOfDay(now) >= 14 * 60, ramadan,
            )
        }
    }
}

/** Days in a row with the band on: a measured night ending that day, or a day with strain. */
object Streak {
    fun wornDays(t: Today, cal: Cal): Set<Moment> =
        (t.nights.filter { !it.isImported && !it.lowQuality }.map { cal.startOfDay(it.outOfBed) } + t.days.filter { it.source == null && it.strain != null }.map { cal.startOfDay(it.day) }).toSet()

    fun of(worn: Set<Moment>, now: Moment, cal: Cal): Int {
        val today = cal.startOfDay(now)
        return generateSequence(if (today in worn) today else cal.startOfDay(now, -1)) { cal.startOfDay(it, -1) }.takeWhile { it in worn }.count()
    }
}

/** Which cards were shown on which day, and what was removed today. */
@Serializable
data class InsightMemory(val shown: Map<String, Double> = emptyMap(), val goneDay: Double = 0.0, val gone: Set<String> = emptySet(), val firstWorkout: Double? = null) {
    fun removed(day: Double): Set<String> = if (goneDay == day) gone else emptySet()
    fun dismiss(id: String, now: Moment, cal: Cal): InsightMemory = cal.startOfDay(now).t.let { copy(goneDay = it, gone = removed(it) + id) }
}

/** A card with the number that goes in its words ("" for none). */
data class InsightCard(val id: String, val title: String, val body: String, val arg: String)

private class Rule(val id: String, val priority: Int, val title: String, val body: String, val test: (InsightContext, (Double) -> String) -> String?)

object DailyInsights {
    private fun on(applies: Boolean): String? = if (applies) "" else null
    private fun i(v: Double) = "${v.roundedInt()}"
    private fun one(v: Double) = ((v * 10).rounded() / 10).toString()
    private fun <A, B, R> both(a: A?, b: B?, then: (A, B) -> R?): R? = if (a != null && b != null) then(a, b) else null

    private val all: List<Rule> = buildList {
        class Scope(val c: InsightContext, val time: (Double) -> String)
        fun rule(id: String, priority: Int, title: String, body: String, test: Scope.() -> String?) = add(Rule(id, priority, title, body) { c, time -> Scope(c, time).test() })
        rule("first-green", 100, "Your first green", "Your body is fully charged today. A good day to push a little harder if you feel like it.") { on((c.recovery ?: 0) >= 67 && c.greenEver == 1) }
        rule("first-night", 99, "First night in the books", "Wateen has your first full night. Every night from here makes your scores more personal.") { on(c.nightsMeasured == 1) }
        rule("baseline-ready", 98, "Your baseline is ready", "Recovery now compares you with your own normal, not with typical values for your age.") { on(c.baselineReady && c.nightsMeasured <= 4) }
        rule("first-workout", 90, "Wateen spotted a workout", "We picked up an activity from your heart rate and movement. Check the type is right so it learns.") { on(c.workoutsToday > 0 && !c.workoutSeenBefore) }
        rule("first-big-day", 88, "Your first big day", "Strain passed 14 today. Give tonight's sleep priority so tomorrow can catch up.") { on((c.strain ?: 0.0) >= 14 && (c.strainMax ?: 0.0) < 14) }
        rule("one-week", 87, "One week in", "Seven days of data. Weekly trends now open on the Sleep, Recovery and Strain pages.") { on(c.nightsMeasured == 7) }
        rule("green-twice", 70, "Back-to-back green", "Two green days in a row. Your body is handling your load well.") { on((c.recovery ?: 0) >= 67 && (c.recoveryYesterday ?: 0) >= 67) }
        rule("red", 80, "Take it easier today", "Recovery is in the red. Light movement, water and an early night will help more than a hard session.") { on((c.recovery ?: 100) < 34) }
        rule("bounce", 78, "Big bounce back", "Recovery rose %@ points since yesterday. Whatever you did last night worked.") { both(c.recovery, c.recoveryYesterday) { r, y -> if (r - y >= 30) "${r - y}" else null } }
        rule("hrv-high", 74, "HRV at a 30-day high", "Your HRV hit %@ ms, the best in a month. A sign your body is well rested.") { both(c.hrv, c.hrvMax30) { h, m -> if (h > m) i(h) else null } }
        rule("rhr-up", 76, "Resting heart rate is up", "It's %@ bpm above your normal. Late meals, heat, alcohol or a cold coming on can all do this.") { both(c.restingHR, c.rhrNormal) { r, n -> if (r - n >= 5) i(r - n) else null } }
        rule("three-red", 85, "Three red days", "Your body has been under strain for a while. Think about a proper rest day.") { on(c.recoveries.takeLast(3).let { l -> l.size == 3 && l.all { it < 34 } }) }
        rule("trend-up", 50, "Trending up", "Your 7-day recovery average is up %@%% on the week before.") { c.recoveries.takeIf { it.size >= 14 }?.let { h ->
            val a = h.takeLast(7).sum() / 7.0; val b = h.dropLast(7).takeLast(7).sum() / 7.0
            if (b > 0 && a / b >= 1.08) i((a / b - 1) * 100) else null
        } }
        rule("resp-up", 72, "Breathing faster at night", "Your breathing rate was higher than usual. If you also feel off, rest and watch for symptoms.") { on((c.breathing ?: 0.0) >= 20.5) }
        rule("optimal-strain", 60, "Reaching optimal strain", "You're in your best range for today. Keep going toward %@ for a little more fitness gain.") { both(c.strain, c.target) { s, t -> if (s in t && s < t.endInclusive - 0.3) one(t.endInclusive) else null } }
        rule("over-target", 58, "Past your target", "You went above today's target. Fine now and then, just make tonight's sleep count.") { on(both(c.strain, c.target) { s, t -> s > t.endInclusive + 0.5 } == true) }
        rule("quiet-days", 40, "A quiet few days", "Strain has been low for three days. A walk or short session would keep you moving.") { on(c.quietDays) }
        rule("zones-hard", 45, "Hard work logged", "%@ minutes in your top heart rate zones this week. That's what builds fitness.") { if (c.zones45 >= 30) i(c.zones45) else null }
        rule("zones-150", 46, "Weekly activity goal met", "You reached 150 minutes of moderate activity this week, the amount health guidelines suggest.") { on(c.zones13 >= 150) }
        rule("10k", 35, "10,000 steps", "You passed ten thousand steps today.") { on((c.steps ?: 0) >= 10_000) }
        rule("hard-on-red", 79, "Big effort on a low day", "You pushed hard while recovery was red. Tomorrow's score may dip, so plan an easier day.") { on((c.recovery ?: 100) < 34 && (c.strain ?: 0.0) >= 12) }
        rule("strain-record", 66, "New strain record", "%@ is your highest strain since you started. Recovery matters most now.") { both(c.strain, c.strainMax) { s, m -> if (s > m && s >= 10) one(s) else null } }
        rule("need-met", 55, "You got all the sleep you needed", "100% of your sleep need last night. Your body has what it needs for today.") { on(both(c.asleep, c.need) { a, n -> a >= n } == true) }
        rule("debt-cleared", 57, "Sleep debt paid off", "A longer night cleared most of your sleep debt. Try to keep bedtime close to tonight's plan.") { on(both(c.asleep, c.need) { a, n -> a >= n + 0.75 } == true) }
        rule("short-night", 75, "A short night", "You slept %@. Even a 20-minute nap before 4 PM can take the edge off.") { c.asleep?.takeIf { it < 6 }?.let { time(it * 60) } }
        rule("deep-up", 44, "Extra deep sleep", "More deep sleep than usual. That's when your body does most of its physical repair.") { on(both(c.deep, c.deepUsual) { x, n -> x >= n * 1.2 } == true) }
        rule("rem-up", 43, "Plenty of REM", "REM was above your normal. REM supports memory and mood.") { on(both(c.rem, c.remUsual) { x, n -> x >= n * 1.2 } == true) }
        rule("on-schedule", 42, "Right on schedule", "You went to bed within 30 minutes of your plan. Consistency is what moves sleep scores most.") { on(c.lateMinutes?.let { abs(it) <= 30 } == true) }
        rule("late-night", 64, "A late night", "Bedtime was %@ later than usual. Try to wind down earlier tonight to get back on track.") { c.lateMinutes?.takeIf { it >= 90 }?.let(time) }
        rule("efficient", 38, "Efficient sleep", "You were asleep %@%% of the time you spent in bed.") { c.efficiency?.takeIf { it >= 0.9 }?.let { i(it * 100) } }
        rule("restless", 62, "A restless night", "You woke up %@ times. A cooler, darker room and less caffeine late in the day can help.") { c.wakeups?.takeIf { it >= 8 }?.toString() }
        rule("nap", 52, "Nap counted", "Wateen found a %@ nap and counted it toward today's sleep need.") { c.nap?.let(time) }
        rule("calm-day", 30, "A calm day", "Stress stayed low for most of the day.") { on((c.stressLowShare ?: 0.0) >= 0.7) }
        rule("stress-long", 68, "A stressful stretch", "Stress stayed high for %@. A 3-minute breathing session can help you settle.") { if (c.stressHigh >= 60) time(c.stressHigh) else null }
        rule("streak", 54, "%@-day streak", "You've worn your band %@ days in a row. Keep it going for your next milestone.") { if (c.streak in listOf(5, 10, 25, 50, 100, 200, 365)) "${c.streak}" else null }
        rule("streak-risk", 82, "Keep your streak alive", "Your band has been off for a while. Put it back on today to keep your %@-day streak.") { if (c.streakAtRisk && c.streak >= 2) "${c.streak}" else null }
        rule("ramadan-sleep", 77, "Split sleep in Ramadan", "Your core sleep was short. A nap after Dhuhr helps fill the gap.") { on(c.ramadan && (c.asleep ?: 9.0) < 5.5) }
        rule("calibrating", 5, "Getting to know you", "Wear the band to sleep tonight. Recovery becomes fully personal after 3 nights.") { on(!c.baselineReady) }
        rule("plan-tonight", 2, "Plan tonight's sleep", "Open the Sleep planner to see when to go to bed for tomorrow's goal.") { "" }
    }

    /**
     * Today's cards, most important first, up to five: those that apply and weren't shown in the last week (or were shown today).
     * A fallback card only when nothing else has anything to say. [time] writes minutes in the person's language.
     */
    fun stack(c: InsightContext, memory: InsightMemory, now: Moment, cal: Cal, time: (Double) -> String): Pair<List<InsightCard>, InsightMemory> {
        val day = cal.startOfDay(now).t
        val gone = memory.removed(day)
        val firing = all.mapNotNull { r -> r.test(c, time)?.let { r to it } }
        val fresh = firing.filter { (r, _) -> memory.shown[r.id].let { it == null || it == day || day - it >= 6 * 86400 } }
        var cards = fresh.filter { it.first.priority > 5 }.sortedByDescending { it.first.priority }
        if (cards.isEmpty() && gone.isEmpty()) cards = listOfNotNull(firing.filter { it.first.priority <= 5 }.maxByOrNull { it.first.priority })
        val left = cards.filter { it.first.id !in gone }.take(5).map { (r, arg) -> InsightCard(r.id, r.title, r.body, arg) }
        var after = memory
        // The card on top counts as shown today.
        left.firstOrNull()?.let { if (memory.shown[it.id] != day) after = after.copy(shown = after.shown + (it.id to day)) }
        if (c.workoutsToday > 0 && memory.firstWorkout == null) after = after.copy(firstWorkout = day)
        return left to after
    }
}
