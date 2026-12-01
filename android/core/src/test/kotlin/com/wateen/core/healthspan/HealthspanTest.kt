package com.wateen.core.healthspan

import com.wateen.core.nutrition.BiologicalSex
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import java.time.ZoneId
import kotlin.math.ln
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HealthspanTest {
    private val cal = WCalendar(ZoneId.of("Asia/Riyadh"))
    private val today = Date(1_796_000_000.0)
    private val man = HealthspanProfile(30, BiologicalSex.MALE, 178.0, 75.0)

    private fun days(
        n: Int, rhr: Double = 55.0, sleep: Double = 7.5, steps: Double = 9000.0, low: Double = 30.0, high: Double = 5.0,
        strength: Double? = 6.0, maxHR: Double? = null,
    ) = (0 until n).map { i ->
        val d = cal.addingDays(-i, today)
        val onset = cal.bySetting(23, 30, 0, cal.addingDays(-1, d))
        HealthspanDay(d, sleep, onset, onset + (sleep * 3600 + 1200), null, rhr, steps, low, high, strength, if (i == 3) maxHR else null)
    }

    @Test fun nesWorkedExamples() {
        assertEquals(52.8, VO2Max.nes(24, BiologicalSex.MALE, 23.8, 68.0, 8.5), 0.1)
        assertEquals(45.8, VO2Max.nes(22, BiologicalSex.FEMALE, 22.0, 58.0, 14.5), 0.1)
        assertEquals(33.3, VO2Max.nes(55, BiologicalSex.MALE, 30.0, 78.0, 1.0), 0.1)
        assertEquals(58.14, VO2Max.uth(190.0, 50.0), 0.01)
    }

    @Test fun activityIndex() {
        assertEquals(1.0, VO2Max.activityIndex(days(28, low = 0.0, high = 0.0)))
        assertEquals(14.5, VO2Max.activityIndex(days(28)))
        assertEquals(9.0, VO2Max.activityIndex(days(28, low = 20.0, high = 0.0)))
        assertNull(VO2Max.activityIndex(days(3)))
    }

    @Test fun vo2AndCalibration() {
        val base = VO2Max.estimate(man, days(60), today, calendar = cal)!!
        assertNull(base.uth); assertEquals(5.8, base.error)
        assertNotNull(VO2Max.estimate(man, days(30, maxHR = 192.0), today, calendar = cal)!!.uth)
        val ref = VO2Reference(cal.addingDays(-10, today), base.value + 6, VO2Reference.Kind.LAB)
        val c = VO2Max.estimate(man, days(60), today, listOf(ref), cal)!!
        assertEquals(3.0, c.value - base.value, 0.01)
        assertEquals(45.2, VO2Max.norm(30, BiologicalSex.MALE), 0.01)
    }

    @Test fun targetsNeutralAndSteps() {
        for (i in HealthspanInput.entries) assertEquals(0.0, WateenAge.rawYears(i, WateenAge.target(i, BiologicalSex.MALE, 30), BiologicalSex.MALE, 30), 1e-9)
        assertEquals(50 * -ln(0.85), WateenAge.rawYears(HealthspanInput.STEPS, 3000.0, BiologicalSex.MALE, 30), 1e-9)
    }

    @Test fun goodAndBadHabits() {
        val good = WateenAge.compute(days(90, rhr = 50.0, sleep = 7.8, steps = 11000.0, low = 40.0, high = 10.0, strength = 9.0), man, today, calendar = cal).age!!
        val bad = WateenAge.compute(days(90, rhr = 72.0, sleep = 5.5, steps = 3500.0, low = 2.0, high = 0.0, strength = 0.0), man, today, calendar = cal).age!!
        assertTrue(good.age < 30); assertTrue(bad.age > 33)
        assertEquals(1.0, good.pace!!, 0.01)
        assertEquals(good.gap, good.contributions.sumOf { it.years }, 1e-9)
    }

    @Test fun paceAndMinimums() {
        val d = days(30, rhr = 52.0, steps = 11000.0, low = 40.0, high = 10.0) +
            days(180, rhr = 70.0, sleep = 6.0, steps = 4000.0, low = 5.0, high = 0.0).drop(30)
        assertTrue(WateenAge.compute(d, man, today, calendar = cal).age!!.pace!! < 0.9)
        assertNull(WateenAge.compute(days(10), man, today, calendar = cal).age)
        assertNull(WateenAge.compute(days(30), man, today, calendar = cal).age!!.pace)
        assertEquals(100.0, WateenAge.regularity(days(14), cal)!!, 0.01)
    }
}
