package com.wateen.shared

import com.wateen.shared.age.HealthspanInput
import com.wateen.shared.plan.*
import com.wateen.shared.plan.PlanMetric.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.test.*
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json

/** The same checks as WeekPlanTests.swift. */
class WeekPlanTest {
    private val levels = PlanLevels(140.0, 480.0)
    private val cal = Cal(TimeZone.of("Asia/Riyadh"))
    /** 1 December 2026 in Riyadh is 1796072400. */
    private fun date(d: Int, h: Int = 0) = Moment(1796072400.0 + (d - 1) * 86400.0 + h * 3600)

    @Test fun stepsAreSmallAndStopAtTheGoodLevel() {
        assertEquals(50.0, levels.step(SLEEP_CONSISTENCY, 42.0)); assertEquals(56.0, levels.step(SLEEP_CONSISTENCY, 50.0))
        assertEquals(71.0, levels.step(SLEEP_PERFORMANCE, 66.0)); assertEquals(75.0, levels.step(SLEEP_PERFORMANCE, 71.0))
        assertEquals(380.0, levels.step(SLEEP_TIME, 357.0)); assertEquals(25.0, levels.step(STRENGTH, 0.0))
        assertEquals(5200.0, levels.step(STEPS, 4000.0)); assertEquals(10_000.0, levels.step(STEPS, 9800.0))
        assertEquals(10_000.0, levels.step(STEPS, 14_000.0)); assertEquals(6000.0, levels.step(STEPS, null))
        assertEquals(110.0, levels.step(PROTEIN, null))
        for (m in PlanMetric.entries) for (v in 0..200 step 7) assertTrue(levels.step(m, v.toDouble()) <= maxOf(m.from, levels.good(m)))
    }

    @Test fun everyPlanStartsWithGoals() {
        for (k in PlanKind.entries) if (k != PlanKind.OWN && k != PlanKind.YOUNGER_AGE) assertTrue(WeekPlan.goals(k, emptyMap(), levels).isNotEmpty())
        assertTrue(WeekPlan.goals(PlanKind.OWN, emptyMap(), levels).isEmpty())
        val top = WeekPlan.younger(mapOf(HealthspanInput.STRENGTH to 1.5, HealthspanInput.SLEEP_HOURS to 1.2, HealthspanInput.SLEEP_REGULARITY to 0.9, HealthspanInput.STEPS to -0.2, HealthspanInput.ZONE_LOW to 0.1, HealthspanInput.VO2_MAX to 1.0))
        assertEquals(listOf(STRENGTH, SLEEP_TIME, SLEEP_CONSISTENCY), top.map { it.first })
        assertEquals(listOf(30.0, 420.0, 60.0), WeekPlan.goals(PlanKind.YOUNGER_AGE, mapOf(STRENGTH to 10.0), levels, top.map { it.first }).map { it.target })
        assertTrue(WeekPlan.younger(mapOf(HealthspanInput.STRENGTH to -1.0, HealthspanInput.STEPS to 0.01)).isEmpty())
    }

    /** The week in the approved drawing. */
    private val drawn = WeekPlan(PlanKind.STEADY_SLEEP, date(28), 1, listOf(PlanGoal.metric(SLEEP_CONSISTENCY, 50.0, 42.0), PlanGoal.metric(SLEEP_PERFORMANCE, 71.0, 66.0), PlanGoal.habit(PlanHabit.find("late-meal")!!)))
    private val drawnDays = listOf(
        PlanDay(mapOf(SLEEP_CONSISTENCY to 55.0, SLEEP_PERFORMANCE to 74.0), mapOf("late-meal" to false)),
        PlanDay(mapOf(SLEEP_CONSISTENCY to 51.0, SLEEP_PERFORMANCE to 60.0), mapOf("late-meal" to true)),
        PlanDay(mapOf(SLEEP_CONSISTENCY to 50.0, SLEEP_PERFORMANCE to 71.0), mapOf("late-meal" to false)))

    @Test fun progressCountsDaysMet() {
        val r = drawn.progress(drawnDays, 3)
        assertEquals(listOf(3.0, 2.0, 2.0), r.goals.map { it.got }); assertEquals(listOf(7.0, 7.0, 3.0), r.goals.map { it.need })
        assertEquals(41, r.percent); assertEquals(4, r.left); assertEquals(PlanMood.ON_TRACK, r.mood)
        assertEquals(listOf(PlanMark.MET, PlanMark.MISSED, PlanMark.MET) + List(4) { PlanMark.OPEN }, r.goals[1].marks)
        assertEquals(1.0, r.dayShares[0]); assertEquals(1.0 / 3, r.dayShares[1], 1e-9); assertEquals(0.0, r.dayShares[3])
        assertEquals(52.0, r.goals[0].average!!, 1e-9)
        assertEquals(PlanMood.STARTING, drawn.progress(emptyList(), 0).mood); assertEquals(PlanMood.BEHIND, drawn.progress(emptyList(), 3).mood)
    }

    @Test fun todaysStepsStayOpenAndWeeklyTimesAddUp() {
        val p = WeekPlan(PlanKind.OWN, date(28), 1, listOf(PlanGoal.metric(STEPS, 6000.0), PlanGoal.metric(STRENGTH, 60.0), PlanGoal.activity("run", 3)))
        val days = listOf(PlanDay(mapOf(STEPS to 5000.0, STRENGTH to 25.0), sessions = mapOf("run" to 2)), PlanDay(mapOf(STEPS to 2000.0, STRENGTH to 0.0)))
        val r = p.progress(days, 1)
        assertEquals(listOf(PlanMark.MISSED, PlanMark.OPEN), r.goals[0].marks.take(2)); assertEquals(5000.0, r.goals[0].average)
        assertEquals(25.0, r.goals[1].got); assertEquals(listOf(PlanMark.MET, PlanMark.OPEN), r.goals[1].marks.take(2))
        assertEquals(2.0 / 3, r.goals[2].share, 1e-9)
        assertEquals(PlanTip.Left(STEPS, 4000.0), p.tip(r, days, false))
        val walked = listOf(PlanDay(mapOf(STEPS to 7000.0)))
        assertEquals(PlanTip.Left(STRENGTH, 60.0), p.tip(p.progress(walked, 0), walked, false))
        // More than asked doesn't lift the other goals.
        assertEquals(41, p.progress(listOf(PlanDay(mapOf(STRENGTH to 600.0))), 1).percent)
    }

    @Test fun tipsPutTonightFirstInTheEvening() {
        val r = drawn.progress(drawnDays, 3)
        assertEquals(PlanTip.Sleep(2), drawn.tip(r, drawnDays, true)); assertEquals(PlanTip.Habit("late-meal"), drawn.tip(r, drawnDays, false))
        assertEquals(PlanTip.None, drawn.tip(drawn.progress(drawnDays, 7), drawnDays, true))
    }

    @Test fun theWeekEndsWithItsLastNight() {
        assertEquals(0, drawn.dayIndex(date(28, 23), cal)); assertEquals(3, drawn.dayIndex(date(31, 1), cal))
        assertFalse(drawn.isOver(date(34, 23), true, cal)); assertFalse(drawn.isOver(date(35, 8), false, cal))
        assertTrue(drawn.isOver(date(35, 8), true, cal)); assertTrue(drawn.isOver(date(35, 12), false, cal)); assertTrue(drawn.isOver(date(40), false, cal))
        assertTrue(WeekPlan(PlanKind.MOVE_MORE, date(28), 1, listOf(PlanGoal.metric(STEPS, 6000.0))).isOver(date(35), false, cal))
    }

    @Test fun nextWeekStepsUpOnlyWhatWasMet() {
        val week = List(7) { PlanDay(mapOf(SLEEP_CONSISTENCY to 52.0, SLEEP_PERFORMANCE to if (it < 4) 80.0 else 50.0), mapOf("late-meal" to (it > 2))) }
        val n = drawn.next(drawn.progress(week, 7), date(35), levels)
        assertEquals(2, n.week); assertEquals(listOf(56.0, 71.0, 0.0), n.goals.map { it.target }); assertEquals(52.0, n.goals[0].before); assertEquals(4, n.goals[2].days)
        // A target set above the good level isn't pulled down.
        val high = WeekPlan(PlanKind.OWN, date(28), 1, listOf(PlanGoal.metric(STEPS, 14_000.0)))
        assertEquals(14_000.0, high.next(high.progress(List(7) { PlanDay(mapOf(STEPS to 15_000.0)) }, 7), date(35), levels).goals[0].target)
    }

    @Test fun savedPlanReadsBack() {
        assertEquals(drawn, Json.decodeFromString<WeekPlan>(Json.encodeToString(drawn)))
        // A goal from a later version is passed over.
        assertEquals(3, drawn.copy(goals = drawn.goals + PlanGoal(GoalKind.METRIC, "something-new", 3.0)).progress(emptyList(), 0).goals.size)
    }
}
