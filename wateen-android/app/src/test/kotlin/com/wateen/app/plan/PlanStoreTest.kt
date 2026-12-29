package com.wateen.app.plan

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import com.wateen.app.Samples
import com.wateen.app.age.LocalAge
import com.wateen.app.design.WateenTheme
import com.wateen.app.design.Words
import com.wateen.app.food.FoodLog
import com.wateen.app.food.LocalFood
import com.wateen.app.journal.JournalLog
import com.wateen.app.journal.LocalJournal
import com.wateen.app.pages.*
import com.wateen.app.settings.Choices
import com.wateen.app.settings.LocalChoices
import com.wateen.shared.age.HealthspanDay
import com.wateen.shared.health.*
import com.wateen.shared.intake.IntakeEntry
import com.wateen.shared.journal.Answer
import com.wateen.shared.journal.JournalEntry
import com.wateen.shared.plan.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import javax.crypto.spec.SecretKeySpec

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w402dp-h1600dp-320dpi")
class PlanStoreTest {
    @get:Rule val folder = TemporaryFolder()
    @get:Rule val rule = createComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()
    private val words by lazy { Words.load(app, false) }
    private val cal = Cal()
    private val today = cal.startOfDay(Moment.now())
    private val now: Moment = today + 15 * 3600.0
    private val key = { SecretKeySpec(ByteArray(32), "AES") }
    private fun plans() = PlanStore(folder.root, key, { fail(it) })
    private fun activities() = Activities(folder.root, key, { fail(it) })
    private val types = listOf(ActivityType("gym", "Weights", "x", "strength", false), ActivityType("padel", "Padel", "x", "sport", true))
    /** Every series the same: each day's number is how many days ago it was, plus 40. */
    private val trends = object : TrendSource {
        override val now: Moment get() = this@PlanStoreTest.now; override val baseline: Baseline? = null; override val zones: HeartZones? = null
        override suspend fun series(m: TrendMetric, days: Int, end: Moment) = (0 until days).map { TrendPoint(cal.startOfDay(end, -it), 40.0 + it) }
        override suspend fun strainDays(count: Int, after: Moment) = emptyList<StrainDay>()
    }
    private fun source(meals: List<IntakeEntry> = emptyList(), journal: List<JournalEntry> = emptyList(), a: Activities = activities(), night: Moment? = null, at: Moment = now, life: suspend () -> List<HealthspanDay> = { error("not asked for") }) =
        PlanSource(at, cal, trends, 9000, night, meals, journal, a, types, words, life)
    private fun day(back: Int) = cal.startOfDay(today, -back)

    @Test fun aPlanIsKeptAndOnlyOneAtATime() {
        val s = plans(); s.start(PlanKind.MOVE_MORE, listOf(PlanGoal.metric(PlanMetric.STEPS, 7000.0, 5200.0)))
        assertEquals(0, s.progress!!.today); assertEquals(today, plans().plan!!.start)
        s.start(PlanKind.STEADY_SLEEP, listOf(PlanGoal.habit(PlanHabit.find("late-meal")!!)))
        assertEquals(PlanKind.STEADY_SLEEP, plans().plan!!.kind); assertEquals(listOf("late-meal"), plans().habits())
        s.save(null); assertNull(plans().plan); assertNull(s.progress)
    }

    @Test fun aNightBelongsToTheDayBeforeIt() = runBlocking {
        val s = plans(); s.save(WeekPlan(PlanKind.OWN, day(2), goals = listOf(PlanGoal.metric(PlanMetric.SLEEP_PERFORMANCE, 41.0), PlanGoal.metric(PlanMetric.STEPS, 8000.0))))
        s.refresh(source(night = now))
        // The night that ended this morning (40) is yesterday's; the one before it (41) the day before's.
        assertEquals(listOf(41.0, 40.0, null), s.days.take(3).map { it.values[PlanMetric.SLEEP_PERFORMANCE] })
        assertEquals(listOf(42.0, 41.0, 9000.0, null), s.days.take(4).map { it.values[PlanMetric.STEPS] })
        assertEquals(listOf(PlanMark.MET, PlanMark.MISSED, PlanMark.OPEN), s.progress!!.goals[0].marks.take(3)); assertNull(s.before); assertFalse(s.over)
    }

    @Test fun mealsAnswersAndSessionsCount() = runBlocking {
        val a = activities(); val found = DetectedWorkout(day(1) + 60_000.0, day(1) + 63_000.0, 120.0, 150.0, 8.0, null)
        a.manual.change { listOf(ManualActivity("Padel", day(0) + 30_000.0, 60.0, "padel"), ManualActivity("Padel", day(9), 60.0, "padel"), ManualActivity("Other thing", day(0) + 40_000.0, 60.0)) }
        a.log.change { listOf(LoggedActivity(found.start, 50.0, 8.0, 300.0, 120.0, 150.0), LoggedActivity(day(1) + 30_000.0, 50.0, 8.0, 300.0, 120.0, 150.0)) }; a.confirm(found, "padel")
        val s = plans(); s.save(WeekPlan(PlanKind.OWN, day(1), goals = listOf(PlanGoal.metric(PlanMetric.PROTEIN, 100.0), PlanGoal.metric(PlanMetric.STRENGTH, 60.0), PlanGoal.habit(PlanHabit.find("late-meal")!!), PlanGoal.activity("padel"))))
        s.refresh(source(listOf(IntakeEntry(IntakeEntry.MEAL, 500.0, day(1) + 40_000.0, "a", 60.0, id = "1"), IntakeEntry(IntakeEntry.MEAL, 500.0, day(1) + 60_000.0, "b", 50.0, id = "2"), IntakeEntry(IntakeEntry.WATER, 500.0, day(1) + 60_000.0, "c", id = "3")),
            listOf(JournalEntry(day(1), mapOf("late-meal" to Answer(false)))), a) { listOf(HealthspanDay(day(1), strengthMin = 25.0), HealthspanDay(day(0), strengthMin = 10.0)) })
        val got = s.progress!!.goals.map { it.got }
        assertEquals(listOf(1.0, 35.0, 1.0, 2.0), got); assertEquals(110.0, s.days[0].values[PlanMetric.PROTEIN]!!, 0.0)
    }

    @Test fun theLastThirtyDaysSetTheFirstNumbers() = runBlocking {
        val s = plans(); s.refresh(source(), choosing = false); assertNull(s.before)
        s.refresh(source(listOf(0, 1, 2).map { IntakeEntry(IntakeEntry.MEAL, 500.0, day(it) + 40_000.0, "a", 60.0, id = "$it") }) { (0..40).map { HealthspanDay(day(it), zoneLowMin = if (it == 0) 500.0 else 10.0) } }, choosing = true)
        val b = s.before!!
        // Steps: 1 to 30 days ago. A night of 40 + back belongs to back + 1. Weekly times are for a week. Two days with meals aren't enough.
        assertEquals(55.5, b[PlanMetric.STEPS]!!, 0.01); assertEquals(54.5, b[PlanMetric.SLEEP_PERFORMANCE]!!, 0.01); assertEquals(54.5 * 60, b[PlanMetric.SLEEP_TIME]!!, 0.01); assertEquals(70.0, b[PlanMetric.ZONES_LOW]!!, 0.01)
        assertNull(b[PlanMetric.PROTEIN]); assertNull(b[PlanMetric.STRENGTH]); assertNull(s.plan)
    }

    @Test fun theWeekEndsWithItsLastNightAndGoesOn() = runBlocking {
        val s = plans(); val goals = listOf(PlanGoal.metric(PlanMetric.SLEEP_CONSISTENCY, 41.0, 38.0))
        s.save(WeekPlan(PlanKind.STEADY_SLEEP, day(7), goals = goals)); val morning = today + 8 * 3600.0
        s.refresh(source(night = null, at = morning)); assertFalse(s.over); assertEquals(0, s.progress!!.left)
        s.refresh(source(night = morning, at = morning)); assertTrue(s.over); assertEquals(6.0, s.progress!!.goals[0].got, 0.0)
        s.again(PlanLevels()); val next = plans().plan!!
        assertEquals(2, next.week); assertEquals(today, next.start); assertTrue(next.goals[0].target > 41); assertFalse(s.over)
    }

    @Test fun theJournalAsksAboutItsHabits() {
        val choices = Choices(app.getSharedPreferences("plan", 0)); val j = JournalLog(folder.newFolder(), key, { fail(it) }, choices); val s = plans(); j.planned = { s.habits() }; j.selected = listOf("nap")
        assertEquals(listOf("nap"), j.active.map { it.id })
        val goals = listOf(PlanGoal.habit(PlanHabit.find("outdoors")!!), PlanGoal.habit(PlanHabit.find("late-meal")!!))
        s.save(WeekPlan(PlanKind.OWN, day(7), goals = goals)); assertEquals(listOf("nap", "outdoors", "late-meal"), j.active.map { it.id }); assertEquals(listOf("nap"), j.selected)
        // The morning after the seventh day still asks; then it stops.
        s.save(WeekPlan(PlanKind.OWN, day(8), goals = goals)); assertEquals(listOf("nap"), j.active.map { it.id })
    }

    @Test fun coachHearsAboutIt() {
        val s = plans(); Samples.plan(s, false, false); val p = PlanWords(words, types, emptyList())
        val line = p.facts(s.plan!!, s.progress!!, false)
        assertTrue(line, line.startsWith("Their plan for the week, \"Steady Sleep\" (day 4 of 7, ")); assertTrue(line, "Sleep consistency 50 or more a day, met on 3 of 7 days; Sleep performance 71 or more a day, met on 2 of 7 days; No late meals, 2 of 3 days." in line)
    }

    @Test fun everyWordHasArabic() {
        val ar = Words.load(app, true)
        val all = PlanKind.entries.flatMap { listOf(it.title, it.line, it.detail) } + PlanMetric.entries.map { it.title } + PlanHabit.all.map { it.title } + listOf("My Plan", "Choose a plan", "Set goals for your week", "Edit goals", "End this plan?", "Your goals go away. Your data stays as it is.", "Start 7 days", "Best for you now", "Add a goal", "Add a habit", "Add an activity", "Your last 30 days", "Each day", "This week", "How is my plan going?", "What should I do today for my goals?")
        assertEquals(emptyList<String>(), all.filter { ar.tr(it) == it })
    }

    private fun show(s: PlanStore, went: MutableList<String>, page: @androidx.compose.runtime.Composable () -> Unit) {
        val choices = Choices(app.getSharedPreferences("planpages", 0)); val journal = JournalLog(folder.newFolder(), key, { fail(it) }, choices); val food = FoodLog(folder.newFolder(), key, { fail(it) }) { _, _ -> }
        rule.setContent { WateenTheme(words, true, still = true) { CompositionLocalProvider(LocalPlans provides s, LocalChoices provides choices, LocalJournal provides journal, LocalFood provides food, LocalAge provides null, LocalGo provides { went += it }) { page() } } }
    }

    @Test fun setUpChangeAndStart() {
        val s = plans(); Samples.plan(s, false, true); val went = mutableListOf<String>()
        show(s, went) { PlanSetup(PlanKind.STEADY_SLEEP) }
        rule.onNodeWithText("42%").assertExists(); rule.onNodeWithText("50%").assertExists()
        rule.onAllNodesWithText("EDIT")[0].performClick(); rule.onNode(hasClickLabel("Sleep consistency: More")).performClick(); rule.onNodeWithText("51%").assertExists()
        rule.onNode(hasClickLabel("Remove Sleep performance")).performClick()
        rule.onNodeWithText("ADD A GOAL").performClick(); rule.onNodeWithText("Steps").performClick(); rule.onNodeWithText("6,200").assertExists()
        rule.onNodeWithText("START 7 DAYS").performClick(); rule.waitForIdle()
        assertEquals(listOf("metric.sleepConsistency", "metric.steps", "habit.late-meal"), plans().plan!!.goals.map { it.id }.sortedBy { listOf("c", "s", "h").indexOf(if ("Cons" in it) "c" else if ("steps" in it) "s" else "h") })
        assertEquals(51.0, plans().plan!!.goals.first { it.key == "sleepConsistency" }.target, 0.0); assertEquals(listOf("="), went)
    }

    @Test fun endingAsksFirst() {
        val s = plans(); Samples.plan(s, true, false)
        show(s, mutableListOf()) { PlanPage(now, emptyList()) }
        rule.onNodeWithText("WEEK 1 FINISHED").assertExists()
        rule.onNode(hasClickLabel("More")).performClick(); rule.onNodeWithText("Edit goals").assertDoesNotExist(); rule.onNodeWithText("End this plan").performClick()
        rule.onNodeWithText("Cancel").performClick(); assertNotNull(s.plan)
        rule.onNode(hasClickLabel("More")).performClick(); rule.onNodeWithText("End this plan").performClick(); rule.onNodeWithText("End this plan").performClick(); rule.waitForIdle()
        assertNull(plans().plan); rule.onNodeWithText("All plans").assertExists()
    }

    @Test fun homesCardFoldsAndHides() {
        val s = plans(); Samples.plan(s, false, false); val went = mutableListOf<String>()
        show(s, went) { androidx.compose.foundation.layout.Column { PlanHome() } }
        rule.onNodeWithText("3/7", useUnmergedTree = true).assertExists(); rule.onNodeWithText("STEADY SLEEP").performClick(); rule.waitForIdle(); rule.onNodeWithText("3/7", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("VIEW MY PLAN").performClick(); assertEquals(listOf("plan"), went)
        s.save(null); rule.waitForIdle(); rule.onNodeWithText("Set goals for your week").assertExists()
        rule.onNode(hasClickLabel("Hide My Plan")).performClick(); rule.waitForIdle(); rule.onNodeWithText("My Plan").assertDoesNotExist()
    }

    private fun hasClickLabel(label: String) = SemanticsMatcher("click label $label") { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.OnClick)?.label == label }
}
