package com.wateen.android.ui.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wateen.android.data.BandStore
import com.wateen.android.data.Insights
import com.wateen.android.data.IntakeEntry
import com.wateen.android.data.IntakeKind
import com.wateen.android.data.StringPref
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AICard
import com.wateen.android.ui.Card
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.GlassText
import com.wateen.android.ui.LinkButton
import com.wateen.android.ui.LocalDismiss
import com.wateen.android.ui.Meter
import com.wateen.android.ui.PickerRow
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.SectionHeader
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.StrengthDots
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WText
import com.wateen.android.ui.WTextField
import com.wateen.android.ui.health.Confirm
import com.wateen.core.analytics.DaySummary
import com.wateen.core.analytics.Experiment
import com.wateen.core.analytics.PatternEngine
import com.wateen.core.analytics.PatternPoint
import com.wateen.core.analytics.PatternResult
import com.wateen.core.analytics.SleepNight
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// MARK: - Lab > Patterns (PatternViews.swift)
//
// Built-in comparisons and your own 2-week experiments.

object Experiments {
    private var json by StringPref("lab.experiments", "[]")

    val all: List<Experiment>
        get() = runCatching {
            val a = JSONArray(json)
            (0 until a.length()).mapNotNull { i ->
                val o = a.getJSONObject(i)
                val metric = Experiment.Metric.of(o.optString("metric")) ?: return@mapNotNull null
                Experiment(o.getString("id"), o.getString("name"), metric, Date(o.getDouble("start")), o.optInt("days", 14))
            }
        }.getOrDefault(emptyList())

    fun save(list: List<Experiment>) {
        json = JSONArray(list.map { e ->
            JSONObject().put("id", e.id).put("name", e.name).put("metric", e.metric.raw).put("start", e.start.t).put("days", e.days)
        }).toString()
    }
}

@Composable
fun PatternsSection(entries: List<IntakeEntry>) {
    val c = W.colors
    var results by remember { mutableStateOf<List<PatternResult>>(emptyList()) }
    var nights by remember { mutableStateOf<List<SleepNight>>(emptyList()) }
    var showNew by remember { mutableStateOf(false) }
    val experiments = Experiments.all

    LaunchedEffect(Insights.updated, entries.size) {
        val events = entries.mapNotNull { e ->
            when (e.kind) {
                IntakeKind.MEAL -> PatternEngine.Event(PatternEngine.Event.Kind.MEAL, Date(e.date / 1000.0))
                IntakeKind.CAFFEINE -> PatternEngine.Event(PatternEngine.Event.Kind.CAFFEINE, Date(e.date / 1000.0))
                IntakeKind.WATER -> null
            }
        }
        val (r, n) = withContext(Dispatchers.Default) {
            val ns = BandStore.nights()
            val days = BandStore.days().toMutableList()
            BandStore.savedImport()?.let { imp ->
                days += imp.days.map { DaySummary(WCalendar.current.startOfDay(it.cycleStart), it.strain, null, "whoop") }
            }
            PatternEngine.run(ns, events, days) to ns
        }
        results = r; nights = n
    }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        AICard("How patterns work") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                WText(tr("Wateen compares nights and days with and without something you did, like a late meal or afternoon coffee."), style = Type.subheadline)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Top) {
                    ClaimChip(ClaimKind.PATTERN)
                    WText(tr("Each pattern shows the actual days as dots, how often it held, its strength, and \"not proven\"."), style = Type.subheadline)
                }
            }
        }

        if (results.isEmpty()) Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                WText(tr("No patterns yet"), style = Type.subheadlineSemibold)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    StrengthDots(0)
                    WText(tr("Needs at least 4 nights with and 4 without each habit, from band data plus your logs."), style = Type.caption, color = c.textSecondary)
                }
            }
        } else for (r in results) PatternCard(r)

        SectionHeader("Experiments") { LinkButton(tr("Start")) { showNew = true } }
        if (experiments.isEmpty()) Card {
            WText(tr("Try one change for two weeks, like no caffeine after 2 PM, and Wateen compares those nights with the two weeks before."),
                style = Type.footnote, color = c.textSecondary)
        }
        for (e in experiments) ExperimentCard(e, nights) { Experiments.save(Experiments.all.filter { it.id != e.id }) }
    }

    if (showNew) NewExperimentSheet({ showNew = false }) { e -> Experiments.save(Experiments.all + e) }
}

@Composable
fun PatternCard(result: PatternResult) {
    val c = W.colors
    val d = abs(result.delta)
    val better = if (result.higherIsBetter) result.delta > 0 else result.delta < 0
    val key = (if (result.delta > 0) "%@ more %@" else "%@ less %@") + if (better) " (better)" else " (worse)"
    val effect = tr(key, Fmt.amount(d, result.unit), tr(result.outcome))
    Card(Modifier.semantics(mergeDescendants = true) {}) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.Top) {
                WText(tr(result.title) + " " + Fmt.arrow + " " + tr(result.outcome), style = Type.subheadlineSemibold, modifier = Modifier.weight(1f))
                ClaimChip(ClaimKind.PATTERN)
            }
            WText(tr("On those nights: %@, on average.", effect), style = Type.footnote)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { DotStrip(result.points, Modifier.fillMaxWidth().height(54.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                StrengthDots(result.strength)
                WText(tr("Held on %lld%% of %lld nights · %lld without", (result.hitRate * 100).roundToInt(), result.exposedCount, result.controlCount),
                    style = Type.caption, color = c.textSecondary)
            }
            WText(tr("Likely related, not proven. Other things you did may explain it."), style = Type.caption, color = c.textTertiary)
        }
    }
}

/** Each night as a dot: exposed nights filled, others hollow, on one value axis. */
@Composable
fun DotStrip(points: List<PatternPoint>, modifier: Modifier) {
    val c = W.colors
    Box(modifier.padding(bottom = 10.dp).clearAndSetSemantics { }) {
        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val values = points.map { it.value }
            val lo = values.minOrNull() ?: 0.0
            val hi = max(values.maxOrNull() ?: 1.0, lo + 1)
            val mid = size.height / 2
            drawLine(c.track, Offset(0f, mid), Offset(size.width, mid), 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
            val r = 5.dp.toPx()
            for (p in points) {
                val x = ((p.value - lo) / (hi - lo)).toFloat() * (size.width - 2 * r) + r
                val y = mid + if (p.exposed) -10.dp.toPx() else 10.dp.toPx()
                if (p.exposed) drawCircle(c.ai, r, Offset(x, y)) else drawCircle(c.textTertiary, r - 0.75.dp.toPx(), Offset(x, y), style = Stroke(1.5.dp.toPx()))
            }
        }
        Row(Modifier.align(Alignment.BottomEnd).padding(top = 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Legend("circle.fill", tr("with"), c.ai)
            Legend("circle", tr("without"), c.textTertiary)
        }
    }
}

@Composable
private fun Legend(icon: String, text: String, color: androidx.compose.ui.graphics.Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(Sym(icon), null, tint = color, modifier = Modifier.size(9.dp))
        WText(text, style = Type.caption2, color = color)
    }
}

@Composable
fun ExperimentCard(experiment: Experiment, nights: List<SleepNight>, onDelete: () -> Unit) {
    val c = W.colors
    var confirm by remember { mutableStateOf(false) }
    val elapsed = WCalendar.current.let { cal -> ((cal.startOfDay(Date.now()).t - cal.startOfDay(experiment.start).t) / 86400).roundToInt() }
    val day = min(experiment.days, max(0, elapsed))
    val result = experiment.result(nights)
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WText(experiment.name, style = Type.subheadlineSemibold, modifier = Modifier.weight(1f))
                WText(if (day >= experiment.days) tr("Finished") else tr("Day %lld of %lld", day + 1, experiment.days), style = Type.captionSemibold, color = c.textSecondary)
            }
            Meter(day.toDouble() / experiment.days, CategoryGradient.ai)
            if (result != null) {
                val better = if (result.higherIsBetter) result.delta > 0 else result.delta < 0
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalAlignment = Alignment.Top) {
                    ClaimChip(ClaimKind.PATTERN)
                    WText(listOf(tr(experiment.metric.title) + ":", Fmt.amount(result.meanControl, result.unit), Fmt.arrow,
                        Fmt.amount(result.meanExposed, result.unit), tr(if (better) "(better)" else "(worse)")).joinToString(" "), style = Type.footnote)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                    StrengthDots(result.strength)
                    WText(tr("%lld nights during vs %lld before. Not proven.", result.exposedCount, result.controlCount), style = Type.caption, color = c.textSecondary)
                }
            } else {
                val metricName = if (L10n.isArabic) tr(experiment.metric.title)
                else if (experiment.metric == Experiment.Metric.HRV) "HRV" else experiment.metric.title.lowercase()
                WText(tr("Compares %@ during the experiment with the %lld days before. Needs 4+ nights on each side.", metricName, experiment.days),
                    style = Type.caption, color = c.textSecondary)
            }
            WText(tr("Remove"), style = Type.captionSemibold, color = c.alert,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { confirm = true }.padding(vertical = 4.dp))
        }
    }
    if (confirm) Confirm("Remove this experiment?", "", "Remove", onDismiss = { confirm = false }, onConfirm = onDelete)
}

private val presets = listOf(
    "No caffeine after 2 PM" to Experiment.Metric.HRV, "Dinner 3 hours before bed" to Experiment.Metric.DEEP,
    "In bed by 11 PM" to Experiment.Metric.SLEEP, "No screens in bed" to Experiment.Metric.SLEEP, "Evening walk" to Experiment.Metric.RESTING_HR,
)

@Composable
fun NewExperimentSheet(onDismiss: () -> Unit, onStart: (Experiment) -> Unit) = WSheet(onDismiss) {
    val c = W.colors
    val dismiss = LocalDismiss.current ?: onDismiss
    var name by remember { mutableStateOf(tr("No caffeine after 2 PM")) }
    var metric by remember { mutableStateOf(Experiment.Metric.HRV) }
    FormScreen("New experiment",
        leading = { GlassText(tr("Cancel"), bold = false) { dismiss() } },
        trailing = {
            GlassText(tr("Start"), enabled = name.isNotBlank()) {
                onStart(Experiment(name = name.trim(), metric = metric, start = WCalendar.current.startOfDay(Date.now())))
                dismiss()
            }
        }) {
        FormSection("Change") {
            FormRow { WTextField(name, { name = it }, "What you'll do", Modifier.weight(1f)) }
            for ((title, m) in presets) {
                RowDivider()
                FormRow(onClick = { name = tr(title); metric = m }) {
                    WText(tr(title), style = Type.body, modifier = Modifier.weight(1f))
                    if (name == tr(title) && metric == m) Icon(Sym("checkmark"), null, tint = c.brand, modifier = Modifier.size(20.dp))
                }
            }
        }
        FormSection(footer = "Starts today and runs 14 days. Keep everything else as usual so the comparison is fair.") {
            PickerRow("Watch", Experiment.Metric.entries, metric, { tr(it.title) }) { metric = it }
        }
    }
}
