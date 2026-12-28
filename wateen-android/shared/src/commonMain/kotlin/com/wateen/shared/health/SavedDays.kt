package com.wateen.shared.health

import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.serialization.Serializable

/**
 * Finished days, brought up to date. A day's record was written only while the day was still going, so whatever the
 * band sent after the next sleep began never reached it. A finished day is now worked out again, with the same
 * formulas, whenever more of its hours have arrived. Port of SavedDays.swift.
 */
object SavedDays {
    /** What a day was last worked out from, and when. */
    @Serializable
    data class Mark(val day: Moment, val stamp: String, val at: Moment)

    /** Days worked out in one pass, so opening the app never waits for a month of them. */
    const val PER_PASS = 3
    /** A day that ended today shares its last file with today, which keeps growing. */
    const val GROWING_GAP = 1800.0
    /** Older days are looked at once; the band doesn't hold more than this. */
    const val RECENT = 30 * 86400.0

    /** The finished band days whose records changed since they were worked out, oldest first. [stamp]: the day's records now, and whether they can still grow because of today. */
    fun due(days: List<DaySummary>, today: Moment, marks: List<Mark>, now: Moment, stamp: (DaySummary) -> Pair<String, Boolean>?): List<Pair<DaySummary, String>> {
        val byDay = marks.associateBy { it.day }; val out = mutableListOf<Pair<DaySummary, String>>()
        for (d in days.sortedBy { it.day.t }) {
            if (d.source != null || d.day >= today) continue
            val mark = byDay[d.day]
            if (mark != null && now.since(d.day) > RECENT) continue
            val (s, growing) = stamp(d) ?: continue
            if (mark != null && (mark.stamp == s || (growing && now.since(mark.at) < GROWING_GAP))) continue
            out += d to s
            if (out.size == PER_PASS) break
        }
        return out
    }

    /** The saved day with its whole day's numbers. A saved recovery is the morning's and stays; what can't be worked out keeps what was saved. */
    fun finished(saved: DaySummary, strain: Double?, recovery: Int?, steps: Int?, kcal: Double?) =
        saved.copy(strain = strain ?: saved.strain, recovery = saved.recovery ?: recovery, steps = steps ?: saved.steps, kcal = kcal ?: saved.kcal)

    /** Brings finished days up to date. Null: nothing to do, else the marks to keep. */
    fun update(marks: List<Mark>, store: DayStore, naps: NapFinder, person: Person, now: Moment, cal: Cal): List<Mark>? {
        val nights = store.nights(); val today = TrackingDay.current(now, nights, cal).label; val midnight = cal.startOfDay(now)
        val due = due(store.days(), today, marks, now) { d ->
            TrackingDay.span(d.day, nights, cal, now)?.let { s -> val end = s.until(now); "${store.stamp(s.start, end)}|${s.start.t.toLong()}|${end.t.toLong()}" to (end >= midnight) }
        }
        if (due.isEmpty()) return null
        val done = due.map { (saved, stamp) ->
            PastDay.of(store, naps, person, saved.day, now, cal)?.takeIf { it.measured }?.let { p ->
                val new = finished(saved, p.score?.strain, p.own?.score, p.steps, p.kcal)
                // Nothing saved: tried again next time.
                if (new != saved && !store.save(new, cal)) return@map null
                p.score?.let { store.save(ZoneDay(saved.day, it.zoneMinutes), cal) }
            }
            Mark(saved.day, stamp, now)
        }.filterNotNull()
        val days = done.map { it.day }.toSet()
        return (marks.filter { it.day !in days } + done).sortedBy { it.day.t }.takeLast(400)
    }
}
