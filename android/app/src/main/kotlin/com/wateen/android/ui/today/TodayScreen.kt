package com.wateen.android.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wateen.android.ble.BandHub
import com.wateen.android.data.ActivityStore
import com.wateen.android.data.BakeoffStore
import com.wateen.android.data.BandStore
import com.wateen.android.data.DemoMode
import com.wateen.android.data.Insights
import com.wateen.android.data.Intake
import com.wateen.android.data.IntakeEntry
import com.wateen.android.data.IntakeKind
import com.wateen.android.data.LockScreenCountdown
import com.wateen.android.data.RamadanSchedule
import com.wateen.android.data.ResponseCenter
import com.wateen.android.data.S
import com.wateen.android.data.SleepPlanner
import com.wateen.android.data.UnlockWindow
import com.wateen.android.data.caffeineDoses
import com.wateen.android.data.displayName
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.HijriDate
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AICard
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.Drops
import com.wateen.android.ui.GlassIcon
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.LinkButton
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.MetricSize
import com.wateen.android.ui.Meter
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.Radius
import com.wateen.android.ui.RingCenter
import com.wateen.android.ui.RingSummary
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.SectionHeader
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WDivider
import com.wateen.android.ui.WText
import com.wateen.android.ui.glassCapsule
import com.wateen.android.ui.health.AlarmScreen
import com.wateen.android.ui.health.BandScreen
import com.wateen.android.ui.health.SleepScreen
import com.wateen.android.ui.health.StrainScreen
import com.wateen.android.ui.importer.WhoopImportScreen
import com.wateen.android.ui.nutrition.AddFoodSheet
import com.wateen.android.ui.nutrition.CustomCaffeineSheet
import com.wateen.android.ui.settings.DemoBadge
import com.wateen.android.ui.settings.SettingsSheet
import com.wateen.core.analytics.RecoveryScore
import com.wateen.core.intake.CaffeineModel
import com.wateen.core.intake.CaffeinePreset
import com.wateen.core.ramadan.FastingDay
import com.wateen.core.time.Date
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** Pushed health screens (HealthRoute). */
enum class HealthRoute { SLEEP, STRAIN, ALARM, BAND }

@Composable
fun openHealth(): (HealthRoute) -> Unit {
    val nav = LocalNav.current
    return { r ->
        nav.push(r.name) {
            when (r) {
                HealthRoute.SLEEP -> SleepScreen()
                HealthRoute.STRAIN -> StrainScreen()
                HealthRoute.ALARM -> AlarmScreen()
                HealthRoute.BAND -> BandScreen()
            }
        }
    }
}

/** A clock that ticks once a minute (TimelineView(.everyMinute)). */
@Composable
fun rememberMinuteClock(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

/**
 * Today, per the approved homepage (TodayView.swift): date header, Recovery
 * ring, briefing, quick log, Body, Fuel, and the day's timeline. Band metrics
 * show honest empty states until the band is paired.
 */
@Composable
fun TodayScreen() {
    var showSettings by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var showMeal by remember { mutableStateOf(false) }
    var showCaffeine by remember { mutableStateOf(false) }
    var caffeineMenu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val clock = rememberMinuteClock()
    val entries by Intake.entries.collectAsState()
    // The timeline ticks once a minute; a drink logged since must still count.
    val now = maxOf(clock, System.currentTimeMillis())
    val c = W.colors
    val insights = Insights
    val band = BandHub.ble
    val open = openHealth()

    val dayStart = Fmt.startOfDay(now)
    val today = entries.filter { it.date >= dayStart && it.date < dayStart + 86_400_000 }
    val meals = today.filter { it.kind == IntakeKind.MEAL }
    val kcal = meals.sumOf { it.amount }
    val protein = meals.sumOf { it.protein ?: 0.0 }
    val water = today.filter { it.kind == IntakeKind.WATER }.sumOf { it.amount }
    val model = CaffeineModel(S.caffeineHalfLife)
    val doses = entries.filter { it.kind == IntakeKind.CAFFEINE && it.date > now - model.lookbackMs }.caffeineDoses()
    val caffeine = model.amount(now, doses)
    val clearBy = model.timeBelow(S.caffeineThreshold, now, doses)
    val threshold = S.caffeineThreshold
    fun logged() = haptic.performHapticFeedback(HapticFeedbackType.LongPress)

    LaunchedEffect(now, entries.size) {
        ResponseCenter.evaluate(entries.filter { it.kind != IntakeKind.WATER && it.date > now - 86_400_000 }.map { it.date })
    }

    Screen(
        title = greeting(now),
        glow = GlowStyle.TODAY,
        leading = { DemoBadge() },
        trailing = { GlassIcon(Sym("gearshape"), tr("Settings"), tint = c.brand) { showSettings = true } },
    ) {
        // Header: Gregorian and Hijri dates, read once in the app's language.
        val greg = Fmt.weekdayDayMonth(now)
        val hijri = HijriDate(now, S.hijriAdjustment)
        WText(if (S.featureHijri) greg + " · " + hijri.text else greg, style = Type.footnoteSemibold, color = c.textSecondary,
            modifier = Modifier.padding(top = 0.dp).semantics(mergeDescendants = true) {})

        if (RamadanSchedule.isActive(now)) {
            // Water since the last iftar: the eating window runs past midnight.
            val rDay = RamadanSchedule.day(now)
            val windowStart = if (rDay.state == FastingDay.State.EATING) rDay.iftarMs - 86_400_000 else dayStart
            RamadanCard(now, entries.filter { it.kind == IntakeKind.WATER && it.date >= windowStart && it.date <= now }.sumOf { it.amount })
        }

        if (MembershipCard.isVisible(now)) MembershipCard(now)

        // Recovery hero.
        Box(Modifier.clickable(role = Role.Button) { open(HealthRoute.SLEEP) }) {
            val n = insights.night
            RingSummary(
                progress = insights.recovery?.let { it.score / 100.0 }, stops = CategoryGradient.recovery,
                headline = recoveryHeadline(),
                rows = listOf(
                    "HRV" to (n?.rmssd?.let { Fmt.ms(it) } ?: "—"),
                    "Resting HR" to (n?.restingHR?.let { Fmt.bpm(it) } ?: "—"),
                    "Sleep" to (n?.let { Fmt.durationHours(it.asleepMinutes / 60) } ?: "—"),
                ),
            ) { RingCenter(insights.recovery?.let { "${it.score}%" }, "Recovery") }
        }

        // Briefing: only things Wateen actually knows today.
        AICard(title = "Today's briefing") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                WText(tr(briefingLine()), style = Type.subheadlineSemibold)
                insights.recovery?.let { r ->
                    Evidence(ClaimKind.ESTIMATE,
                        tr("Recovery %lld%%.", r.score) + " " + tr(if (r.hrvZ >= 0) "HRV is above your baseline." else "HRV is below your baseline.") +
                            " " + tr(if (r.rhrZ <= 0) "Resting heart rate is at or below it." else "Resting heart rate is above it."),
                        tempNote(r))
                }
                if (S.featureCaffeine && caffeine >= 1) {
                    val note = clearBy?.let { t ->
                        val days = Fmt.daysAfter(t, now)
                        when {
                            t <= now -> tr("Already below the %lld mg sleep-safe level.", threshold.toInt())
                            days >= 2 -> tr("Stays above %lld mg for more than a day.", threshold.toInt())
                            else -> tr(if (days == 0L) "Below %lld mg from about %@." else "Below %lld mg from about %@ tomorrow.", threshold.toInt(), Fmt.time(t))
                        }
                    }
                    Evidence(ClaimKind.ESTIMATE, tr("About %lld mg of caffeine is still active.", caffeine.roundToLong()), note)
                }
                if (water > 0 || kcal > 0) Evidence(ClaimKind.MEASURED, tr("Logged so far: %@ of water, %lld kcal.", Fmt.water(water), kcal.toLong()), null)
                val plan = SleepPlanner.plan(entries, now)
                val coffeeNote = if (!S.featureCaffeine) null
                else plan.coffeeCutoffMs?.let { tr("Last coffee by %@.", Fmt.time(it)) } ?: tr("No more coffee today if you want to sleep well.")
                Evidence(ClaimKind.ESTIMATE, tr("Bed by %@ for your sleep need.", Fmt.time(plan.bedtimeMs)), coffeeNote)
                if ((!S.featureCaffeine || caffeine < 1) && water == 0.0 && kcal == 0.0)
                    Evidence(ClaimKind.MEASURED, tr("Nothing logged yet today."), tr("Use the buttons below to log a meal, water or caffeine."))
            }
        }

        // Instant responses to today's caffeine and meals.
        val reacted = today.filter { it.kind != IntakeKind.WATER }.mapNotNull { e -> ResponseCenter.response(e.date)?.let { e to it } }
        if (reacted.isNotEmpty()) {
            Card {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    CardTitle("How your body responded", Sym("waveform.path.ecg"), c.heartRate)
                    for ((e, r) in reacted) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                            ClaimChip(ClaimKind.MEASURED)
                            WText(ResponseCenter.sentence(r, e.displayName), style = Type.subheadline)
                        }
                    }
                    WText(tr("One event is a measurement, not a pattern. Lab looks for patterns over weeks."), style = Type.caption, color = c.textTertiary)
                }
            }
        }

        // Quick log.
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            QuickButton("Meal", Sym("plus"), c.nutrition) { showMeal = true }
            QuickButton("Water", Sym("drop.fill"), c.water, label = tr("Log 250 millilitres of water")) { Intake.logWater(250.0); logged() }
            if (S.featureCaffeine) {
                Box(Modifier.weight(1f)) {
                    BoxQuickButton("Caffeine", Sym("cup.and.saucer.fill"), c.nutrition) { caffeineMenu = true }
                    DropdownMenu(caffeineMenu, onDismissRequest = { caffeineMenu = false }, containerColor = c.raised) {
                        for (p in CaffeinePreset.all) DropdownMenuItem(
                            text = { WText(tr("%@, %lld mg", tr(p.name), p.milligrams.toLong()), style = Type.body) },
                            onClick = { caffeineMenu = false; Intake.logCaffeine(p.milligrams, p.name); logged() })
                        HorizontalDivider(color = c.separator)
                        DropdownMenuItem(text = { WText(tr("Custom amount or time…"), style = Type.body) },
                            onClick = { caffeineMenu = false; showCaffeine = true })
                    }
                }
            }
        }

        // Body.
        SectionHeader("Body")
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            BodyCard("Sleep", Sym("moon.fill"), c.sleep, insights.night?.let { Fmt.durationHours(it.asleepMinutes / 60) }, null,
                insights.night?.let { tr("%@ efficiency", Fmt.percent(it.efficiency * 100)) } ?: "No night yet") { open(HealthRoute.SLEEP) }
            BodyCard("Activity", Sym("bolt.fill"), c.activity, insights.strain?.let { Fmt.decimal(it.strain) }, "strain",
                insights.steps?.let { tr("%@ steps", Fmt.number(it)) } ?: if (insights.strain == null) "No band data" else "Day strain, estimate") { open(HealthRoute.STRAIN) }
        }
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CardTitle(if (band.liveBPM == null) "Resting HR" else "Heart rate", Sym("heart.fill"), c.heartRate)
                        ValueLine(band.liveBPM?.toString() ?: insights.night?.restingHR?.roundToInt()?.toString(), "bpm")
                    }
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CardTitle("HRV", Sym("waveform.path.ecg"), c.hrv)
                        ValueLine(insights.night?.rmssd?.roundToInt()?.toString(), "ms")
                    }
                }
                val b = insights.baseline.lnRMSSD
                val r = insights.baseline.restingHR
                if (b != null && r != null) {
                    WText(tr("Your usual: HRV %lld–%lld ms, resting HR %lld–%lld bpm.", exp(b.mean - b.sd).toLong(), exp(b.mean + b.sd).toLong(),
                        (r.mean - r.sd).toLong(), (r.mean + r.sd).toLong()), style = Type.caption, color = c.textSecondary)
                } else {
                    PendingNote(if (band.isPaired) "Your usual range appears after 3 nights with the band." else "Live heart rate and your usual range appear once the band is paired.")
                }
            }
        }

        // Fuel.
        SectionHeader("Fuel") { LinkButton(tr("Log")) { showMeal = true } }
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                CardTitle("Nutrition", Sym("fork.knife"), c.nutrition)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    WText(Fmt.number(kcal), style = Type.metric(MetricSize.card))
                    WText(tr("of %lld kcal", S.kcalGoal.toLong()), style = Type.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 5.dp))
                }
                Meter(kcal / maxOf(S.kcalGoal, 1.0), CategoryGradient.nutrition)
                WText(tr("%lld of %lld g protein", protein.roundToLong(), S.proteinGoal.roundToLong()), style = Type.caption, color = c.textSecondary)
                WDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        CardTitle("Water", Sym("drop.fill"), c.water)
                        WText(tr("%@ of %@", Fmt.water(water), Fmt.water(S.waterGoal)), style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"))
                        Drops(kotlin.math.floor(water / maxOf(S.waterGoal, 1.0) * 10).toInt())
                    }
                    SecondaryButton(Fmt.ml(250.0), leading = Sym("plus")) { Intake.logWater(250.0); logged() }
                }
            }
        }

        // Timeline.
        SectionHeader("Today")
        Timeline(today, now, bandEvents(dayStart))
    }

    if (showSettings) SettingsSheet { showSettings = false }
    if (showMeal) AddFoodSheet(onDismiss = { showMeal = false }) { name, k, p, cb, f, date ->
        Intake.logMeal(name, k, p, cb, f, date); logged()
    }
    if (showCaffeine) CustomCaffeineSheet(onDismiss = { showCaffeine = false }) { mg, date ->
        Intake.logCaffeine(mg, "Caffeine", date); logged()
    }
}

private fun greeting(nowMs: Long): String {
    val name = S.name.trim()
    return when (Fmt.hour(nowMs)) {
        in 5 until 12 -> if (name.isEmpty()) tr("Good morning") else tr("Good morning, %@", name)
        in 12 until 17 -> if (name.isEmpty()) tr("Good afternoon") else tr("Good afternoon, %@", name)
        else -> if (name.isEmpty()) tr("Good evening") else tr("Good evening, %@", name)
    }
}

private fun recoveryHeadline(): String {
    val i = Insights
    i.recovery?.let { r ->
        return when (r.level) {
            RecoveryScore.Level.HIGH -> "Recovered, ready to push"
            RecoveryScore.Level.MEDIUM -> "Steady, train with care"
            RecoveryScore.Level.LOW -> "Low, take it easy"
        }
    }
    val n = i.night
    if (n != null && n.lowQuality) return "Not scored: patchy data last night"
    if (n != null) {
        val left = i.calibrationNightsLeft
        if (left == 0) return "Not scored: no HRV or resting heart rate last night"
        return if (left == 1) tr("Learning you: 1 more night") else tr("Learning you: %lld more nights", left)
    }
    return if (BandHub.ble.isPaired) "Wear the band tonight" else "Waiting for your band"
}

private fun briefingLine(): String = when {
    Insights.recovery != null -> "Here's how your body is doing today."
    Insights.night != null -> "Sleep is recorded. Recovery starts once Wateen knows your baseline."
    else -> "Your recovery, sleep and strain start after your first night with the band."
}

private fun tempNote(r: RecoveryScore): String? {
    val d = r.tempDelta ?: return null
    if (abs(d) < 0.5) return null
    return tr("Skin temperature is %@° from your normal.", Fmt.signed(d))
}

private data class BandEvent(val dateMs: Long, val title: String, val detail: String, val symbol: String)

private fun bandEvents(dayStart: Long): List<BandEvent> {
    val out = mutableListOf<BandEvent>()
    val n = Insights.night
    if (n != null && n.outOfBed.millis >= dayStart - 6 * 3_600_000) {
        if (n.inBed.millis >= dayStart) out += BandEvent(n.inBed.millis, tr("In bed"), tr("Sleep started"), "moon.fill")
        val src = when (n.source) { "whoop" -> " (Whoop)"; "apple" -> " (" + tr("Apple Health") + ")"; else -> "" }
        out += BandEvent(maxOf(n.outOfBed.millis, dayStart), tr("Woke up"), tr("%@ asleep", Fmt.durationHours(n.asleepMinutes / 60)) + src, "sun.max.fill")
    }
    for (w in Insights.workouts) {
        out += BandEvent(w.start.millis, ActivityStore.name(w) ?: w.guess,
            tr("%@ · strain %@", Fmt.duration(w.minutes), Fmt.decimal(w.strain)), "figure.run")
    }
    return out
}

@Composable
private fun Evidence(kind: ClaimKind, text: String, note: String?) {
    val c = W.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Box(Modifier.padding(top = 2.dp)) { ClaimChip(kind) }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(tr(text), style = Type.body.copy(fontSize = Type.subheadline.fontSize, lineHeight = Type.subheadline.lineHeight))
            if (note != null) WText(tr(note), style = Type.caption, color = c.textSecondary)
        }
    }
}

@Composable
private fun RowScope.QuickButton(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, label: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.weight(1f).heightIn(min = 44.dp).glassCapsule().clickable(role = Role.Button, onClick = onClick)
            .then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        WText(tr(title), style = Type.subheadlineSemibold, maxLines = 1)
    }
}

@Composable
private fun BoxQuickButton(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).glassCapsule().clickable(role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(6.dp))
        WText(tr(title), style = Type.subheadlineSemibold, maxLines = 1)
    }
}

@Composable
private fun ValueLine(value: String?, unit: String?) {
    val c = W.colors
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        WText(value?.displayDigits() ?: "—", style = Type.metric(MetricSize.card), color = if (value == null) c.textTertiary else c.textPrimary, maxLines = 1)
        if (unit != null) WText(tr(unit), style = Type.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 5.dp))
    }
}

@Composable
private fun RowScope.BodyCard(title: String, icon: androidx.compose.ui.graphics.vector.ImageVector, color: Color, value: String?, unit: String?, note: String, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(Radius.card)).background(W.colors.surface)
            .clickable(role = Role.Button, onClick = onClick).padding(Spacing.m)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CardTitle(title, icon, color)
        ValueLine(value, unit)
        WText(tr(note), style = Type.caption, color = W.colors.textSecondary)
    }
}

// MARK: Timeline

private sealed interface Item {
    val date: Long
    data class Entry(val e: IntakeEntry) : Item { override val date get() = e.date }
    data class Band(val b: BandEvent) : Item { override val date get() = b.dateMs }
    data class Now(override val date: Long) : Item
}

/** The day as a list of what happened, with a "Now" marker. */
@Composable
private fun Timeline(entries: List<IntakeEntry>, now: Long, bandEvents: List<BandEvent>) {
    val c = W.colors
    val items = (entries.map { Item.Entry(it) } + bandEvents.map { Item.Band(it) } + Item.Now(now)).sortedBy { it.date }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.surface).padding(horizontal = Spacing.m, vertical = 6.dp)) {
        for (item in items) {
            Row(Modifier.fillMaxWidth().padding(vertical = 9.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                WText(Fmt.time(item.date), style = Type.caption.copy(fontFeatureSettings = "tnum"), color = c.textSecondary, modifier = Modifier.width(62.dp), maxLines = 1)
                Box(Modifier.padding(top = 3.dp).size(10.dp).clip(CircleShape).background(dotColor(item)))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    when (item) {
                        is Item.Now -> {
                            WText(tr("Now"), style = Type.subheadlineSemibold.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold))
                            if (entries.isEmpty()) WText(tr("Logs you add today appear on this line."), style = Type.caption, color = c.textSecondary)
                        }
                        is Item.Band -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Sym(item.b.symbol), null, tint = c.textPrimary, modifier = Modifier.size(17.dp))
                                WText(tr(item.b.title), style = Type.subheadlineSemibold)
                            }
                            WText(tr(item.b.detail), style = Type.caption, color = c.textSecondary)
                        }
                        is Item.Entry -> {
                            val e = item.e
                            WText(e.displayName, style = Type.subheadlineSemibold)
                            WText(detail(e), style = Type.caption, color = c.textSecondary)
                            val r = ResponseCenter.response(e.date)
                            if (r != null && r.isNotable) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    ClaimChip(ClaimKind.MEASURED)
                                    WText(tr("HR %@%lld bpm after", if (r.deltaBPM > 0) "+" else "−", abs(r.deltaBPM).roundToLong()),
                                        style = Type.captionSemibold, color = c.heartRate)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun dotColor(item: Item): Color = when (item) {
    is Item.Now -> W.colors.textPrimary
    is Item.Band -> if (item.b.symbol == "moon.fill" || item.b.symbol == "sun.max.fill") W.colors.sleep else W.colors.activity
    is Item.Entry -> when (item.e.kind) {
        IntakeKind.WATER -> CategoryGradient.water[1]
        IntakeKind.CAFFEINE, IntakeKind.MEAL -> CategoryGradient.nutrition[2]
    }
}

private fun detail(e: IntakeEntry): String = when (e.kind) {
    IntakeKind.WATER -> Fmt.ml(e.amount)
    IntakeKind.CAFFEINE -> tr("%lld mg caffeine", e.amount.toLong())
    IntakeKind.MEAL -> e.protein?.let { tr("%@, %@", Fmt.kcal(e.amount), tr("%lld g protein", it.toLong())) } ?: Fmt.kcal(e.amount)
}

// MARK: Ramadan and the Whoop month

@Composable
fun RamadanCard(now: Long, waterToday: Double) {
    val c = W.colors
    val day = RamadanSchedule.day(now)
    var onLockScreen by remember { mutableStateOf(LockScreenCountdown.isRunning()) }
    LaunchedEffect(now) { onLockScreen = LockScreenCountdown.isRunning() }
    val left = maxOf(0L, day.nextChangeMs - now) / 1000
    val h = left / 3600; val m = left % 3600 / 60
    val fasting = day.state == FastingDay.State.FASTING
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            CardTitle(if (fasting) "Fasting" else "Ramadan · eating window", Sym("moon.stars.fill"), c.ai)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WText(Fmt.duration((h * 60 + m).toDouble()), style = Type.metric(MetricSize.card))
                WText(tr(if (fasting) "to iftar" else "until suhoor ends"), style = Type.subheadline, color = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
            }
            val p = day.progress
            if (p != null) {
                Meter(p, CategoryGradient.ai, height = 8.dp)
                WText(tr("Iftar at %@.", Fmt.time(day.iftarMs)), style = Type.footnote, color = c.textSecondary)
            } else {
                val need = maxOf(0.0, S.waterGoal - waterToday)
                WText(if (need > 0) tr("Suhoor ends at %@. About %@ of water to go, spread across the evening.", Fmt.time(day.fastStartMs), Fmt.water(need))
                else tr("Suhoor ends at %@. Water goal reached.", Fmt.time(day.fastStartMs)), style = Type.footnote, color = c.textSecondary)
            }
            SecondaryButton(
                tr(if (onLockScreen) "Remove from Lock Screen" else "Show on Lock Screen"),
                Modifier.fillMaxWidth(), enabled = onLockScreen || LockScreenCountdown.enabled,
                leading = Sym(if (onLockScreen) "xmark" else "lock.iphone"),
            ) {
                if (onLockScreen) { LockScreenCountdown.stop(); onLockScreen = false } else onLockScreen = LockScreenCountdown.startFasting(day)
            }
            if (!LockScreenCountdown.enabled)
                WText(tr("Turn on Live Activities for Wateen in the iPhone's Settings to show this on the Lock Screen."), style = Type.caption, color = c.textTertiary)
        }
    }
}

/** The one Whoop month, counted down, with the weekly to-do (MembershipCard.swift). */
object MembershipCard {
    fun isVisible(nowMs: Long): Boolean {
        val end = UnlockWindow.membershipEnd ?: return false
        val now = Date(nowMs / 1000.0)
        if (BakeoffStore.lockedOn != null && now >= end) return false
        return now < end + 4 * 86_400.0
    }

    @Composable
    operator fun invoke(nowMs: Long) {
        val c = W.colors
        val nav = LocalNav.current
        val now = Date(nowMs / 1000.0)
        val start = UnlockWindow.membershipStart ?: now
        val end = UnlockWindow.membershipEnd ?: now
        val left = UnlockWindow.daysLeft(end, now) ?: 0
        val progress = (now.timeIntervalSince(start) / (UnlockWindow.membershipDays * 86_400.0)).coerceIn(0.0, 1.0)
        val lastImport = BandStore.importDate
        val ended = now >= end
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                CardTitle("Whoop month", Sym("calendar"), c.ai)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WText(if (ended) tr("Ended") else "$left", style = Type.metric(MetricSize.card))
                    if (!ended) WText(tr(if (left == 1) "day left" else "days left"), style = Type.subheadline, color = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
                }
                Meter(progress, CategoryGradient.ai, height = 8.dp)
                WText(when {
                    ended -> tr("Import your final Whoop export now. The picks lock in 3 days after the end.")
                    left <= 2 -> tr("Last chance: export your Whoop data, import it here and share results from Lab > Scores.")
                    else -> tr("Once a week: export your Whoop data, import it here, then share results from Lab > Scores.")
                }, style = Type.footnote, color = c.textSecondary)
                WText(lastImport?.let { tr("Last Whoop import: %@.", Fmt.relative(it.millis)) } ?: tr("No Whoop import yet."), style = Type.caption, color = c.textTertiary)
                SecondaryButton(tr("Import from Whoop"), Modifier.fillMaxWidth(), leading = Sym("square.and.arrow.down")) {
                    nav.push("whoopImport") { WhoopImportScreen() }
                }
            }
        }
    }
}
