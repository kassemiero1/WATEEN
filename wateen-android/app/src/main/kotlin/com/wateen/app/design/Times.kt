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
