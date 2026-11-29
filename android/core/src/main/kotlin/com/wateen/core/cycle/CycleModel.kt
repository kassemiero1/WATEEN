package com.wateen.core.cycle

import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import com.wateen.core.time.swiftRounded

/** Menstrual cycle from logged period starts (CycleModel.swift). */
class CycleModel(periodStarts: List<Date>, val periodLength: Int = 5, val calendar: WCalendar = WCalendar.current) {
    enum class Phase(val raw: String, val title: String) {
        MENSTRUAL("menstrual", "Period"), FOLLICULAR("follicular", "Follicular"),
        OVULATION("ovulation", "Fertile window"), LUTEAL("luteal", "Luteal"),
    }

    val starts: List<Date> = periodStarts.map { calendar.startOfDay(it) }.distinct().sorted()

    val averageLength: Int
        get() {
            val gaps = starts.zipWithNext { a, b -> calendar.daysBetween(a, b) }.filter { it in 21..45 }.takeLast(6)
            if (gaps.isEmpty()) return 28
            return (gaps.sum().toDouble() / gaps.size).swiftRounded().toInt()
        }

    fun day(on: Date): Int? {
        val d = calendar.startOfDay(on)
        val last = starts.lastOrNull { it <= d } ?: return null
        return calendar.daysBetween(last, d) + 1
    }

    fun nextPeriod(after: Date): Date? {
        val last = starts.lastOrNull { it <= calendar.startOfDay(after) } ?: return null
        return calendar.addingDays(averageLength, last)
    }

    fun phase(on: Date): Phase? {
        val day = day(on) ?: return null
        val avg = averageLength
        if (day > avg) return Phase.LUTEAL
        val ovulation = avg - 14
        if (day <= periodLength) return Phase.MENSTRUAL
        if (day in (ovulation - 2)..(ovulation + 1)) return Phase.OVULATION
        return if (day < ovulation) Phase.FOLLICULAR else Phase.LUTEAL
    }
}
