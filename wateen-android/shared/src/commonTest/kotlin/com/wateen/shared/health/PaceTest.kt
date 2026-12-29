package com.wateen.shared.health

import com.wateen.shared.age.Healthspan
import com.wateen.shared.age.HealthspanDay
import com.wateen.shared.age.HealthspanProfile
import com.wateen.shared.age.Sex
import com.wateen.shared.age.WateenAge
import com.wateen.shared.age.ZoneSpan
import com.wateen.shared.band.BandRecord
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.TimeZone

/** When Pace of Aging opens (HealthspanTests.testNeedsEnoughDays). */
class PaceTest {
    private val cal = Cal(TimeZone.of("Asia/Riyadh"))
    private val now = Moment(1_796_000_000.0)
    private val p = HealthspanProfile(30, Sex.MALE, 178.0, 75.0)
    private fun days(back: IntRange, rhr: Double = 55.0, sleep: Double = 7.5) = back.map { HealthspanDay(cal.addingDays(now, -it), sleep, restingHR = rhr, steps = 9000.0, zoneLowMin = 30.0, zoneHighMin = 5.0, strengthMin = 6.0) }
    private fun age(d: List<HealthspanDay>) = WateenAge.compute(d, p, now, cal = cal).first

    @Test fun opensWithTheAge() {
        assertNull(age(days(0..9)))
        assertEquals(1.0, age(days(0..20))!!.pace!!, 1e-9)
        assertTrue(age(days(0..19, 75.0, 5.0) + days(20..44))!!.pace!! > 1.1)
        // The band left off lately: an age, but no pace.
        val off = age(days(15..89)); assertNotNull(off); assertNull(off.pace)
    }

    /** Zone minutes count during activities only: a fast heart at rest for 5 minutes is none. */
    @Test fun zoneMinutesAreThoseOfActivities() {
        val day = cal.startOfDay(now); val zones = HeartZones(60.0, 190.0)
        fun hr(s: Int) = when (s) { in 7200 until 7500 -> 145; in 14_400 until 16_200 -> 140; in 21_600 until 22_200 -> 125; else -> 65 }
        val r = (0 until 28_800).map { s -> BandRecord(day + s.toDouble(), hr(s)) }
        val found = assertNotNull(ZoneSpan.of(day, r, zones, ZoneSpan.RULE, 30))
        assertEquals(30.0, found.low + found.high, 1.0); assertEquals(145.0, found.maxHR)
        // One added by hand counts too.
        val added = ZoneSpan.of(day, r, zones, ZoneSpan.RULE, 30, logged = listOf((day + 21_600.0)..(day + 22_200.0)))!!
        assertEquals(40.0, added.low + added.high, 1.0)
        // Minutes saved before the rule covered the whole day: only that day's highest heart rate is used.
        fun row(z: ZoneSpan) = Healthspan.days(emptyList(), emptyList(), listOf(z), emptyMap(), day - 86_400.0, cal).single()
        assertEquals(found.low, row(found).zoneLowMin); assertNull(row(found.copy(stamp = "1-2")).zoneLowMin); assertEquals(145.0, row(found.copy(stamp = "1-2")).maxHR)
    }
}
