package com.wateen.shared.health

import com.wateen.shared.band.BandRecord
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.serialization.Serializable

/** Minutes in each of the five heart rate zones on one day. */
@Serializable
data class ZoneDay(val day: Moment, val minutes: List<Double>)

/** What the phone keeps, as the day's numbers need it. A save returns false when nothing was written. */
interface DayStore {
    fun records(from: Moment, to: Moment): List<BandRecord>
    /** Changes when more of a stretch's records arrive, so an answer worked out from them can be kept. */
    fun stamp(from: Moment, to: Moment): String
    fun nights(): List<SleepNight>
    fun days(): List<DaySummary>
    fun zones(): List<ZoneDay>
    fun save(night: SleepNight, cal: Cal): Boolean
    fun save(day: DaySummary, cal: Cal): Boolean
    fun save(zones: ZoneDay, cal: Cal): Boolean
}

/** How a list changes when something is saved: BandStore.upsert on the iPhone. */
object Upsert {
    /**
     * The same sleep found again replaces itself. One night per wake-up date, but a shorter
     * sleep never replaces a longer one that day. null: nothing to save.
     */
    fun night(all: List<SleepNight>, night: SleepNight, cal: Cal): List<SleepNight>? {
        fun overlaps(n: SleepNight) = n.inBed < night.outOfBed && night.inBed < n.outOfBed
        fun sameDay(n: SleepNight) = cal.sameDay(n.outOfBed, night.outOfBed)
        if (all.any { sameDay(it) && !overlaps(it) && it.asleepMinutes > night.asleepMinutes }) return null
        return (all.filter { !overlaps(it) && !sameDay(it) } + night).sortedBy { it.outOfBed.t }
    }

    fun day(all: List<DaySummary>, day: DaySummary, cal: Cal): List<DaySummary> =
        (all.filter { !cal.sameDay(it.day, day.day) } + day).sortedBy { it.day.t }

    /** Two weeks are kept. */
    fun zones(all: List<ZoneDay>, day: ZoneDay, cal: Cal): List<ZoneDay> =
        (all.filter { !cal.sameDay(it.day, day.day) && it.day >= cal.startOfDay(day.day, -14) } + day).sortedBy { it.day.t }
}
