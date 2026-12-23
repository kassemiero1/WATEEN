package com.wateen.app.lab

import com.wateen.app.band.BandStore
import com.wateen.shared.bakeoff.Bakeoff
import com.wateen.shared.bakeoff.BakeoffChoice
import com.wateen.shared.bakeoff.BakeoffMetric
import com.wateen.shared.bakeoff.BakeoffNight
import com.wateen.shared.bakeoff.BakeoffProfile
import com.wateen.shared.bakeoff.MetricBoard
import com.wateen.shared.bakeoff.ReferenceDay
import com.wateen.shared.health.Epoch
import com.wateen.shared.health.Person
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlinx.serialization.Serializable

/** The methods in use, the ones chosen by hand (none: the scoreboard decides) and the ones frozen after the WHOOP month. */
@Serializable
data class LabPicks(val manual: Map<BakeoffMetric, String> = emptyMap(), val choice: BakeoffChoice = BakeoffChoice(), val locked: BakeoffChoice? = null, val lockedOn: Moment? = null, val autoLocked: Boolean = false) {
    /** A pick saved before a metric became manual-only gives way to Wateen's own. */
    val inUse: BakeoffChoice get() = MetricBoard.MANUAL_ONLY.filter { it !in manual }.toSet().let { off -> BakeoffChoice(choice.ids - off, choice.cal - off, choice.blend - off) }
}

/** The scoreboard over every recorded night (BakeoffStore.swift). */
class Lab(private val store: BandStore, private val membershipEnd: () -> Moment? = { null }) {
    val picks get() = store.picks
    fun pick(m: BakeoffMetric, id: String?) { store.picks = picks.copy(manual = if (id == null) picks.manual - m else picks.manual + (m to id)) }
    fun lock(now: Moment) { store.picks = picks.copy(locked = picks.inUse, lockedOn = now) }
    fun unlock() { store.picks = picks.copy(locked = null, lockedOn = null) }

    /** Screenshots first: the person checked them. */
    fun references(cal: Cal): Map<Moment, ReferenceDay> = ReferenceDay.merge(listOf(
        store.screenshots().map { ReferenceDay(it.wakeDay, mapOf(BakeoffMetric.sleepTime to it.asleepMinutes), it, sources = listOf("screenshot")) },
        store.whoop()?.let { ReferenceDay.from(it, cal) }.orEmpty()), cal)

    fun nights(now: Moment, cal: Cal, days: Int = 60): List<BakeoffNight> = (days - 1 downTo 0).mapNotNull { back ->
        val day = cal.startOfDay(now, -back)
        val window = Epoch.build(store.records(day - 6 * 3600.0, day + 14 * 3600.0))
        if (window.size < 360) null else BakeoffNight(day, window, Epoch.build(store.records(day, day + 86400.0)))
    }

    /** Slow: scores every method on every night, then puts the closest in use. */
    fun run(person: Person, now: Moment, cal: Cal = Cal()): List<MetricBoard> {
        val boards = Bakeoff.run(nights(now, cal), references(cal), BakeoffProfile(person.age, person.female, person.weightKg, person.heightCm), person.sleepNeed, cal)
        val p = picks; val next = BakeoffChoice.from(boards, { p.manual[it] }, p.locked)
        // Three days after the membership ends there are no new WHOOP numbers: the picks stay as they stand.
        val over = p.locked == null && !p.autoLocked && membershipEnd()?.let { now >= it + 3 * 86400.0 } == true && boards.any { it.winner != null }
        store.picks = if (over) p.copy(choice = next, locked = next, lockedOn = now, autoLocked = true) else p.copy(choice = next)
        return boards
    }
}
