package com.wateen.app.design

import android.icu.text.DateFormat
import android.icu.text.SimpleDateFormat
import android.icu.util.GregorianCalendar
import android.icu.util.ULocale
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import com.wateen.shared.time.Moment
import java.util.Date

// Fmt.swift: Gregorian dates and Western digits in both languages.

private fun locale(arabic: Boolean) = ULocale(if (arabic) "ar_SA@calendar=gregorian;numbers=latn" else "en_US")
private fun clean(s: String) = s.replace('\u202F', ' ').replace("\u200F", "")

fun timeText(m: Moment, arabic: Boolean): String = locale(arabic).let { clean(DateFormat.getTimeInstance(GregorianCalendar(it), DateFormat.SHORT, it).format(Date((m.t * 1000).toLong()))) }
/** Day first, as the iPhone app shows it: 28 Nov 2026, 2:50 AM / 28 نوفمبر 2026، 2:50 ص. */
fun dateTimeText(m: Moment, arabic: Boolean): String =
    SimpleDateFormat(if (arabic) "d MMMM yyyy" else "d MMM yyyy", locale(arabic)).format(Date((m.t * 1000).toLong())) + (if (arabic) "، " else ", ") + timeText(m, arabic)

@get:Composable @get:ReadOnlyComposable val Moment.clock: String get() = timeText(this, isArabic)
@get:Composable @get:ReadOnlyComposable val Moment.dateAndTime: String get() = dateTimeText(this, isArabic)

/** A clock time without AM or PM, as Tonight's sleep shows it: 11:57, 07:00. */
fun shortTime(m: Moment): String = SimpleDateFormat("hh:mm", locale(false)).format(Date((m.t * 1000).toLong()))
/** An hour under a chart: 12 PM / 12 م. */
fun hour(m: Moment, arabic: Boolean): String = clean(SimpleDateFormat("h a", locale(arabic)).format(Date((m.t * 1000).toLong())))
/** Weekday name, short (SUN) or in full (Sunday). Arabic has no short form that reads well, so it stays whole, as on the iPhone. */
fun weekday(m: Moment, arabic: Boolean, short: Boolean): String = SimpleDateFormat(if (short) "EEE" else "EEEE", locale(arabic)).format(Date((m.t * 1000).toLong()))
/** The day of the month: 22. */
fun dayNumber(m: Moment): String = SimpleDateFormat("d", locale(false)).format(Date((m.t * 1000).toLong()))
