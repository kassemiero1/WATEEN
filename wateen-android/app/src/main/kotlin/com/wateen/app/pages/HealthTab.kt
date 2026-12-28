package com.wateen.app.pages

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wateen.app.age.*
import com.wateen.app.band.BandState
import com.wateen.app.band.Phase
import com.wateen.app.design.*
import com.wateen.app.settings.LocalChoices
import com.wateen.app.settings.minuteText
import com.wateen.shared.health.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import com.wateen.shared.time.roundedInt

// The Health tab (HealthViews.swift): Wateen Age, labs, the monitors, then a row for every band page.

@Composable
fun HealthTab(t: Today?, band: BandState, now: Moment, stress: StressSource? = null) {
    val go = LocalGo.current
    val choices = LocalChoices.current
    val age = LocalAge.current
    var info by remember { mutableStateOf(false) }
    if (info) FullSheet { MetricSheet("limits") { info = false } }
    TabPage("Health", trailing = { BarButton(Icon.INFO, tr("About %@", tr("Limits"))) { info = true } }, behind = {
        CornerGround(Grounds.health, true)
    }) {
        val left = t?.nightsLeft ?: 3
        val vitals = remember(t) { Vital.Kind.entries.map { Vital.of(it, t?.nights.orEmpty(), now, Cal()) } }
        // The same in both designs.
        NewHealthTop(t, vitals, left, now, stress)
        Caps(tr("More from Wateen"), 13.0, Palette.text2, Modifier.padding(top = 10.dp))
        RecoveryCard(t, left) { go("recovery") }
        val nights = t?.nights.orEmpty().calibrating()
        if (nights < 21) CalibrationCard(nights) { go("calibration") }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            HealthRow("Sleep", "Stages, need and 7-night trend", Icon.MOON, Palette.sleep, t?.night?.let { lasting(it.asleepMinutes) }) { go("sleep") }
            HealthRow("Strain", "Day strain, heart-rate zones and activities", Icon.FLAME, Palette.activity, t?.strain?.let { decimal(it.strain) }) { go("strain") }
            HealthRow("Stress", "Your body's stress today, and breathing sessions", Icon.WAVE, Palette.hrv, t?.stress?.latest?.value?.let { decimal(it) }) { go("stress") }
            HealthRow("Vitals", "Heart, breathing and temperature against your normal", Icon.PULSE, Palette.heartRate, t?.night?.restingHR?.let { bpm(it) }) { go("vitals") }
            HealthRow("Trends", "Every metric by week, month or 6 months", Icon.CHART, Palette.ai, "") { go("trends") }
            HealthRow("Alarm", "Band vibration, iPhone alarm, breathing check", Icon.ALARM, Palette.sleep, if (choices.alarmOn || choices.phoneAlarmOn) minuteText(choices.wakeBy(now)) else tr("Off"), quiet = true) { go("alarm") }
        }
        val who = com.wateen.app.settings.LocalProfile.current
        if (who.woman && who.cycle) { com.wateen.app.cycle.CycleCard(now); HealthRow("Cycle calendar", "Phases, symptoms and settings", Icon.CALENDAR, Palette.sleep, "") { go("cycle") } }
        val v = age?.vo2
        if (!choices.ageHidden && v != null) FitnessSummary(v, age.profile) { go("age") }
        BandRow(band, now) { go("device") }
    }
}

@Composable
private fun RecoveryCard(t: Today?, left: Int, tap: () -> Unit) = Column(Modifier.fillMaxWidth().tap(onClick = tap).card().padding(16.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp)) {
    val r = t?.recovery
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { CardTitle("Recovery", Icon.HEART, Palette.recoveryHigh); Glyph(Icon.FORWARD, 12.dp, Palette.text3, 2.dp) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        val track = Palette.track.now; val from = Palette.recoveryHigh.now; val to = Palette.mint.now
        Box(Modifier.size(80.dp), Alignment.Center) {
            LeftToRight { Canvas(Modifier.size(72.dp)) {
                drawCircle(track, style = Stroke(8.dp.toPx()))
                if (r != null) drawArc(Brush.sweepGradient(listOf(from, to, from)), -90f, 3.6f * r.score, false, Offset.Zero, Size(size.width, size.height), style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
            } }
            W(r?.let { "${it.score}" } ?: "—", 22.0, FontWeight.Bold, if (r == null) Palette.text3 else Palette.text, lines = 1)
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            if (r != null) ClaimChip(Claim.ESTIMATE)
            val note = if (r != null) tr(if (r.hrvZ >= 0) "HRV is above your baseline." else "HRV is below your baseline.") + " " + tr(if (r.rhrZ <= 0) "Resting heart rate is at or below it." else "Resting heart rate is above it.") + " " + tr("From %lld nights.", t.baseline.nights)
            else if (t?.night != null) if (left == 0) tr("Last night didn't have enough heart-rate data for a score.") else if (left == 1) tr("Learning your baseline: 1 more night before your first score.") else tr("Learning your baseline: %lld more nights before your first score.", left)
            else tr("Your recovery score needs a few nights with the band to learn your baseline HRV and resting heart rate.")
            W(note, 13.0, color = Palette.text2)
        }
    }
}

/** A row for one of the band's pages. No [value]: "No data yet". */
@Composable
private fun HealthRow(title: String, detail: String, icon: Icon, color: Tone, value: String?, quiet: Boolean = false, tap: () -> Unit) =
    Row(Modifier.fillMaxWidth().tap(onClick = tap).card().padding(16.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        IconTile(icon, color)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) { W(tr(title), 17.0, FontWeight.SemiBold); W(tr(detail), 12.0, color = Palette.text2) }
        if (value == null) W(tr("No data yet"), 12.0, color = Palette.text3, lines = 1) else if (value != "") W(value, 15.0, FontWeight.SemiBold, if (quiet) Palette.text3 else Palette.text, lines = 1)
        Glyph(Icon.FORWARD, 12.dp, Palette.text3, 2.dp)
    }

/** The band's state in two lines; opens its page. */
@Composable
private fun BandRow(s: BandState, now: Moment, tap: () -> Unit) {
    val on = s.phase == Phase.Connected
    val sync = s.band.lastSync?.let { ago(it, now, isArabic) }
    Row(Modifier.fillMaxWidth().tap(onClick = tap).background(Palette.raised.now, RoundedCornerShape(12.dp)).padding(16.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background((if (on) Palette.recoveryHigh else if (s.phase == Phase.Connecting || s.phase == Phase.Scanning) Palette.caution else Palette.text3).now, CircleShape))
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            W(if (!s.paired) tr("Whoop 5.0 · not paired") else if (on) tr("Whoop 5.0 · connected") + (s.band.battery?.let { " · ${it.roundedInt()}%" } ?: "") else tr(if (s.phase == Phase.Connecting) "Whoop 5.0 · waiting for the band" else "Whoop 5.0 · not connected"), 15.0, FontWeight.SemiBold)
            W(if (!s.paired) tr("Tap to pair your band.") else s.band.bpm?.let { b -> tr("Live %lld bpm", b) + (sync?.let { " · " + tr("synced %@", it) } ?: "") } ?: sync?.let { tr("Last sync %@", it) } ?: tr("Not synced yet"), 13.0, color = Palette.text2)
        }
        Glyph(Icon.FORWARD, 12.dp, Palette.text3, 2.dp)
    }
}
