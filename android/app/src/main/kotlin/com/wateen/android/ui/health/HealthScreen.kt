package com.wateen.android.ui.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.ble.BandHub
import com.wateen.android.ble.WhoopBle
import com.wateen.android.data.Insights
import com.wateen.android.data.S
import com.wateen.android.data.Sex
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AICard
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.GradientRing
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.Radius
import com.wateen.android.ui.RingCenter
import com.wateen.android.ui.RingSummary
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SectionHeader
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.StageColor
import com.wateen.android.ui.StatTile
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WDivider
import com.wateen.android.ui.WText
import com.wateen.android.ui.ZoneColors
import com.wateen.android.ui.today.HealthRoute
import com.wateen.android.ui.today.openHealth
import com.wateen.core.analytics.DaySummary
import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.SleepStage
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// MARK: - Health tab
//
// The hub for band data. Sleep and Strain are pushed from here (and from the
// cards on Today) so the tab bar stays at five. Until the band is paired, each
// screen keeps its full shape but shows honest empty states (HealthViews.swift).

/** "7h 13m" from hours. */
val Double.hoursMinutes: String get() = Fmt.durationHours(this)

@Composable
fun HealthScreen() {
    val c = W.colors
    val insights = Insights
    val open = openHealth()
    LaunchedEffect(Unit) { insights.refresh() }
    Screen("Health") {
        WText(tr("Recovery, sleep and strain from your band."), style = Type.footnoteSemibold, color = c.textSecondary,
            modifier = Modifier.padding(top = 0.dp))

        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                CardTitle("Recovery", Sym("heart.fill"), c.recovery)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
                    val r = insights.recovery
                    GradientRing(r?.let { it.score / 100.0 }, CategoryGradient.recovery, size = 72.dp, lineWidth = 8.dp) {
                        WText(r?.score?.toString()?.displayDigits() ?: "—", style = Type.title2, color = if (r == null) c.textTertiary else c.textPrimary)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (r != null) ClaimChip(ClaimKind.ESTIMATE)
                        WText(recoveryNote(), style = Type.footnote, color = c.textSecondary)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            HealthLinkRow("Sleep", "Stages, need and 7-night trend", Sym("moon.fill"), c.sleep,
                insights.night?.let { (it.asleepMinutes / 60).hoursMinutes }) { open(HealthRoute.SLEEP) }
            HealthLinkRow("Strain", "Day strain, heart-rate zones and activities", Sym("flame.fill"), c.activity,
                insights.strain?.let { Fmt.decimal(it.strain) }) { open(HealthRoute.STRAIN) }
            AlarmLinkRow { open(HealthRoute.ALARM) }
        }

        if (S.sex == Sex.WOMAN && S.featureCycle) CycleCard()

        BandStatusRow { open(HealthRoute.BAND) }
    }
}

private fun recoveryNote(): String {
    val i = Insights
    val r = i.recovery
    if (r != null) {
        return tr(if (r.hrvZ >= 0) "HRV is above your baseline." else "HRV is below your baseline.") + " " +
            tr(if (r.rhrZ <= 0) "Resting heart rate is at or below it." else "Resting heart rate is above it.") + " " +
            (if (i.cycleMatched) tr("From %lld nights in the same cycle phase.", i.baseline.nights) else tr("From %lld nights.", i.baseline.nights))
    }
    if (i.night != null) {
        if (i.calibrationNightsLeft == 0) return tr("Last night didn't have enough heart-rate data for a score.")
        return if (i.calibrationNightsLeft == 1) tr("Learning your baseline: 1 more night before your first score.")
        else tr("Learning your baseline: %lld more nights before your first score.", i.calibrationNightsLeft)
    }
    return tr("Your recovery score needs a few nights with the band to learn your baseline HRV and resting heart rate.")
}

/** Icon tile used by the Health rows and the Activities card. */
@Composable
fun IconTile(icon: ImageVector, color: Color) {
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(W.colors.raised), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = color, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun Chevron() = Icon(Sym("chevron.forward"), null, tint = W.colors.textTertiary, modifier = Modifier.size(14.dp))

@Composable
fun HealthLinkRow(title: String, detail: String, icon: ImageVector, color: Color, value: String?, onClick: () -> Unit) {
    val c = W.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.surface)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.padding(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, color)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(tr(title), style = Type.headline)
            WText(tr(detail), style = Type.caption, color = c.textSecondary)
        }
        if (value == null) WText(tr("No data yet"), style = Type.caption, color = c.textTertiary)
        else WText(value.displayDigits(), style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"))
        Chevron()
    }
}

/** Health row for the band alarm, showing the set time. */
@Composable
fun AlarmLinkRow(onClick: () -> Unit) {
    val on = S.alarmOn || S.phoneAlarmOn
    val c = W.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.surface)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.padding(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(Sym("alarm.fill"), c.sleep)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(tr("Alarm"), style = Type.headline)
            WText(tr("Band vibration, iPhone alarm, breathing check"), style = Type.caption, color = c.textSecondary)
        }
        WText(if (on) Fmt.time(S.alarmMinutes) else tr("Off"), style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"),
            color = if (on) c.textPrimary else c.textTertiary)
        Chevron()
    }
}

@Composable
fun StatusDot(phase: WhoopBle.Phase) {
    val c = W.colors
    val color = when (phase) {
        WhoopBle.Phase.Connected -> c.recovery
        WhoopBle.Phase.Connecting, WhoopBle.Phase.Scanning -> c.caution
        else -> c.textTertiary
    }
    Box(Modifier.size(8.dp).clip(CircleShape).background(color))
}

/** Compact band status; opens the Band screen. */
@Composable
fun BandStatusRow(onClick: () -> Unit) {
    val c = W.colors
    val band = BandHub.ble
    val title = when {
        !band.isPaired -> tr("Whoop 5.0 · not paired")
        band.phase == WhoopBle.Phase.Connected -> tr("Whoop 5.0 · connected") + (band.battery?.let { " · ${it.roundToInt()}%".displayDigits() } ?: "")
        band.phase == WhoopBle.Phase.Connecting -> tr("Whoop 5.0 · waiting for the band")
        else -> tr("Whoop 5.0 · not connected")
    }
    val detail = when {
        !band.isPaired -> tr("Tap to pair your band.")
        band.liveBPM != null -> tr("Live %lld bpm", band.liveBPM!!) + (band.lastSync?.let { " · " + tr("synced %@", Fmt.relative(it.millis)) } ?: "")
        else -> band.lastSync?.let { tr("Last sync %@", Fmt.relative(it.millis)) } ?: tr("Not synced yet")
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.raised)
            .clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.padding(Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(band.phase)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(title, style = Type.subheadlineSemibold)
            WText(detail, style = Type.footnote, color = c.textSecondary)
        }
        Chevron()
    }
}

// MARK: - Sleep

val stageColors: Map<SleepStage, Color>
    @Composable get() = mapOf(SleepStage.DEEP to StageColor.deep, SleepStage.REM to StageColor.rem, SleepStage.LIGHT to StageColor.light,
        SleepStage.AWAKE to W.colors.textTertiary)

private val stageOrder = listOf(SleepStage.DEEP, SleepStage.REM, SleepStage.LIGHT, SleepStage.AWAKE)

@Composable
fun SleepScreen() {
    val c = W.colors
    val insights = Insights
    LaunchedEffect(Unit) { insights.refresh() }
    val night = insights.night
    val baseNeed = S.sleepNeed
    Screen("Sleep", glow = GlowStyle.SLEEP) {
        WText(tr("Last night"), style = Type.footnoteSemibold, color = c.textSecondary)

        RingSummary(
            progress = night?.let { min(1.0, it.asleepMinutes / 60 / (insights.sleepNeedHours ?: baseNeed)) },
            stops = CategoryGradient.sleep,
            headline = night?.let { tr("%@ asleep", (it.asleepMinutes / 60).hoursMinutes) } ?: "No night recorded yet",
            rows = listOf(
                "Efficiency" to (night?.let { Fmt.percent(it.efficiency * 100) } ?: "—"),
                "Fell asleep in" to (night?.let { Fmt.minutes(it.latencyMinutes) } ?: "—"),
                "Woke up" to (night?.let { Fmt.time(it.outOfBed) } ?: "—"),
            ),
        ) { RingCenter(night?.let { clock(it.asleepMinutes) }, "asleep") }

        AICard {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Top) {
                ClaimChip(if (night == null) ClaimKind.MEASURED else ClaimKind.ESTIMATE)
                WText(sleepNote(night), style = Type.subheadline, modifier = Modifier.weight(1f))
            }
        }

        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                CardTitle("Stages", Sym("moon.fill"), c.sleep)
                if (night != null) {
                    Hypnogram(night.stages, Modifier.fillMaxWidth().height(84.dp))
                    // Bedtime at the start of the chart, wake-up at the end (right to left in Arabic, like the chart).
                    Row(Modifier.fillMaxWidth().padding(top = 0.dp)) {
                        val st = Type.caption2.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum")
                        WText(Fmt.time(night.inBed), style = st, color = c.textTertiary, modifier = Modifier.weight(1f))
                        WText(Fmt.time(night.outOfBed), style = st, color = c.textTertiary)
                    }
                }
                val sc = stageColors
                for (stage in stageOrder) Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(sc.getValue(stage)))
                    WText(tr(stage.title), style = Type.subheadline, modifier = Modifier.padding(start = 8.dp).weight(1f))
                    WText(night?.minutes?.get(stage)?.let { (it / 60).hoursMinutes } ?: "—",
                        style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"), color = if (night == null) c.textTertiary else c.textPrimary)
                }
                if (night == null) PendingNote("A hypnogram of the night appears here, from the band's heart rate, HRV and movement.")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            // As on the approved Sleep screen: breathing, lowest HR, skin temp vs your normal.
            StatTile(insights.respiratoryRate?.let { Fmt.decimal(it) }, "Breaths / min", Modifier.weight(1f))
            StatTile(night?.restingHR?.let { Fmt.bpm(it) }, "Lowest HR", Modifier.weight(1f))
            StatTile(skinTempText(night), "Skin temp", Modifier.weight(1f))
        }

        SectionHeader("Tonight")
        SleepPlanCard(System.currentTimeMillis())

        SectionHeader("Sleep need from the band")
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                NeedRow("Your baseline", baseNeed.hoursMinutes)
                NeedRow("Yesterday's strain", insights.strain?.let { Fmt.decimal(it.strain) })
                val debt = insights.recentNights.takeLast(3).sumOf { max(0.0, baseNeed - it.asleepMinutes / 60) }
                NeedRow("Sleep debt, 3 nights", if (insights.recentNights.isEmpty()) null else debt.hoursMinutes)
                WDivider()
                NeedRow("Tonight's need", insights.sleepNeedHours?.hoursMinutes, bold = true)
                if (insights.sleepNeedHours == null) PendingNote("Once Wateen knows your baseline, it tells you when to be in bed.")
            }
        }

        SectionHeader("Last 7 nights")
        Card {
            if (insights.recentNights.isEmpty()) PendingNote("Nightly bars against your sleep need show up after the first night.")
            else NightBars(insights.recentNights, insights.sleepNeedHours ?: baseNeed, Modifier.fillMaxWidth().height(120.dp))
        }
    }
}

private fun sleepNote(night: SleepNight?): String {
    if (night?.qualityNote != null) return localizedQualityNote(night)!!
    return tr(when {
    night == null -> "Wear the band tonight. After the first night you'll see stages and time asleep. Patterns need about two weeks."
    night.liveOnly == true -> "Measured from live heart rate only (the band's history isn't available), so sleep times and stages are rougher than usual."
    night.source == "whoop" -> "Imported from Whoop: these are Whoop's numbers."
    night.source == "apple" -> "Imported from Apple Health: these are its sleep stages."
    else -> "Stages are estimated from heart rate, HRV and stillness, not brain waves. Treat them as a guide, and watch the trend."
    })
}

fun localizedQualityNote(n: SleepNight): String? {
    val cov = n.coverage
    if (cov != null && cov < 0.7) return tr("The band had a signal for only %lld %% of the night, so this night is not scored.", Math.round(cov * 100))
    val h = n.hrvCoverage
    if (h != null && h < 0.25) return tr("Too little beat-to-beat data for HRV (a loose fit, or movement), so this night is not scored.")
    return null
}

/** Skin temperature against your normal, or the reading itself until there's a baseline. */
private fun skinTempText(night: SleepNight?): String? {
    val t = night?.skinTemp ?: return null
    val base = Insights.baseline.skinTemp ?: return Fmt.decimal(t) + "°"
    return Fmt.signed(t - base) + "°"
}

private fun clock(minutes: Double): String {
    val m = Math.round(minutes).toInt()
    return "${m / 60}:${"%02d".format(m % 60)}".displayDigits()
}

@Composable
private fun NeedRow(label: String, value: String?, bold: Boolean = false) {
    val c = W.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        WText(tr(label), style = if (bold) Type.subheadlineSemibold.copy(fontWeight = FontWeight.Bold) else Type.subheadline, modifier = Modifier.weight(1f))
        WText(value?.displayDigits() ?: "—", style = Type.subheadline.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, fontFeatureSettings = "tnum"),
            color = if (value == null) c.textTertiary else c.textPrimary)
    }
}

/** Stage per 30 s across the night: awake on top, deep at the bottom. Time runs from the leading edge. */
@Composable
fun Hypnogram(stages: List<SleepStage>, modifier: Modifier) {
    val sc = stageColors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val summary = SleepStage.entries.joinToString(", ") { s -> tr(s.title) + " " + Fmt.spokenDuration((stages.count { it == s } / 2).toDouble()) }
    Canvas(modifier.semantics { contentDescription = tr("Hypnogram of last night") + ". " + summary }) {
        if (stages.isEmpty()) return@Canvas
        val w = size.width / stages.size
        val rowH = size.height / 4
        fun level(s: SleepStage) = when (s) { SleepStage.AWAKE -> 0; SleepStage.REM -> 1; SleepStage.LIGHT -> 2; SleepStage.DEEP -> 3 }
        var i = 0
        while (i < stages.size) {
            var j = i
            while (j < stages.size && stages[j] == stages[i]) j++
            val width = max(1f, (j - i) * w)
            val x = if (rtl) size.width - i * w - width else i * w
            drawRoundRect(sc.getValue(stages[i]), Offset(x, level(stages[i]) * rowH + 2.dp.toPx()), Size(width, rowH - 4.dp.toPx()), CornerRadius(3.dp.toPx()))
            i = j
        }
    }
}

/** Hours asleep per night against the need line. */
@Composable
fun NightBars(nights: List<SleepNight>, need: Double, modifier: Modifier) {
    val c = W.colors
    BoxWithConstraints(modifier) {
        val hgt = maxHeight
        val top = max(need, nights.maxOfOrNull { it.asleepMinutes / 60 } ?: need) + 0.5
        val barW = min(28.dp.value, maxWidth.value / max(nights.size, 1) - 10).dp
        Box(Modifier.align(Alignment.BottomStart).padding(bottom = (hgt.value * 0.82 * need / top).dp).fillMaxWidth().height(1.dp)
            .background(c.textTertiary.copy(alpha = 0.6f)))
        Row(Modifier.fillMaxWidth().align(Alignment.BottomStart), verticalAlignment = Alignment.Bottom) {
            for (n in nights) {
                val h = n.asleepMinutes / 60
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) {
                    contentDescription = Fmt.pattern(n.outOfBed, "EEEE") + "، " + Fmt.spokenDuration(h * 60)
                }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.width(barW).height((hgt.value * 0.82 * h / top).dp).clip(RoundedCornerShape(6.dp))
                        .background(Brush.linearGradient(CategoryGradient.sleep)))
                    WText(Fmt.pattern(n.outOfBed, "EEEEE"), style = Type.caption2, color = c.textTertiary)
                }
            }
        }
    }
}

// MARK: - Strain

private val zones = listOf("Zone 1" to "50–60%", "Zone 2" to "60–70%", "Zone 3" to "70–80%", "Zone 4" to "80–90%", "Zone 5" to "90–100%")

@Composable
fun StrainScreen() {
    val c = W.colors
    val insights = Insights
    LaunchedEffect(Unit) { insights.refresh() }
    val strain = insights.strain
    val maxZone = max(1.0, strain?.zoneMinutes?.maxOrNull() ?: 1.0)
    val target = insights.recovery?.let { r ->
        val t = 6 + 12 * r.score / 100.0
        Fmt.decimal(t - 1.5, 0) + "–" + Fmt.decimal(t + 1.5, 0)
    }
    Screen("Strain", glow = GlowStyle.STRAIN) {
        WText(tr("Today"), style = Type.footnoteSemibold, color = c.textSecondary)

        RingSummary(
            progress = strain?.let { it.strain / 21 }, stops = CategoryGradient.activity,
            headline = strain?.let { strainWord(it.strain) } ?: "No band data yet",
            rows = listOf(
                "Target today" to (target ?: "—"),
                "Steps" to (insights.steps?.let { Fmt.number(it) } ?: "—"),
                "Max HR used" to (strain?.let { Fmt.bpm(it.maxHR) } ?: "—"),
            ),
        ) { RingCenter(strain?.let { Fmt.decimal(it.strain) }, "of 21") }

        AICard(title = "Today's target") {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Top) {
                ClaimChip(ClaimKind.ESTIMATE)
                WText(target?.let { tr("Aim for about %@ today, from your recovery. Strain is worked out from heart rate (Banister TRIMP), so it's an estimate.", it) }
                    ?: tr("Your daily strain target will come from your recovery and your recent training, once the band is on."),
                    style = Type.subheadline, modifier = Modifier.weight(1f))
            }
        }

        SectionHeader("Heart rate zones")
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                zones.forEachIndexed { i, (name, range) ->
                    val minutes = strain?.zoneMinutes?.getOrNull(i)
                    Row(Modifier.semantics(mergeDescendants = true) {
                        contentDescription = tr(name) + "، " + range.displayDigits() + ", " + (minutes?.let { Fmt.minutes(it) } ?: "—")
                    }, horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.width(62.dp)) {
                            WText(tr(name), style = Type.footnote)
                            WText(range.displayDigits(), style = Type.caption2, color = c.textSecondary)
                        }
                        BoxWithConstraints(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(c.track)) {
                            Box(Modifier.width(max(8f, maxWidth.value * ((minutes ?: 0.0) / maxZone).toFloat()).dp).height(8.dp).clip(CircleShape).background(ZoneColors[i]))
                        }
                        WText(minutes?.let { Fmt.minutes(it) } ?: "—", style = Type.footnoteSemibold.copy(fontFeatureSettings = "tnum"),
                            color = if (minutes == null) c.textTertiary else c.textPrimary, modifier = Modifier.width(52.dp),
                            align = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                if (strain == null) PendingNote("Minutes in each zone, from your max heart rate.")
            }
        }

        SectionHeader("Activities")
        ActivitiesCard(insights.workouts)

        SectionHeader("Strain and recovery, 7 days")
        Card {
            if (insights.week.any { it.strain != null || it.recovery != null }) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    WeekStrainChart(insights.week, Modifier.fillMaxWidth().height(150.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
                        Legend(Sym("square.fill"), tr("Strain"), c.activity)
                        Legend(Sym("circle.fill"), tr("Recovery"), c.recovery)
                        if (insights.week.any { it.source != null }) WText(tr("Faded bars are from Whoop"), style = Type.caption2, color = c.textTertiary)
                    }
                }
            } else PendingNote("Daily strain bars with your recovery line, after a few days with the band.")
        }
    }
}

@Composable
private fun Legend(icon: ImageVector, text: String, color: Color) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
    Icon(icon, null, tint = color, modifier = Modifier.size(10.dp))
    WText(text, style = Type.caption2, color = color)
}

private fun strainWord(s: Double) = if (s < 7) "Light day" else if (s < 12) "Moderate day" else if (s < 17) "Hard day" else "All out"

/** Strain bars (0-21) with recovery dots for the last 7 days (Swift Charts layout: y axis on the leading edge, days left to right). */
@Composable
fun WeekStrainChart(week: List<DaySummary>, modifier: Modifier) {
    val c = W.colors
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 11.sp, color = c.textSecondary)
    val grid = c.textTertiary.copy(alpha = 0.25f)
    val bar = CategoryGradient.activity
    Canvas(modifier.semantics { contentDescription = tr("Strain and recovery for the last 7 days") }) {
        val axisW = 24.dp.toPx()
        val bottom = 18.dp.toPx()
        val plotH = size.height - bottom
        val plotW = size.width - axisW
        val n = max(week.size, 1)
        val slot = plotW / n
        fun y(v: Double) = (plotH * (1 - v / 21)).toFloat()
        for (v in listOf(0, 7, 14, 21)) {
            drawLine(grid, Offset(axisW, y(v.toDouble())), Offset(size.width, y(v.toDouble())), 1f)
            val m = measurer.measure(v.toString().displayDigits(), label)
            drawText(m, topLeft = Offset(axisW - m.size.width - 4.dp.toPx(), y(v.toDouble()) - m.size.height / 2f))
        }
        week.forEachIndexed { i, d ->
            val cx = axisW + slot * i + slot / 2
            d.strain?.let { s ->
                val bw = slot * 0.62f
                drawRoundRect(Brush.linearGradient(bar, Offset(cx - bw / 2, y(s)), Offset(cx + bw / 2, plotH)), Offset(cx - bw / 2, y(s)),
                    Size(bw, plotH - y(s)), CornerRadius(5.dp.toPx()), alpha = if (d.source == null) 1f else 0.55f)
            }
            d.recovery?.let { r -> drawCircle(c.recovery, 4.4.dp.toPx(), Offset(cx, y(r / 100.0 * 21))) }
            val m = measurer.measure(Fmt.pattern(d.day, "EEEEE"), label)
            drawText(m, topLeft = Offset(cx - m.size.width / 2f, plotH + 3.dp.toPx()))
        }
    }
}
