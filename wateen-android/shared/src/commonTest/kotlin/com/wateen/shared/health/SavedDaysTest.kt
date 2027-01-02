package com.wateen.shared.health

import com.wateen.shared.band.BandRecord
import com.wateen.shared.band.MotionState
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.test.*
import kotlinx.datetime.TimeZone

/** Finished days worked out again when more of their hours arrive. The first cases are SavedDaysTests.swift's. Made-up days. */
class SavedDaysTest {
    private val t0 = Moment(1_800_000_000.0)
    private fun at(d: Double) = t0 + d * 86400.0
    private fun day(d: Double, source: String? = null) = DaySummary(at(d), 8.0, 60, source, 3000, 2000.0)
    private fun mark(d: Double, checked: Double) = SavedDays.Mark(at(d), "a", at(checked))
    private fun due(days: List<DaySummary>, marks: List<SavedDays.Mark>, now: Double, stamp: String = "a", growing: Boolean = false) =
        SavedDays.due(days, at(10.0), marks, at(now)) { stamp to growing }.map { it.first.day }

    @Test fun onlyFinishedBandDaysOldestFirstAFewAtATime() {
        val days = listOf(day(10.0), day(8.0), day(5.0, "whoop"), day(9.0), day(6.0), day(7.0))
        assertEquals(listOf(at(6.0), at(7.0), at(8.0)), due(days, emptyList(), 10.5))
        assertEquals(listOf(at(9.0)), due(days, listOf(6.0, 7.0, 8.0).map { mark(it, 10.5) }, 10.5))
    }

    @Test fun aDayComesBackWhenMoreOfItArrives() {
        assertEquals(emptyList(), due(listOf(day(9.0)), listOf(mark(9.0, 10.1)), 10.2))
        assertEquals(listOf(at(9.0)), due(listOf(day(9.0)), listOf(mark(9.0, 10.1)), 10.2, "b"))
    }

    @Test fun aDayThatSharesTodaysFileWaitsHalfAnHour() {
        val marks = listOf(mark(9.0, 10.1)); val minute = 1.0 / 1440
        assertEquals(emptyList(), due(listOf(day(9.0)), marks, 10.1 + 29 * minute, "b", true))
        assertEquals(listOf(at(9.0)), due(listOf(day(9.0)), marks, 10.1 + 31 * minute, "b", true))
        assertEquals(listOf(at(9.0)), due(listOf(day(9.0)), marks, 10.1 + minute, "b"))
    }

    @Test fun anOldDayIsLookedAtOnce() {
        assertEquals(listOf(at(-40.0)), due(listOf(day(-40.0)), emptyList(), 10.0))
        assertEquals(emptyList(), due(listOf(day(-40.0)), listOf(mark(-40.0, 1.0)), 10.0, "b"))
    }

    @Test fun theMorningsRecoveryAndWhatCantBeWorkedOutStay() {
        assertEquals(DaySummary(at(9.0), 12.5, 60, steps = 9000, kcal = 2000.0), SavedDays.finished(day(9.0), 12.5, 40, 9000, null))
        assertEquals(DaySummary(at(9.0), null, 40, kcal = 2100.0), SavedDays.finished(DaySummary(at(9.0), null, null), null, 40, null, 2100.0))
    }

    // The whole way: the band sends an evening after the next sleep has begun.
    private val cal = Cal(TimeZone.of("Asia/Riyadh"))
    private val day0 = cal.startOfDay(Moment(1_792_886_400.0))
    private fun hour(day: Int, h: Double) = day0 + day * 86400.0 + h * 3600

    private inner class Memory : DayStore {
        var records = emptyList<BandRecord>(); var nights = emptyList<SleepNight>(); var days = emptyList<DaySummary>(); var zones = emptyList<ZoneDay>(); var full = true
        override fun records(from: Moment, to: Moment) = records.filter { it.time >= from && it.time <= to }
        override fun stamp(from: Moment, to: Moment) = "${records.count { it.time >= cal.startOfDay(from) && it.time < cal.startOfDay(to, 1) }}"
        override fun nights() = nights; override fun days() = days; override fun zones() = zones
        override fun save(night: SleepNight, cal: Cal) = Upsert.night(nights, night, cal)?.let { nights = it; true } ?: false
        override fun save(day: DaySummary, cal: Cal): Boolean { if (full) days = Upsert.day(days, day, cal); return full }
        override fun save(zones: ZoneDay, cal: Cal): Boolean { this.zones = Upsert.zones(this.zones, zones, cal); return true }
    }

    private val all = run {
        var steps = 0
        generateSequence(hour(0, 0.0).t) { it + 5 }.takeWhile { it < hour(4, 21.0).t }.map { t ->
            val h = (t - day0.t) / 3600 % 24; val asleep = h < 6.5 || h >= 23; val run = h in 18.0..18.7
            if (run) steps += 14 else if (!asleep && (t / 5).toLong() % 4 == 0L) steps += 1
            val bpm = if (asleep) 54.0 else if (run) 150.0 else 78.0 + (t / 5).toLong() % 3
            BandRecord(Moment(t), bpm.toInt(), List(5) { 60000 / bpm + 20 * ((t.toLong() + it) % 3 - 1) }, steps, 0, if (asleep) 34.5 else 32.0,
                if (asleep) MotionState.SLEEP else MotionState.WAKE, if (asleep) 0.004 else if (run) 0.5 else 0.12)
        }.toList()
    }

    @Test fun anEveningThatArrivesAfterTheNextSleepCounts() {
        val store = Memory(); val naps = NapFinder(store); val person = Person(31)
        // At 5 PM each day; then day 2's evening stays on the band until day 3 is under way.
        val gap = hour(2, 17.0)..hour(2, 22.9)
        for (d in 0..2) { store.records = all.filter { it.time < hour(d, 17.0) }; Today.of(store, naps, person, hour(d, 17.0), cal) }
        val late = { t: Moment -> t.t >= gap.start.t && t.t <= gap.endInclusive.t }
        store.records = all.filter { it.time < hour(3, 10.0) && !late(it.time) }
        Today.of(store, naps, person, hour(3, 10.0), cal)
        fun saved(d: Int) = store.days.first { cal.sameDay(it.day, hour(d, 0.0)) }
        val before = saved(2)
        val marks = SavedDays.update(emptyList(), store, naps, person, hour(3, 10.0), cal)!!
        assertEquals(null, SavedDays.update(marks, store, naps, person, hour(3, 10.0), cal), "nothing new")

        store.records = all.filter { it.time < hour(3, 11.0) }
        val again = SavedDays.update(marks, store, naps, person, hour(3, 11.0), cal)!!
        val after = saved(2)
        assertTrue(after.strain!! > before.strain!! + 1, "the run counts: ${before.strain} to ${after.strain}")
        assertTrue(after.steps!! > before.steps!! + 5000 && after.kcal!! > before.kcal!!)
        assertEquals(before.recovery, after.recovery)
        assertEquals(PastDay.of(store, naps, person, hour(2, 0.0), hour(3, 11.0), cal)!!.steps, after.steps)
        assertEquals(null, SavedDays.update(again, store, naps, person, hour(3, 11.0), cal))
    }

    @Test fun aDayThatCouldntBeSavedIsTriedAgain() {
        val store = Memory(); val naps = NapFinder(store); val person = Person(31)
        store.records = all.filter { it.time < hour(1, 12.0) }; Today.of(store, naps, person, hour(1, 12.0), cal)
        store.records = all.filter { it.time < hour(2, 10.0) }; Today.of(store, naps, person, hour(2, 10.0), cal)
        store.full = false
        val marks = SavedDays.update(emptyList(), store, naps, person, hour(2, 10.0), cal)!!
        assertTrue(marks.none { cal.sameDay(it.day, hour(1, 0.0)) })
        store.full = true
        assertTrue(SavedDays.update(marks, store, naps, person, hour(2, 10.0), cal)!!.any { cal.sameDay(it.day, hour(1, 0.0)) })
    }

    @Test fun anEveningThatNeverArrivesIsFilledFromItsSteps() {
        val store = Memory(); val naps = NapFinder(store); val person = Person(31); val now = hour(3, 11.0)
        for (d in 0..3) { store.records = all.filter { it.time < hour(d, 10.0) }; Today.of(store, naps, person, hour(d, 10.0), cal) }
        fun day(records: List<BandRecord>, at: Moment = now): PastDay { store.records = records; return PastDay.of(store, naps, person, hour(2, 0.0), at, cal)!! }
        val known = all.filter { it.time < now }
        val full = day(known); val part = day(known.filter { it.time < hour(2, 15.0) || it.time >= hour(2, 21.0) })
        // The same with the steps lost too: a counter that stood still says nothing was walked.
        val lost = known.first { it.time >= hour(2, 21.0) }.steps!! - known.last { it.time < hour(2, 15.0) }.steps!!
        val still = day(known.filter { it.time < hour(2, 15.0) || it.time >= hour(2, 21.0) }.map { if (it.time >= hour(2, 21.0)) it.copy(steps = it.steps!! - lost) else it })
        assertTrue(part.strain!! > still.strain!! && part.kcal!! > still.kcal!!, "its steps count: ${still.strain} to ${part.strain}")
        assertTrue(part.score!!.zoneMinutes.sum() < full.score!!.zoneMinutes.sum(), "zones stay as measured")
        assertEquals(full.sleepPercent, part.sleepPercent); assertEquals(full.recovery, part.recovery)
        // The day still going is left alone: its hours may still arrive.
        val evening = all.filter { it.time < hour(2, 15.0) || (it.time >= hour(2, 21.0) && it.time < hour(2, 22.0)) }
        val open = day(evening, hour(2, 22.0))
        val usual = Baseline(store.nights.filter { it.outOfBed < open.night!!.outOfBed }).effortRestingHR ?: open.night!!.effortRestHR!!
        assertEquals(null, open.span.end)
        assertEquals(StrainScore.of(Epoch.build(store.records(open.span.start, hour(2, 22.0))), usual, 31, false, open.zones).load, open.score!!.load, 1e-9)
    }
}
