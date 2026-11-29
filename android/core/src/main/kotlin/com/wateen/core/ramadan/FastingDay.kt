package com.wateen.core.ramadan

import java.time.Instant
import java.time.ZoneId

// Ported from WateenCore/Ramadan/Ramadan.swift. Times are set by the person
// (suhoor ends / iftar), so no location or prayer times are needed.

class FastingDay(nowMs: Long, suhoorEndMinutes: Int, iftarMinutes: Int, zone: ZoneId = ZoneId.systemDefault()) {
    enum class State { FASTING, EATING }

    val state: State
    val fastStartMs: Long
    val iftarMs: Long
    val nextChangeMs: Long
    /** 0..1 through the fast; null while eating. */
    val progress: Double?

    init {
        val day = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().atStartOfDay(zone)
        fun at(minutes: Int, base: java.time.ZonedDateTime) = base.plusMinutes(minutes.toLong()).toInstant().toEpochMilli()
        val todayStart = at(suhoorEndMinutes, day)
        val todayIftar = at(iftarMinutes, day)
        if (nowMs in todayStart until todayIftar) {
            state = State.FASTING
            fastStartMs = todayStart; iftarMs = todayIftar; nextChangeMs = todayIftar
            progress = (nowMs - todayStart).toDouble() / (todayIftar - todayStart)
        } else {
            state = State.EATING
            val base = if (nowMs < todayStart) day else day.plusDays(1)
            fastStartMs = at(suhoorEndMinutes, base); iftarMs = at(iftarMinutes, base); nextChangeMs = fastStartMs
            progress = null
        }
    }

    val fastLengthMs: Long get() = iftarMs - fastStartMs
}
