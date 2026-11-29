package com.wateen.core.sky

import com.wateen.core.time.Date
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

// Sky/SolarMath.swift and SunTimes.swift: the NOAA low-precision solar model,
// used for the default iftar time (sunset in Riyadh). Runs on device.

data class Coordinates(val latitude: Double, val longitude: Double, val elevation: Double = 0.0)

internal object SolarMath {
    fun dtr(d: Double) = d * Math.PI / 180
    fun rtd(r: Double) = r * 180 / Math.PI
    fun fixAngle(a: Double) = a - 360 * floor(a / 360)
    fun fixHour(h: Double) = h - 24 * floor(h / 24)

    fun julianDate(year: Int, month: Int, day: Int): Double {
        var y = year.toDouble(); var m = month.toDouble()
        if (m <= 2) { y -= 1; m += 12 }
        val a = floor(y / 100)
        val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    /** Declination (degrees) and equation of time (hours). */
    fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sin(dtr(g)) + 0.020 * sin(dtr(2 * g)))
        val e = 23.439 - 0.00000036 * d
        val ra = fixHour(rtd(atan2(cos(dtr(e)) * sin(dtr(l)), cos(dtr(l)))) / 15)
        val eqt = q / 15 - ra
        val decl = rtd(asin(sin(dtr(e)) * sin(dtr(l))))
        return decl to eqt
    }
}

internal class SolarDay(val coordinates: Coordinates, val year: Int, val month: Int, val day: Int) {
    private val jd = SolarMath.julianDate(year, month, day) - coordinates.longitude / (15 * 24)

    fun noon(guess: Double = 12.0): Double = SolarMath.fixHour(12 - SolarMath.sunPosition(jd + guess / 24).second)

    fun time(depression: Double, guess: Double, beforeNoon: Boolean): Double? {
        val lat = SolarMath.dtr(coordinates.latitude)
        val decl = SolarMath.dtr(SolarMath.sunPosition(jd + guess / 24).first)
        val x = (-sin(SolarMath.dtr(depression)) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat))
        if (x < -1 || x > 1) return null
        val t = SolarMath.rtd(acos(x)) / 15
        val n = noon(guess)
        return if (beforeNoon) n - t else n + t
    }

    val horizonDepression: Double get() = 0.833 + 0.0347 * sqrt(max(0.0, coordinates.elevation))

    fun date(localMeanHours: Double): Date {
        val midnightUTC = java.time.LocalDate.of(year, month, day).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond().toDouble()
        return Date(midnightUTC + (localMeanHours - coordinates.longitude / 15) * 3600)
    }
}

class SunTimes(coordinates: Coordinates, year: Int, month: Int, day: Int) {
    val firstLight: Date?
    val sunrise: Date?
    val morningGoldenHourEnd: Date?
    val solarNoon: Date
    val eveningGoldenHourStart: Date?
    val sunset: Date?
    val lastLight: Date?

    init {
        val d = SolarDay(coordinates, year, month, day)
        fun solve(depression: Double, guess: Double, morning: Boolean): Date? {
            var h: Double? = guess
            repeat(2) { h = d.time(depression, h ?: guess, morning) }
            return h?.let { d.date(it) }
        }
        var noonH = 12.0
        repeat(2) { noonH = d.noon(noonH) }
        firstLight = solve(6.0, 5.5, true)
        sunrise = solve(d.horizonDepression, 6.0, true)
        morningGoldenHourEnd = solve(-6.0, 7.0, true)
        solarNoon = d.date(noonH)
        eveningGoldenHourStart = solve(-6.0, 17.0, false)
        sunset = solve(d.horizonDepression, 18.0, false)
        lastLight = solve(6.0, 18.5, false)
    }

    val dayLength: Double? get() { val r = sunrise ?: return null; val s = sunset ?: return null; return s.timeIntervalSince(r) }
}
