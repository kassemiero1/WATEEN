package com.wateen.shared.health

import com.wateen.shared.age.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.math.abs
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.TimeZone

/** The years each habit gives (HealthspanTests.swift has the same numbers). */
class AgeYearsTest {
    private val cal = Cal(TimeZone.of("Asia/Riyadh"))
    private val now = Moment(1_796_000_000.0)
    private val man = HealthspanProfile(30, Sex.MALE, 178.0, 75.0)
    private fun days(n: Int) = (0 until n).map { HealthspanDay(cal.addingDays(now, -it), 7.5, restingHR = 55.0, steps = 9000.0, zoneLowMin = 30.0, zoneHighMin = 5.0, strengthMin = 6.0) }

    @Test fun targetsAreNeutral() {
        for (i in HealthspanInput.entries) for (sex in Sex.entries) for (age in listOf(18.0, 42.5, 71.0)) assertEquals(0.0, WateenAge.years(i, WateenAge.target(i, sex, age), sex, age), 1e-9, "$i $age")
        fun t(i: HealthspanInput, age: Double) = WateenAge.target(i, Sex.MALE, age)
        assertEquals(100.0, t(HealthspanInput.ZONE_LOW, 20.0)); assertEquals(70.0, t(HealthspanInput.ZONE_LOW, 80.0)); assertEquals(10.0, t(HealthspanInput.ZONE_HIGH, 20.0)); assertEquals(7.0, t(HealthspanInput.ZONE_HIGH, 85.0))
        assertEquals(8000.0, t(HealthspanInput.STEPS, 40.0)); assertEquals(5600.0, t(HealthspanInput.STEPS, 66.0))
        assertEquals(46.0, VO2Max.recommended(18.0, Sex.MALE)); assertEquals(37.0, VO2Max.recommended(32.5, Sex.FEMALE)); assertEquals(21.0, VO2Max.recommended(100.0, Sex.MALE))
    }

    @Test fun yearsForEachHabit() {
        fun y(i: HealthspanInput, v: Double) = WateenAge.years(i, v, Sex.MALE, 30.0)
        assertEquals(1.06, y(HealthspanInput.SLEEP_HOURS, 6.0), 1e-9); assertEquals(-0.25, y(HealthspanInput.SLEEP_HOURS, 8.0), 1e-9); assertEquals(0.0, y(HealthspanInput.SLEEP_HOURS, 9.5))
        assertEquals(0.9, y(HealthspanInput.SLEEP_REGULARITY, 40.0), 1e-9); assertEquals(0.9, y(HealthspanInput.SLEEP_REGULARITY, 30.0), 1e-9)
        assertEquals(1.5, y(HealthspanInput.STRENGTH, 0.0), 0.01); assertEquals(y(HealthspanInput.STRENGTH, 120.0), y(HealthspanInput.STRENGTH, 200.0))
        assertEquals(20.5 * -ln(0.85), y(HealthspanInput.STEPS, 3000.0), 1e-9); assertEquals(y(HealthspanInput.STEPS, 16_000.0), y(HealthspanInput.STEPS, 10_000.0)); assertTrue(y(HealthspanInput.STEPS, 10_000.0) < -0.4)
        assertTrue(y(HealthspanInput.ZONE_LOW, 100.0) > y(HealthspanInput.ZONE_LOW, 600.0)); assertEquals(y(HealthspanInput.ZONE_LOW, 900.0), y(HealthspanInput.ZONE_LOW, 600.0))
        assertEquals(1.2, y(HealthspanInput.RESTING_HR, 70.0), 0.01); assertEquals(1.17, y(HealthspanInput.VO2_MAX, 40.5), 0.01)
        assertEquals(0.835, y(HealthspanInput.LEAN_MASS, 70.0), 0.01); assertEquals(-0.835 / 4, y(HealthspanInput.LEAN_MASS, 90.0), 0.01)
    }

    /** The four people in WHOOP's white paper, table 2, none of whom the weights were set from. */
    @Test fun publishedPeople() {
        val i = listOf(HealthspanInput.SLEEP_HOURS, HealthspanInput.SLEEP_REGULARITY, HealthspanInput.STEPS, HealthspanInput.ZONE_LOW, HealthspanInput.STRENGTH, HealthspanInput.VO2_MAX, HealthspanInput.RESTING_HR, HealthspanInput.LEAN_MASS, HealthspanInput.ZONE_HIGH)
        val people = listOf(
            Triple(Sex.MALE, listOf(6.35, 65.0, 5200.0, 69.0, 0.0, 42.4, 67.0, 73.9), 6.0), Triple(Sex.MALE, listOf(7.0, 67.0, 10_900.0, 141.0, 46.0, 46.8, 58.0, 81.0, 6.0), -1.6),
            Triple(Sex.FEMALE, listOf(6.35, 65.0, 5000.0, 46.0, 0.0, 30.2, 72.0, 62.2), 7.5), Triple(Sex.FEMALE, listOf(7.3, 68.0, 11_500.0, 124.0, 56.0, 40.0, 63.0, 73.0, 7.0), -1.6))
        val miss = people.map { (sex, v, theirs) -> abs(WateenAge.score(HealthspanAverages(i.zip(v).toMap(), false, 180), HealthspanProfile(30, sex, 175.0, 75.0))!!.gap - theirs) }
        assertTrue(miss.average() < 0.6, "$miss"); assertTrue(miss.max() < 1.3, "$miss")
    }

    @Test fun whoopReferenceCountsInFull() {
        val base = VO2Max.estimate(man, days(60), now, cal = cal)!!.value; val day = cal.addingDays(now, -3)
        val refs = listOf(VO2Reference(day, base - 6, VO2Reference.Kind.WHOOP), VO2Reference(day, 70.0, VO2Reference.Kind.LAB))
        assertEquals(base - 6, VO2Max.estimate(man, days(60), now, refs, cal)!!.value, 0.01)
        assertEquals(base + 3, VO2Max.estimate(man, days(60), now, listOf(VO2Reference(day, base + 6, VO2Reference.Kind.LAB)), cal)!!.value, 0.01)
        // Typed in this week, after the Sunday the age is worked out on: it still counts.
        val h = Healthspan.of(days(60), man, now, refs.take(1).map { it.copy(date = now) }, cal)
        assertEquals(base - 6, h.weeks[0].average.values[HealthspanInput.VO2_MAX]!!, 0.5)
    }

    @Test fun exactAgeAndSunday() {
        val birth = Moment(now.t - 30.5 * 365.25 * 86_400)
        val h = Healthspan.of(days(60), man.copy(birth = birth), now, emptyList(), cal); val end = WateenAge.lastUpdate(now, cal)
        assertEquals(end, h.weeks[0].end); assertEquals(end.since(birth) / 86_400 / 365.25, h.age!!.chronological, 1e-9)
        assertEquals(h.age!!.chronological - 7 / 365.25, h.weeks[1].age.chronological, 1e-3)
        assertEquals(30.0, Healthspan.of(days(60), man, now, emptyList(), cal).age!!.chronological)
        assertEquals(7, cal.weekday(end)); assertEquals(1, cal.weekday(end + 1.0)); assertTrue(end < now && now.since(end) < 7 * 86_400); assertEquals(end, WateenAge.lastUpdate(end + 1.0, cal))
        assertEquals(end + 1.0, h.weeks[0].shownFrom(cal))
        // Just unlocked: it doesn't wait for Sunday, and there is no week before it.
        val early = Healthspan.of(days(21), man, now, emptyList(), cal)
        assertEquals(now, early.weeks.single().end); assertEquals(end + 1.0, early.weeks[0].shownFrom(cal)); assertNull(Healthspan.of(days(10), man, now, emptyList(), cal).age)
    }

    @Test fun strengthIsWhoopsList() {
        for (n in listOf("Weightlifting", "Hot Yoga", "Barre3", "HIIT", "Box Fitness", "Functional Fitness", "Rucking", "Strength Trainer")) assertTrue(Healthspan.isStrength(n), n)
        for (n in listOf("Running", "Rowing", "Football", "Walking")) assertFalse(Healthspan.isStrength(n), n)
        assertTrue(Healthspan.isStrength("Push day", "gym"))
        // A recorded day without any counts as none.
        val row = Healthspan.days(emptyList(), listOf(DaySummary(cal.startOfDay(now), null, null, steps = 5000)), emptyList(), emptyMap(), cal.addingDays(now, -2), cal).single()
        assertEquals(0.0, row.strengthMin)
    }
}
