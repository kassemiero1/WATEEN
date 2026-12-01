package com.wateen.android.ui.health

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Air
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.data.Healthspan
import com.wateen.android.data.HealthspanPrefs
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.Meter
import com.wateen.android.ui.Screen
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.core.healthspan.AgeContribution
import com.wateen.core.healthspan.HealthspanInput
import com.wateen.core.healthspan.PaceBand
import com.wateen.core.healthspan.VO2Estimate
import com.wateen.core.healthspan.VO2Max
import com.wateen.core.healthspan.VO2Reference
import com.wateen.core.healthspan.WateenAge
import com.wateen.core.healthspan.WateenAgeResult
import com.wateen.core.nutrition.BiologicalSex
import com.wateen.core.time.Date
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

// Wateen Age (Android twin of WateenAgeViews.swift): Health tab card + detail page.

val HealthspanInput.title: String get() = when (this) {
    HealthspanInput.SLEEP_HOURS -> "Sleep"
    HealthspanInput.SLEEP_REGULARITY -> "Sleep regularity"
    HealthspanInput.ZONE_LOW -> "Zones 1–3"
    HealthspanInput.ZONE_HIGH -> "Zones 4–5"
    HealthspanInput.STRENGTH -> "Strength training"
    HealthspanInput.STEPS -> "Steps"
    HealthspanInput.VO2MAX -> "VO2 max"
    HealthspanInput.RESTING_HR -> "Resting heart rate"
    HealthspanInput.LEAN_MASS -> "Lean body mass"
}

val HealthspanInput.why: String get() = when (this) {
    HealthspanInput.SLEEP_HOURS -> "Sleeping under 7 hours is linked to higher risk. 7 to 9 hours is the target."
    HealthspanInput.SLEEP_REGULARITY -> "Going to bed and waking at the same times is linked to longer life, even more than sleep length."
    HealthspanInput.ZONE_LOW -> "Moderate activity, like brisk walking. 150 minutes a week is the guideline; more keeps helping up to about 600."
    HealthspanInput.ZONE_HIGH -> "Hard effort, where talking is difficult. Even 20 minutes a week counts."
    HealthspanInput.STRENGTH -> "30 to 60 minutes a week of strength training is linked to the lowest risk. More than that adds little."
    HealthspanInput.STEPS -> "Risk falls with each extra 1,000 steps up to about 8,000 a day, then more slowly."
    HealthspanInput.VO2MAX -> "Fitness is one of the strongest signs of a long life. Compared with the average for your age and sex."
    HealthspanInput.RESTING_HR -> "A lower resting heart rate during sleep usually means a fitter heart."
    HealthspanInput.LEAN_MASS -> "More muscle for your weight is linked to longer life. Enter it from a body-composition scale."
}

fun HealthspanInput.format(v: Double): String = when (this) {
    HealthspanInput.SLEEP_HOURS -> Fmt.duration(v * 60)
    HealthspanInput.SLEEP_REGULARITY, HealthspanInput.LEAN_MASS -> tr("%@%%", Fmt.number(v.roundToInt().toDouble()))
    HealthspanInput.ZONE_LOW, HealthspanInput.ZONE_HIGH, HealthspanInput.STRENGTH -> tr("%@ min/wk", Fmt.number(v.roundToInt().toDouble()))
    HealthspanInput.STEPS -> tr("%@/day", Fmt.number((v / 100).roundToInt() * 100.0))
    HealthspanInput.VO2MAX -> Fmt.decimal(v)
    HealthspanInput.RESTING_HR -> tr("%@ bpm", Fmt.number(v.roundToInt().toDouble()))
}

private fun gapText(gap: Double): String = when {
    abs(gap) < 0.25 -> tr("Same as your age")
    gap < 0 -> tr("%@ years younger", Fmt.decimal(abs(gap)))
    else -> tr("%@ years older", Fmt.decimal(abs(gap)))
}

private fun paceTitle(b: PaceBand) = tr(when (b) {
    PaceBand.REVERSING -> "Reversing"; PaceBand.SLOWING -> "Slowing"; PaceBand.STEADY -> "Steady"; PaceBand.ACCELERATED -> "Faster"
})

private fun paceNote(b: PaceBand) = tr(when (b) {
    PaceBand.REVERSING -> "Your last 30 days are turning your Wateen Age back."
    PaceBand.SLOWING -> "You're aging slower than the calendar."
    PaceBand.STEADY -> "You're aging at the same speed as the calendar."
    PaceBand.ACCELERATED -> "Your last 30 days are aging you faster than the calendar."
})

private val ageNumber = TextStyle(fontSize = 52.sp, fontWeight = FontWeight.Bold, lineHeight = 56.sp)

/** Health tab card. Tap opens the detail page (or calls onOpen if the host routes it). */
@Composable
fun WateenAgeCard(onOpen: (() -> Unit)? = null) {
    val nav = LocalNav.current
    LaunchedEffect(Unit) { Healthspan.refresh() }
    val open = onOpen ?: { nav.push("wateen-age") { WateenAgeScreen() } }
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Card(onClick = open) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardTitle("Wateen Age", Icons.Filled.HourglassBottom, W.colors.ai, Modifier.weight(1f))
                ClaimChip(ClaimKind.ESTIMATE)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = W.colors.textTertiary)
            }
            Spacer(Modifier.height(Spacing.xs))
            val a = Healthspan.age
            if (a != null) AgeHero(a, compact = true) else LockedAge(Healthspan.dataDays)
        }
        Healthspan.vo2?.let { VO2Summary(it, open) }
    }
}

@Composable
private fun LockedAge(days: Int) {
    val c = W.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WText(tr("Unlocks after %lld days of sleep, heart rate and steps.", WateenAge.minDays), style = Type.subheadline, color = c.textSecondary)
        Meter(minOf(1.0, days.toDouble() / WateenAge.minDays), CategoryGradient.ai)
        WText(tr("%lld of %lld days", days, WateenAge.minDays), style = Type.caption, color = c.textTertiary)
        WText(tr("Importing a Whoop export fills this in right away."), style = Type.caption, color = c.textTertiary)
    }
}

@Composable
private fun AgeHero(r: WateenAgeResult, compact: Boolean = false) {
    val c = W.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            WText(Fmt.decimal(r.age), color = androidx.compose.ui.graphics.Color.Unspecified, style = ageNumber.copy(brush = Brush.horizontalGradient(CategoryGradient.ai)))
            WText(if (compact) tr("years") else tr("± %@ years", Fmt.decimal(r.range)), style = Type.headline,
                color = c.textSecondary, modifier = Modifier.padding(bottom = 8.dp))
        }
        WText("${tr("Your age: %lld", r.chronological)} · ${gapText(r.gap)}", style = Type.subheadline, color = c.textSecondary)
        AgeRuler(r)
        PaceRow(r.pace, r.days)
    }
}

@Composable
private fun AgeRuler(r: WateenAgeResult) {
    val c = W.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val lo = r.chronological - 8.0; val hi = r.chronological + 8.0
    fun p(x: Double) = ((x.coerceIn(lo, hi) - lo) / (hi - lo)).toFloat()
    Column(Modifier.padding(top = 6.dp)) {
        Canvas(Modifier.fillMaxWidth().height(22.dp).semantics { contentDescription = "" }) {
            fun x(v: Double) = if (rtl) size.width * (1 - p(v)) else size.width * p(v)
            val cy = size.height / 2
            val brush = Brush.horizontalGradient(CategoryGradient.ai)
            drawRoundRect(c.track, topLeft = androidx.compose.ui.geometry.Offset(0f, cy - 3.dp.toPx()),
                size = androidx.compose.ui.geometry.Size(size.width, 6.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            val a = minOf(x(r.age - r.range), x(r.age + r.range)); val b = maxOf(x(r.age - r.range), x(r.age + r.range))
            drawRoundRect(brush, topLeft = androidx.compose.ui.geometry.Offset(a, cy - 3.dp.toPx()), alpha = 0.35f,
                size = androidx.compose.ui.geometry.Size(maxOf(6.dp.toPx(), b - a), 6.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()))
            drawRect(c.textPrimary, topLeft = androidx.compose.ui.geometry.Offset(x(r.chronological.toDouble()) - 1.dp.toPx(), 0f),
                size = androidx.compose.ui.geometry.Size(2.dp.toPx(), size.height))
            drawCircle(c.surface, 13.dp.toPx(), androidx.compose.ui.geometry.Offset(x(r.age), cy))
            drawCircle(brush, 10.dp.toPx(), androidx.compose.ui.geometry.Offset(x(r.age), cy))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            for (d in listOf(-8, -4, 0, 4, 8)) WText(Fmt.number((r.chronological + d).toDouble()), style = Type.caption2, color = c.textTertiary)
        }
    }
}

@Composable
private fun PaceRow(pace: Double?, days: Int) {
    val c = W.colors
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row {
            WText(tr("Pace of Aging"), Modifier.weight(1f), style = Type.subheadlineSemibold)
            if (pace != null) WText(tr("%@×", Fmt.decimal(pace, 2)), style = Type.subheadlineSemibold)
        }
        if (pace != null) {
            val band = PaceBand.of(pace)
            Row(Modifier.semantics { contentDescription = "${tr("Pace of Aging")} ${Fmt.decimal(pace, 2)}, ${paceTitle(band)}" },
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                for (b in PaceBand.entries) Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape)
                        .then(if (b == band) Modifier.background(Brush.horizontalGradient(CategoryGradient.ai)) else Modifier.background(c.track)))
                    WText(paceTitle(b), Modifier.padding(top = 4.dp), style = if (b == band) Type.caption2Bold else Type.caption2,
                        color = if (b == band) c.textPrimary else c.textTertiary)
                }
            }
        } else {
            WText(tr("Unlocks after %lld days of data (%lld so far).", WateenAge.paceMinDays, days), style = Type.caption, color = c.textTertiary)
        }
    }
}

private fun normLine(v: VO2Estimate): String {
    val p = HealthspanPrefs.profile
    val n = VO2Max.norm(p.age, p.sex)
    val who = tr(if (p.sex == BiologicalSex.MALE) "men" else "women")
    val d = v.value - n
    val key = when { abs(d) < 2 -> "About average for %@ aged %lld (median %@)."; d > 0 -> "Above average for %@ aged %lld (median %@)."; else -> "Below average for %@ aged %lld (median %@)." }
    return tr(key, who, p.age, Fmt.number(n.roundToInt().toDouble()))
}

@Composable
private fun VO2Value(v: VO2Estimate) {
    val c = W.colors
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        WText(Fmt.number(v.value.roundToInt().toDouble()), style = TextStyle(fontSize = 40.sp, fontWeight = FontWeight.Bold), color = c.strain)
        WText(tr("± %@ mL/kg/min", Fmt.number(v.error.roundToInt().toDouble())), style = Type.subheadline, color = c.textSecondary,
            modifier = Modifier.padding(bottom = 7.dp))
    }
}

@Composable
private fun VO2Summary(v: VO2Estimate, open: () -> Unit) {
    Card(onClick = open) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle("VO2 max", Icons.Filled.Air, W.colors.strain, Modifier.weight(1f))
            ClaimChip(ClaimKind.ESTIMATE)
        }
        VO2Value(v)
        WText(normLine(v), style = Type.subheadline, color = W.colors.textSecondary)
    }
}

// MARK: Detail page

@Composable
fun WateenAgeScreen() {
    val c = W.colors
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Healthspan.refresh() }
    val a = Healthspan.age
    Screen(title = "Wateen Age", spacing = Spacing.s) {
        Card(hero = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ClaimChip(ClaimKind.ESTIMATE) }
                if (a != null) WText(tr("From %lld days of data", a.days), style = Type.caption, color = c.textSecondary)
            }
            Spacer(Modifier.height(Spacing.xs))
            if (a != null) {
                AgeHero(a)
                a.pace?.let { WText(paceNote(PaceBand.of(it)), Modifier.padding(top = 6.dp), style = Type.caption, color = c.textTertiary) }
            } else LockedAge(Healthspan.dataDays)
        }
        if (a != null) {
            Contributions(a)
            WhatIf()
        }
        VO2Section { scope.launch { Healthspan.refresh(force = true) } }
        LeanSection { scope.launch { Healthspan.refresh(force = true) } }
        About()
    }
}

@Composable
private fun Contributions(a: WateenAgeResult) {
    val c = W.colors
    var open by remember { mutableStateOf<HealthspanInput?>(null) }
    val mx = maxOf(1.0, a.contributions.maxOfOrNull { abs(it.years) } ?: 1.0)
    Card {
        WText(tr("What changes your age"), style = Type.headline, modifier = Modifier.padding(bottom = 6.dp))
        a.contributions.forEachIndexed { i, ct ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(c.separator))
            Column(Modifier.fillMaxWidth().clickable { open = if (open == ct.input) null else ct.input }.padding(vertical = 9.dp).animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Column(Modifier.weight(1f)) {
                        WText(tr(ct.input.title), style = Type.subheadline)
                        WText("${ct.input.format(ct.value)} · ${tr("Target %@", ct.input.format(ct.target))}", style = Type.caption, color = c.textTertiary)
                    }
                    DivergingBar(ct, mx)
                    WText((if (ct.years < 0) "−" else "+") + Fmt.decimal(abs(ct.years)), Modifier.width(48.dp), style = Type.subheadlineSemibold,
                        color = if (ct.years < 0) c.recovery else c.sleep, align = androidx.compose.ui.text.style.TextAlign.End)
                }
                if (open == ct.input) {
                    WText(tr(ct.input.why), Modifier.padding(top = 6.dp), style = Type.caption, color = c.textSecondary)
                    WText(ct.input.source, style = Type.caption2, color = c.textTertiary, convertDigits = false)
                }
            }
        }
        WText(tr("Tap a row to see why it counts and the study behind it."), Modifier.padding(top = 6.dp), style = Type.caption, color = c.textTertiary)
    }
}

@Composable
private fun DivergingBar(ct: AgeContribution, mx: Double) {
    val c = W.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.width(90.dp).height(16.dp)) {
        val half = size.width / 2; val cy = size.height / 2
        val w = maxOf(4.dp.toPx(), (half * minOf(1.0, abs(ct.years) / mx)).toFloat())
        drawRoundRect(c.track, topLeft = androidx.compose.ui.geometry.Offset(0f, cy - 4.dp.toPx()), size = androidx.compose.ui.geometry.Size(size.width, 8.dp.toPx()),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        val toStart = (ct.years < 0) != rtl
        drawRoundRect(if (ct.years < 0) c.recovery else c.sleep, topLeft = androidx.compose.ui.geometry.Offset(if (toStart) half - w else half, cy - 4.dp.toPx()),
            size = androidx.compose.ui.geometry.Size(w, 8.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
        drawRect(c.textTertiary, topLeft = androidx.compose.ui.geometry.Offset(half, 1.dp.toPx()), size = androidx.compose.ui.geometry.Size(1.dp.toPx(), size.height - 2.dp.toPx()))
    }
}

@Composable
private fun WhatIf() {
    val c = W.colors
    val base = Healthspan.averages ?: return
    val tries = remember { mutableStateMapOf<HealthspanInput, Double>() }
    val sliders = listOf(
        Triple(HealthspanInput.STEPS, 2000f..15000f, 25), Triple(HealthspanInput.SLEEP_HOURS, 4f..9.5f, 21),
        Triple(HealthspanInput.ZONE_LOW, 0f..600f, 59), Triple(HealthspanInput.ZONE_HIGH, 0f..200f, 39), Triple(HealthspanInput.STRENGTH, 0f..150f, 14),
    )
    Card {
        WText(tr("Try a change"), style = Type.headline)
        WText(tr("Move a slider to see what one habit would do."), style = Type.caption, color = c.textTertiary)
        for ((input, range, steps) in sliders) {
            val now = tries[input] ?: base.values[input] ?: continue
            Row(Modifier.padding(top = Spacing.xs)) {
                WText(tr(input.title), Modifier.weight(1f), style = Type.subheadline)
                WText(input.format(now), style = Type.subheadline, color = c.textSecondary)
            }
            Slider(now.toFloat().coerceIn(range), { tries[input] = it.toDouble() }, valueRange = range, steps = steps,
                colors = SliderDefaults.colors(thumbColor = c.brand, activeTrackColor = c.brand, inactiveTrackColor = c.track))
        }
        val tried = WateenAge.score(base.copy(values = base.values + tries), HealthspanPrefs.profile, Healthspan.vo2?.error ?: 5.0)
        if (tried != null) {
            Row(Modifier.fillMaxWidth().padding(top = Spacing.xs).clip(RoundedCornerShape(14.dp)).background(c.raised).padding(Spacing.s)) {
                WText(tr("Wateen Age would be %@", Fmt.decimal(tried.age)), Modifier.weight(1f), style = Type.subheadlineSemibold)
                WText(gapText(tried.gap), style = Type.subheadlineSemibold, color = if (tried.gap < 0) c.recovery else c.sleep)
            }
            if (tries.isNotEmpty()) WText(tr("Reset"), Modifier.padding(top = Spacing.xs).clickable { tries.clear() }, style = Type.subheadline, color = c.brand)
        }
    }
}

@Composable
private fun MethodRow(done: Boolean, title: String, detail: String) {
    val c = W.colors
    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Icon(if (done) Icons.Filled.CheckCircle else Icons.Outlined.Circle, null, tint = if (done) c.strain else c.textTertiary, modifier = Modifier.size(18.dp))
        Column {
            WText(title, style = Type.subheadline)
            WText(detail, style = Type.caption, color = c.textTertiary)
        }
    }
}

@Composable
private fun VO2Section(onChange: () -> Unit) {
    val c = W.colors
    var refs by remember { mutableStateOf(HealthspanPrefs.refs) }
    var adding by remember { mutableStateOf(false) }
    var value by remember { mutableStateOf(45.0) }
    var lab by remember { mutableStateOf(true) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CardTitle("VO2 max", Icons.Filled.Air, c.strain, Modifier.weight(1f))
            ClaimChip(ClaimKind.ESTIMATE)
        }
        val v = Healthspan.vo2
        if (v != null) {
            VO2Value(v)
            MethodRow(true, tr("Formula (Nes 2011): %@", Fmt.decimal(v.nes)),
                tr("Age, BMI, sleeping heart rate %@ bpm and your activity (%@ of 14.5).", Fmt.number(v.restingHR.roundToInt().toDouble()), Fmt.decimal(v.activityIndex)))
            val u = v.uth
            if (u != null) MethodRow(true, tr("Max heart rate method (Uth 2004): %@", Fmt.decimal(u)),
                tr("Uses the highest heart rate the band has seen: %@ bpm.", Fmt.number((v.maxHR ?: 0.0).roundToInt().toDouble())))
            else MethodRow(false, tr("Max heart rate method (Uth 2004)"), tr("Starts after a hard workout where your heart rate gets close to its max."))
            MethodRow(v.calibrated,
                if (v.calibrated) tr("Corrected by your test results: %@", (if (v.calibration >= 0) "+" else "−") + Fmt.decimal(abs(v.calibration))) else tr("Your own test results"),
                tr("A lab test or WHOOP's VO2 max makes this more accurate."))
        } else WText(tr("Appears after 7 nights with the band."), style = Type.subheadline, color = c.textSecondary)
        for (r in refs) Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            WText("${tr(if (r.kind == VO2Reference.Kind.LAB) "Lab test" else "WHOOP")}  ${Fmt.decimal(r.value)}", Modifier.weight(1f), style = Type.subheadline)
            WText(tr("Delete"), Modifier.clickable { HealthspanPrefs.refs = refs - r; refs = HealthspanPrefs.refs; onChange() },
                style = Type.subheadline, color = c.alert)
        }
        if (adding) {
            Row(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                for ((isLab, label) in listOf(true to "Lab test", false to "WHOOP")) {
                    WText(tr(label), Modifier.clip(CircleShape).background(if (lab == isLab) c.textPrimary else c.raised)
                        .clickable { lab = isLab }.padding(horizontal = 14.dp, vertical = 7.dp),
                        style = Type.subheadlineSemibold, color = if (lab == isLab) c.background else c.textPrimary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                WText(tr("VO2 max"), Modifier.weight(1f), style = Type.subheadline)
                WText(Fmt.decimal(value), style = Type.headline)
            }
            Slider(value.toFloat(), { value = (it * 2).roundToInt() / 2.0 }, valueRange = 15f..90f,
                colors = SliderDefaults.colors(thumbColor = c.brand, activeTrackColor = c.brand, inactiveTrackColor = c.track))
            WText(tr("Wateen moves its estimate toward your results. A lab test counts more than WHOOP's number."), style = Type.caption, color = c.textTertiary)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), modifier = Modifier.padding(top = Spacing.xs)) {
                WText(tr("Cancel"), Modifier.clickable { adding = false }, style = Type.subheadline, color = c.textSecondary)
                WText(tr("Save"), Modifier.clickable {
                    HealthspanPrefs.refs = refs + VO2Reference(Date.now(), value, if (lab) VO2Reference.Kind.LAB else VO2Reference.Kind.WHOOP)
                    refs = HealthspanPrefs.refs; adding = false; onChange()
                }, style = Type.subheadlineSemibold, color = c.brand)
            }
        } else {
            WText("+ " + tr("Add a test result"), Modifier.padding(top = Spacing.xs).clickable { adding = true }, style = Type.subheadlineSemibold, color = c.brand)
        }
    }
}

@Composable
private fun LeanSection(onChange: () -> Unit) {
    val c = W.colors
    var lean by remember { mutableStateOf(HealthspanPrefs.leanMassPct) }
    Card {
        Row {
            WText(tr("Lean body mass"), Modifier.weight(1f), style = Type.headline)
            WText(if (lean > 0) tr("%@%%", Fmt.number(lean)) else tr("Not set"), color = c.textSecondary)
        }
        WText(tr("Optional. The share of your weight that isn't fat, from a body-composition scale. Left out of Wateen Age until you set it."),
            style = Type.caption, color = c.textTertiary)
        Slider(lean.toFloat(), { lean = it.roundToInt().toDouble() }, valueRange = 0f..95f,
            onValueChangeFinished = { HealthspanPrefs.leanMassPct = lean; onChange() },
            colors = SliderDefaults.colors(thumbColor = c.brand, activeTrackColor = c.brand, inactiveTrackColor = c.track))
        if (lean > 0) WText(tr("Clear"), Modifier.clickable { lean = 0.0; HealthspanPrefs.leanMassPct = 0.0; onChange() }, style = Type.subheadline, color = c.brand)
    }
}

@Composable
private fun About() {
    val c = W.colors
    val sources = HealthspanInput.entries.map { it.source }.distinct() + listOf(
        "Nes et al., Med Sci Sports Exerc 2011 (VO2 max formula)",
        "Uth et al., Eur J Appl Physiol 2004 (VO2 max from heart rate)",
        "Kaminsky et al., Mayo Clin Proc 2015 (VO2 max norms)",
        "WHOOP Healthspan white paper, 2025 (method idea)",
    )
    Card {
        WText(tr("How Wateen Age works"), style = Type.headline)
        WText(tr("Each habit changes long-term health risk by an amount measured in large published studies. Wateen turns that risk into years (about 10% more risk is one year older) and compares you with someone who meets the health guidelines. Habits that go together, like fitness and resting heart rate, are counted with an overlap correction so nothing is counted twice. It uses your last 6 months; Pace of Aging compares your last 30 days with that."),
            Modifier.padding(top = 6.dp), style = Type.subheadline, color = c.textSecondary)
        WText(tr("This is an estimate, not a medical test. The studies show links between habits and health, not proof that one causes the other."),
            Modifier.padding(top = 6.dp), style = Type.subheadline, color = c.textSecondary)
        WText(tr("Sources"), Modifier.padding(top = Spacing.xs), style = Type.subheadlineSemibold)
        for (s in sources) WText(s, style = Type.caption, color = c.textTertiary, convertDigits = false)
    }
}
