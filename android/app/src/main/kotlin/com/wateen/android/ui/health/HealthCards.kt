package com.wateen.android.ui.health

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wateen.android.data.ActivityStore
import com.wateen.android.data.CycleStore
import com.wateen.android.data.Intake
import com.wateen.android.data.Reminders
import com.wateen.android.data.S
import com.wateen.android.data.SleepPlanner
import com.wateen.android.data.rememberNotificationAsk
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.CancelButton
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.DateTimeRow
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.GlassText
import com.wateen.android.ui.Labeled
import com.wateen.android.ui.MetricSize
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.RaisedField
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Stepper
import com.wateen.android.ui.StepperRow
import com.wateen.android.ui.Sym
import com.wateen.android.ui.TextRow
import com.wateen.android.ui.TimeCapsule
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WDivider
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WSwitch
import com.wateen.android.ui.WText
import com.wateen.core.analytics.DetectedWorkout
import com.wateen.core.cycle.CycleModel
import com.wateen.core.time.Date
import kotlin.math.max
import kotlin.math.min

// MARK: - Sleep plan (SleepPlanViews.swift)

@Composable
fun SleepPlanCard(now: Long, showControls: Boolean = true) {
    val c = W.colors
    val entries by Intake.entries.collectAsState()
    val plan = SleepPlanner.plan(entries, now)
    val threshold = S.caffeineThreshold
    val ask = rememberNotificationAsk { ok -> if (!ok) S.windDownReminder = false; Reminders.syncWindDown() }
    LaunchedEffect(S.sleepNeed, S.usualWake) { Reminders.syncWindDown() }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardTitle("Tonight's plan", Sym("bed.double.fill"), c.sleep, Modifier.weight(1f))
                ClaimChip(ClaimKind.ESTIMATE)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                WText(Fmt.time(plan.bedtimeMs), style = Type.metric(MetricSize.card))
                WText(tr("in bed"), style = Type.subheadline, color = c.textSecondary, modifier = Modifier.padding(bottom = 5.dp))
            }
            WText(tr("For %@ of sleep before %@.", Fmt.durationHours(S.sleepNeed), Fmt.time(plan.wakeMs)), style = Type.footnote, color = c.textSecondary)
            WDivider()
            PlanRow(Sym("moon.zzz.fill"), "Wind down", Fmt.time(plan.windDownMs))
            PlanRow(Sym("fork.knife"), "Last big meal", Fmt.time(plan.lastMealMs))
            if (S.featureCaffeine) {
                PlanRow(Sym("cup.and.saucer.fill"), "Last coffee",
                    plan.coffeeCutoffMs?.let { if (it <= now + 300_000) tr("Now at the latest") else Fmt.time(it) } ?: tr("None today"))
                if (plan.caffeineAtBedtime >= 1) {
                    val over = plan.caffeineAtBedtime > threshold
                    WText(if (over) tr("About %lld mg of caffeine will still be active at bedtime, above your %lld mg sleep-safe level.", plan.caffeineAtBedtime.toLong(), threshold.toLong())
                        else tr("About %lld mg of caffeine will still be active at bedtime.", plan.caffeineAtBedtime.toLong()),
                        style = Type.caption, color = if (over) c.caution else c.textSecondary)
                }
            }
            if (showControls) {
                WDivider()
                Labeled("Sleep need") {
                    WText(Fmt.durationHours(S.sleepNeed), style = Type.subheadline, color = c.textSecondary)
                    Stepper(onMinus = { S.sleepNeed = max(6.0, S.sleepNeed - 0.25) }, onPlus = { S.sleepNeed = min(10.0, S.sleepNeed + 0.25) },
                        minusEnabled = S.sleepNeed > 6, plusEnabled = S.sleepNeed < 10)
                }
                Labeled("Usual wake time") { TimeCapsule("Usual wake time", S.usualWake) { S.usualWake = it } }
                Labeled("Wind-down reminder") {
                    WSwitch(S.windDownReminder, tint = c.sleep) { on -> S.windDownReminder = on; if (on) ask() else Reminders.syncWindDown() }
                }
                WText(tr("Uses your alarm time when an alarm is on. Once the band is paired, your need adapts to last night's sleep and today's strain."),
                    style = Type.caption, color = c.textTertiary)
            }
        }
    }
}

@Composable
private fun PlanRow(icon: ImageVector, title: String, value: String) {
    val c = W.colors
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = c.brand, modifier = Modifier.size(17.dp))
        WText(tr(title), style = Type.subheadline, modifier = Modifier.padding(start = 8.dp).weight(1f))
        WText(value.displayDigits(), style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"))
    }
}

// MARK: - Cycle (CycleViews.swift)

@Composable
fun CycleCard() {
    val c = W.colors
    var showLog by remember { mutableStateOf(false) }
    val model = CycleModel(CycleStore.decode(S.cycleStarts), S.periodLength)
    val now = Date.now()
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardTitle("Cycle", Sym("circle.circle"), c.sleep, Modifier.weight(1f))
                ClaimChip(ClaimKind.ESTIMATE)
            }
            val day = model.day(now)
            val phase = model.phase(now)
            if (day != null && phase != null) {
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WText(tr("Day %lld", day), style = Type.metric(MetricSize.card))
                    WText(tr(phase.title), style = Type.subheadlineSemibold, color = c.sleep, modifier = Modifier.padding(bottom = 4.dp))
                }
                CycleBar(min(day, model.averageLength), model.averageLength, S.periodLength)
                model.nextPeriod(now)?.let { next ->
                    val days = Fmt.daysAfter(next.millis, now.millis)
                    WText(when {
                        days < 0 -> if (-days == 1L) tr("Period expected 1 day ago. Log the start when it comes.") else tr("Period expected %lld days ago. Log the start when it comes.", -days)
                        else -> tr("Next period around %@, in %lld days. Average cycle %lld days.", Fmt.pattern(next, "EEE, MMM d", "EEE d MMMM"), days, model.averageLength)
                    }, style = Type.footnote, color = c.textSecondary)
                }
            } else {
                WText("—", style = Type.metric(MetricSize.card), color = c.textTertiary)
                PendingNote("Log the first day of your last period to see your phase and the next one.")
            }
            SecondaryButton(tr("Log period start"), Modifier.fillMaxWidth(), leading = Sym("plus")) { showLog = true }
        }
    }
    if (showLog) CycleLogSheet { showLog = false }
}

/** The cycle as a track: period, fertile window and today's dot. Runs right to left in Arabic. */
@Composable
fun CycleBar(day: Int, length: Int, periodLength: Int) {
    val c = W.colors
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(Modifier.fillMaxWidth().height(12.dp)) {
        val w = maxWidth.value
        val unit = w / max(length, 1)
        val ovulation = length - 14
        Box(Modifier.fillMaxWidth().height(12.dp).clip(CircleShape).background(c.track))
        // Box already mirrors offsets in RTL (start-based), like flipsForRightToLeftLayoutDirection.
        Box(Modifier.width((unit * periodLength).dp).height(12.dp).clip(CircleShape).background(Brush.horizontalGradient(if (rtl) CategoryGradient.sleep.reversed() else CategoryGradient.sleep)))
        Box(Modifier.offset(x = (unit * (ovulation - 3)).dp).width((unit * 4).dp).height(12.dp).clip(CircleShape)
            .background(Brush.horizontalGradient(if (rtl) CategoryGradient.hrv.reversed() else CategoryGradient.hrv)))
        Box(Modifier.offset(x = min(w - 12, unit * ((day - 1) % max(length, 1))).dp).size(12.dp).clip(CircleShape).background(c.textPrimary))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CycleLogSheet(onDismiss: () -> Unit) = WSheet(onDismiss) {
    val c = W.colors
    var date by remember { mutableStateOf(System.currentTimeMillis()) }
    var menu by remember { mutableStateOf<Date?>(null) }
    val dates = CycleStore.decode(S.cycleStarts).sortedByDescending { it.t }
    FormScreen("Period", trailing = { GlassText(tr("Done"), onClick = onDismiss) }) {
        FormSection(footer = "Add past periods too: a few months gives a better average.") {
            DateTimeRow("First day", date, { date = it }, max = System.currentTimeMillis(), withTime = false)
            RowDivider()
            FormRow(onClick = {
                val all = CycleStore.decode(S.cycleStarts) + Date(Fmt.startOfDay(date) / 1000.0)
                S.cycleStarts = CycleStore.encode(all.distinctBy { it.t.toLong() }.sortedBy { it.t })
            }) { WText(tr("Add"), color = c.brand) }
        }
        FormSection {
            StepperRow(tr("Period length"), tr(if (S.periodLength == 1) "%lld day" else "%lld days", S.periodLength),
                minusEnabled = S.periodLength > 2, plusEnabled = S.periodLength < 10,
                onMinus = { S.periodLength = max(2, S.periodLength - 1) }, onPlus = { S.periodLength = min(10, S.periodLength + 1) })
        }
        if (dates.isNotEmpty()) FormSection(header = "Logged", footer = "Touch and hold an entry to delete it.") {
            dates.forEachIndexed { i, d ->
                Box {
                    FormRow(Modifier.combinedClickable(onClick = {}, onLongClick = { menu = d })) { WText(Fmt.longDate(d)) }
                    DropdownMenu(menu == d, onDismissRequest = { menu = null }, containerColor = c.raised) {
                        DropdownMenuItem(text = { WText(tr("Delete"), color = c.alert) }, onClick = {
                            menu = null
                            S.cycleStarts = CycleStore.encode(CycleStore.decode(S.cycleStarts).filter { it.t.toLong() != d.t.toLong() })
                        })
                    }
                }
                if (i < dates.lastIndex) RowDivider()
            }
        }
    }
}

// MARK: - Activities (ActivityViews.swift)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ActivitiesCard(workouts: List<DetectedWorkout>) {
    val c = W.colors
    @Suppress("UNUSED_VARIABLE") val stamp = ActivityStore.stamp.intValue
    var naming by remember { mutableStateOf<DetectedWorkout?>(null) }
    var draftName by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf<String?>(null) }
    val today = ActivityStore.manual.filter { Fmt.daysAfter((it.start * 1000).toLong(), System.currentTimeMillis()) == 0L }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (workouts.isEmpty() && today.isEmpty()) PendingNote("Workouts are detected from heart rate and movement. You can name them, or add one yourself.")
            for (w in workouts) {
                val name = ActivityStore.name(w)
                Box(Modifier.combinedClickable(onClick = { draftName = name ?: tr(w.guess); naming = w })) {
                    ActivityRow(name ?: w.guess, tr("%@ · %@ · avg %@", Fmt.time(w.start), Fmt.duration(w.minutes), Fmt.bpm(w.avgHR)),
                        Fmt.decimal(w.strain), Sym("figure.run"))
                }
            }
            for (m in today) Box {
                Box(Modifier.combinedClickable(onClick = {}, onLongClick = { menu = m.id })) {
                    ActivityRow(m.name, tr("%@ · %@ · added by you", Fmt.time((m.start * 1000).toLong()), Fmt.duration(m.minutes)), null, Sym("plus.circle"))
                }
                DropdownMenu(menu == m.id, onDismissRequest = { menu = null }, containerColor = c.raised) {
                    DropdownMenuItem(text = { WText(tr("Delete"), color = c.alert) }, onClick = {
                        menu = null; ActivityStore.manual = ActivityStore.manual.filter { it.id != m.id }
                    })
                }
            }
            SecondaryButton(tr("Add activity"), leading = Sym("plus")) { adding = true }
        }
    }
    naming?.let { w ->
        AlertDialog(
            onDismissRequest = { naming = null }, containerColor = c.surface,
            title = { WText(tr("Name this workout"), style = Type.headline) },
            text = { RaisedField(draftName, { draftName = it }, "e.g. Padel", Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = {
                    if (draftName.isNotBlank()) ActivityStore.setName(draftName.trim(), w)
                    naming = null
                }) { WText(tr("Save"), color = c.brand, style = Type.headline) }
            },
            dismissButton = { TextButton(onClick = { naming = null }) { WText(tr("Cancel"), color = c.brand) } },
        )
    }
    if (adding) AddActivitySheet(onDismiss = { adding = false }) { ActivityStore.manual = ActivityStore.manual + it }
}

/** Tinted icon tile, title and detail, strain on the right with a small label. */
@Composable
private fun ActivityRow(title: String, detail: String, trailing: String?, icon: ImageVector) {
    val c = W.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalAlignment = Alignment.CenterVertically) {
        IconTile(icon, c.activity)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(tr(title), style = Type.subheadlineSemibold)
            WText(detail, style = Type.caption, color = c.textSecondary)
        }
        if (trailing != null) Column(horizontalAlignment = Alignment.End) {
            WText(trailing, style = Type.title3.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
            WText(tr("strain"), style = Type.caption2, color = c.textSecondary)
        }
    }
}

@Composable
fun AddActivitySheet(onDismiss: () -> Unit, onAdd: (ActivityStore.Manual) -> Unit) = WSheet(onDismiss) {
    var name by remember { mutableStateOf("") }
    var start by remember { mutableStateOf(System.currentTimeMillis() - 3_600_000) }
    var minutes by remember { mutableStateOf(45.0) }
    FormScreen("Add activity", leading = { CancelButton(onDismiss) }, trailing = {
        GlassText(tr("Add"), enabled = name.isNotBlank()) {
            onAdd(ActivityStore.Manual(name = name.trim(), start = start / 1000.0, minutes = minutes)); onDismiss()
        }
    }) {
        FormSection {
            TextRow(name, { name = it }, "Activity, e.g. Padel")
            RowDivider()
            DateTimeRow("Started", start, { start = it }, max = System.currentTimeMillis())
            RowDivider()
            StepperRow(Fmt.duration(minutes), "", minusEnabled = minutes > 5, plusEnabled = minutes < 300,
                onMinus = { minutes = max(5.0, minutes - 5) }, onPlus = { minutes = min(300.0, minutes + 5) })
        }
    }
}
