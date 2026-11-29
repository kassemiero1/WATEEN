package com.wateen.android.l10n

import android.icu.util.IslamicCalendar
import android.icu.util.ULocale
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToLong

// MARK: One place for numbers, durations, units, times and dates
// Port of Wateen/Services/Fmt.swift: Western digits first, converted last;
// Gregorian calendar; units in the chosen language.

object Fmt {
    val arabic: Boolean get() = L10n.isArabic
    val zone: ZoneId get() = ZoneId.systemDefault()
    private val locale: Locale get() = if (arabic) Locale.forLanguageTag("ar") else Locale.US

    private fun r(v: Double): Long = v.roundToLong()

    // Durations

    /** "7h 13m" / "7 س 13 د"; a zero part is dropped. */
    fun duration(minutes: Double): String {
        val total = maxOf(0L, r(minutes))
        val h = total / 60; val m = total % 60
        if (arabic) {
            if (h == 0L) return "$m د".displayDigits()
            if (m == 0L) return "$h س".displayDigits()
            return "$h س $m د".displayDigits()
        }
        if (h == 0L) return "${m}m"
        if (m == 0L) return "${h}h"
        return "${h}h %02dm".format(Locale.US, m)
    }

    fun durationHours(hours: Double) = duration(hours * 60)
    fun duration(d: com.wateen.core.time.Date, from: com.wateen.core.time.Date) = duration(d.timeIntervalSince(from) / 60)

    /** Spoken form for TalkBack: "7 h 13 min" / "7 ساعات و13 دقيقة". */
    fun spokenDuration(minutes: Double): String {
        val total = maxOf(0L, r(minutes)).toInt()
        val h = total / 60; val m = total % 60
        if (!arabic) return tr("%lld h %lld min", h, m)
        fun count(n: Int, one: String, two: String, few: String) = when (n) {
            1 -> one
            2 -> two
            in 3..10 -> "$n $few".displayDigits()
            else -> "$n $one".displayDigits()
        }
        val hs = count(h, "ساعة", "ساعتين", "ساعات"); val ms = count(m, "دقيقة", "دقيقتين", "دقائق")
        if (h == 0) return ms
        if (m == 0) return hs
        return "$hs و$ms"
    }

    fun litres(v: Double) = tr("%@ L", rawDecimal(v, 1))

    /** Serving sizes: "1 plate (400 g)" -> "صحن (400 غ)". Known ones from the catalog, others get their units swapped. */
    fun serving(s: String): String {
        val t = tr(s)
        if (!arabic || t.latinDigits() != s.latinDigits()) return t
        var out = s
        for ((en, ar) in listOf("serving" to "حصة", "ml" to "مل", "kcal" to "سعرة", "g" to "غ", "oz" to "أونصة"))
            out = out.replace(Regex("\\b$en\\b"), ar)
        return out.displayDigits()
    }

    /** A value with a unit name from the core ("min", "ms", "bpm", "h", "%"). */
    fun amount(v: Double, unit: String): String = when (unit) {
        "min" -> minutes(v)
        "ms" -> ms(v)
        "bpm" -> bpm(v)
        "h" -> durationHours(v)
        "%" -> percent(v)
        "" -> number(v)
        else -> number(v) + " " + tr(unit)
    }

    /** File sizes: "12.4 MB" / "12.4 ميجابايت". */
    fun bytes(count: Long): String {
        val units = if (arabic) listOf("بايت", "كيلوبايت", "ميجابايت", "جيجابايت") else listOf("bytes", "KB", "MB", "GB")
        var v = count.toDouble(); var i = 0
        while (v >= 1000 && i < units.size - 1) { v /= 1000; i++ }
        return ((if (i == 0) v.toLong().toString() else rawDecimal(v, if (v < 10) 1 else 0)) + " " + units[i]).displayDigits()
    }

    fun minutes(v: Double) = tr("%lld min", r(v))
    fun bpm(v: Double) = tr("%lld bpm", r(v))
    fun bpm(v: Int) = tr("%lld bpm", v)
    fun ms(v: Double) = tr("%lld ms", r(v))
    fun kcal(v: Double) = tr("%lld kcal", r(v))
    fun grams(v: Double) = tr("%lld g", r(v))
    fun mg(v: Double) = tr("%lld mg", r(v))
    fun ml(v: Double) = tr("%lld ml", r(v))
    fun percent(v: Double) = "${r(v)}%".displayDigits()

    /** A plain number with grouping: "12,480". */
    fun number(v: Double): String = "%,d".format(Locale.US, r(v)).displayDigits()
    fun number(v: Int) = number(v.toDouble())

    fun decimal(v: Double, digits: Int = 1) = rawDecimal(v, digits).displayDigits()
    fun rawDecimal(v: Double, digits: Int = 1): String = "%.${digits}f".format(Locale.US, v)

    /** Signed difference with a real minus: "+0.3", "−0.2". */
    fun signed(v: Double, digits: Int = 1): String {
        val p = 10.0.pow(digits); val rv = Math.round(v * p) / p
        return (if (rv > 0) "+" else if (rv < 0) "−" else "") + decimal(abs(rv), digits)
    }

    /** Water: "250 ml", "1.25 L". */
    fun water(ml: Double): String = if (ml < 1000) ml(ml) else tr("%@ L", litresNumber(ml))

    fun litresNumber(ml: Double): String {
        var s = rawDecimal(ml / 1000, 2)
        while (s.endsWith("0")) s = s.dropLast(1)
        if (s.endsWith(".")) s = s.dropLast(1)
        return s.displayDigits()
    }

    // Times and dates

    private fun z(ms: Long): ZonedDateTime = Instant.ofEpochMilli(ms).atZone(zone)

    /** "6:42 AM" / "6:42 ص". */
    fun time(ms: Long): String = DateTimeFormatter.ofPattern("h:mm a", locale).format(z(ms)).displayDigits()

    fun time(minutesOfDay: Int): String =
        time(LocalDate.now(zone).atStartOfDay(zone).plusMinutes(minutesOfDay.toLong()).toInstant().toEpochMilli())

    /** "Nov 29, 2026" / "29 نوفمبر 2026". */
    fun date(ms: Long): String =
        DateTimeFormatter.ofPattern(if (arabic) "d MMMM y" else "d MMM y", locale).format(z(ms)).displayDigits()

    /** "Sunday, November 29" / "الأحد، 29 نوفمبر". */
    fun weekdayDayMonth(ms: Long): String =
        DateTimeFormatter.ofPattern(if (arabic) "EEEE، d MMMM" else "EEEE, MMMM d", locale).format(z(ms)).displayDigits()

    /** "Sun 29 Nov" style short day label. */
    fun shortDay(ms: Long): String =
        DateTimeFormatter.ofPattern(if (arabic) "EEE d MMM" else "EEE, MMM d", locale).format(z(ms)).displayDigits()

    fun weekdayShort(ms: Long): String = z(ms).dayOfWeek.getDisplayName(TextStyle.SHORT, locale)

    fun dateTime(ms: Long) = date(ms) + (if (arabic) "، " else ", ") + time(ms)

    /** "November 28, 2026" / "28 نوفمبر 2026". */
    fun longDate(ms: Long): String =
        DateTimeFormatter.ofPattern(if (arabic) "d MMMM y" else "d MMMM y", locale).format(z(ms)).displayDigits()

    /** Any java.time pattern in the app's language. */
    fun pattern(ms: Long, en: String, ar: String = en): String =
        DateTimeFormatter.ofPattern(if (arabic) ar else en, locale).format(z(ms)).displayDigits()

    /** "5 minutes ago" / "قبل 5 دقائق". */
    fun relative(ms: Long, now: Long = System.currentTimeMillis()): String {
        val f = android.icu.text.RelativeDateTimeFormatter.getInstance(ULocale.forLocale(locale))
        val s = (now - ms) / 1000.0
        val a = abs(s)
        val dir = if (s >= 0) android.icu.text.RelativeDateTimeFormatter.Direction.LAST else android.icu.text.RelativeDateTimeFormatter.Direction.NEXT
        val text = when {
            a < 60 -> f.format(android.icu.text.RelativeDateTimeFormatter.Direction.PLAIN, android.icu.text.RelativeDateTimeFormatter.AbsoluteUnit.NOW)
            a < 3600 -> f.format(Math.floor(a / 60), dir, android.icu.text.RelativeDateTimeFormatter.RelativeUnit.MINUTES)
            a < 86400 -> f.format(Math.floor(a / 3600), dir, android.icu.text.RelativeDateTimeFormatter.RelativeUnit.HOURS)
            else -> f.format(Math.floor(a / 86400), dir, android.icu.text.RelativeDateTimeFormatter.RelativeUnit.DAYS)
        }
        return text.latinDigits().displayDigits()
    }

    // Overloads for the core's Date (seconds).
    fun time(d: com.wateen.core.time.Date) = time(d.millis)
    fun date(d: com.wateen.core.time.Date) = date(d.millis)
    fun longDate(d: com.wateen.core.time.Date) = longDate(d.millis)
    fun dateTime(d: com.wateen.core.time.Date) = dateTime(d.millis)
    fun weekdayShort(d: com.wateen.core.time.Date) = weekdayShort(d.millis)
    fun pattern(d: com.wateen.core.time.Date, en: String, ar: String = en) = pattern(d.millis, en, ar)

    fun startOfDay(ms: Long): Long = z(ms).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    fun hour(ms: Long): Int = z(ms).hour

    /** Calendar days from [other] to [ms]: 0 same day, 1 tomorrow. */
    fun daysAfter(ms: Long, other: Long): Long =
        java.time.temporal.ChronoUnit.DAYS.between(z(other).toLocalDate(), z(ms).toLocalDate())

    /** "→" reads the right way round in Arabic as "←". */
    val arrow: String get() = if (arabic) "←" else "→"
}

/**
 * Hijri date from the Umm al-Qura calendar (ICU on the phone), with a manual
 * offset for local moon sighting. Same text as WateenCore's HijriDate.
 */
class HijriDate(ms: Long, adjustmentDays: Int = 0) {
    val day: Int
    val month: Int
    val year: Int

    init {
        val cal = IslamicCalendar(ULocale("@calendar=islamic-umalqura"))
        cal.calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA
        cal.timeInMillis = ms + adjustmentDays * 86_400_000L
        day = cal.get(IslamicCalendar.DAY_OF_MONTH)
        month = cal.get(IslamicCalendar.MONTH) + 1
        year = cal.get(IslamicCalendar.YEAR)
    }

    val isRamadan: Boolean get() = month == 9
    val englishText: String get() = "$day ${ENGLISH[(month - 1) % 12]} $year"
    val arabicText: String get() = "$day ${ARABIC[(month - 1) % 12]} $year"
    val text: String get() = (if (L10n.isArabic) arabicText else englishText).displayDigits()

    companion object {
        val ENGLISH = listOf(
            "Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula", "Jumada al-Akhirah",
            "Rajab", "Sha'ban", "Ramadan", "Shawwal", "Dhu al-Qa'dah", "Dhu al-Hijjah",
        )
        val ARABIC = listOf(
            "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
            "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة",
        )
    }
}
