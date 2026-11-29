package com.wateen.android.ui.lab

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.ble.BandHub
import com.wateen.android.ble.WhoopBle
import com.wateen.android.data.BandStore
import com.wateen.android.data.Insights
import com.wateen.android.data.Intake
import com.wateen.android.data.IntakeEntry
import com.wateen.android.data.IntakeKind
import com.wateen.android.data.S
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.GlassIcon
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.MetricSize
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.Screen
import com.wateen.android.ui.Segmented
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WDivider
import com.wateen.android.ui.WText
import com.wateen.android.ui.health.BandScreen
import com.wateen.android.ui.health.shareFiles
import com.wateen.core.analytics.Baseline
import com.wateen.core.analytics.SleepNight
import java.io.File
import java.math.BigDecimal
import java.math.MathContext
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// MARK: - Lab (LabView.swift)
//
// The raw data room. Trends, patterns with their evidence, and the data
// itself. No glow here on purpose.

private val segments = listOf("Trends", "Patterns", "Scores", "Data")

@Composable
fun LabScreen(initialSegment: Int = 0) {
    val ctx = LocalContext.current
    var segment by rememberSaveable { mutableIntStateOf(initialSegment) }
    val entries by Intake.entries.collectAsState()
    LaunchedEffect(Unit) { Insights.refresh() }
    Screen("Lab", trailing = {
        GlassIcon(Sym("square.and.arrow.up"), tr("Export your log as CSV")) { shareCSV(ctx, entries) }
    }) {
        WText(tr("Your raw data, trends and patterns"), style = Type.footnoteSemibold, color = W.colors.textSecondary,
            modifier = Modifier.padding(top = 0.dp))
        Segmented(segments.map { tr(it) }, segment) { segment = it }
        when (segment) {
            0 -> Trends()
            1 -> PatternsSection(entries)
            2 -> ScoreboardSection()
            else -> DataSection(entries)
        }
    }
}

// MARK: Trends

@Composable
private fun Trends() {
    val c = W.colors
    val nights = Insights.monthNights
    val hrvs = nights.mapNotNull { it.rmssd }
    val rhrs = nights.mapNotNull { it.restingHR }
    val recs = Insights.recoveryHistory.map { it.score }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            CardTitle("HRV, 30 days", Sym("waveform.path.ecg"), c.hrv)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                WText(hrvs.lastOrNull()?.roundToInt()?.toString()?.displayDigits() ?: "—", style = Type.metric(MetricSize.card),
                    color = if (hrvs.isEmpty()) c.textTertiary else c.textPrimary)
                WText(tr("ms"), style = Type.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 4.dp))
                Insights.baseline.lnRMSSD?.let { b ->
                    WText(tr("usual %lld–%lld", exp(b.mean - b.sd).toInt(), exp(b.mean + b.sd).toInt()), style = Type.caption, color = c.textSecondary,
                        modifier = Modifier.padding(bottom = 4.dp))
                }
            }
            if (hrvs.size >= 2) {
                HRVMonthChart(nights, Insights.baseline, Modifier.fillMaxWidth().height(140.dp))
                if (nights.any { it.isImported }) WText(tr("Grey dots are nights imported from Whoop."), style = Type.caption2, color = c.textTertiary)
            } else PendingNote("Your HRV line, baseline and normal range appear after the first nights with the band.")
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Card(Modifier.weight(1f)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardTitle("Resting HR", Sym("heart.fill"), c.heartRate)
                WText(rhrs.lastOrNull()?.roundToInt()?.toString()?.displayDigits() ?: "—", style = Type.metric(MetricSize.card),
                    color = if (rhrs.isEmpty()) c.textTertiary else c.textPrimary)
                WText(if (rhrs.size >= 2) tr("bpm · 30-day avg %lld", (rhrs.sum() / rhrs.size).roundToInt()) else tr("bpm"),
                    style = Type.caption, color = c.textSecondary)
            }
        }
        Card(Modifier.weight(1f)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardTitle("Recovery", Sym("circle.dashed"), c.recovery)
                WText(if (recs.isEmpty()) "—" else Fmt.percent(recs.sum().toDouble() / recs.size), style = Type.metric(MetricSize.card),
                    color = if (recs.isEmpty()) c.textTertiary else c.textPrimary)
                WText(if (recs.isEmpty()) tr("30-day average") else tr("30-day average, %lld days", recs.size), style = Type.caption, color = c.textSecondary)
            }
        }
    }
}

/** 30 nights of HRV over the usual range (Swift Charts: line, dots, y axis on the trailing edge). */
@Composable
fun HRVMonthChart(nights: List<SleepNight>, baseline: Baseline, modifier: Modifier) {
    val c = W.colors
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 10.sp, color = c.textSecondary)
    val points = nights.mapNotNull { n -> n.rmssd?.let { Triple(n.outOfBed.t, it, n.isImported) } }
    val desc = tr("HRV for the last 30 nights") + (points.lastOrNull()?.let { "، " + tr("Last night %@", Fmt.ms(it.second)) } ?: "")
    if (points.isEmpty()) return
    val band = baseline.lnRMSSD?.let { exp(it.mean - it.sd) to exp(it.mean + it.sd) }
    val lo0 = min(points.minOf { it.second }, band?.first ?: Double.MAX_VALUE)
    val hi0 = max(points.maxOf { it.second }, band?.second ?: 0.0)
    val ticks = niceTicks(min(0.0, lo0), hi0)
    val lo = ticks.first(); val hi = ticks.last()
    val t0 = points.first().first; val t1 = max(points.last().first, t0 + 86400)
    Canvas(modifier.semantics { contentDescription = desc }) {
        val axisW = 28.dp.toPx(); val bottom = 18.dp.toPx()
        val plotW = size.width - axisW; val plotH = size.height - bottom
        fun x(t: Double) = ((t - t0) / (t1 - t0) * plotW).toFloat()
        fun y(v: Double) = (plotH * (1 - (v - lo) / (hi - lo))).toFloat()
        val grid = c.textTertiary.copy(alpha = 0.25f)
        for (v in ticks) {
            drawLine(grid, Offset(0f, y(v)), Offset(plotW, y(v)), 1f)
            val m = measurer.measure(Fmt.decimal(v, 0), label)
            drawText(m, topLeft = Offset(plotW + 4.dp.toPx(), y(v) - m.size.height / 2f))
        }
        band?.let { (a, b) -> drawRect(c.hrv.copy(alpha = 0.12f), Offset(0f, y(b)), Size(plotW, y(a) - y(b))) }
        // Day labels every 7 days from the first night.
        var t = t0
        while (t <= t1) {
            drawLine(grid, Offset(x(t), 0f), Offset(x(t), plotH), 1f)
            val m = measurer.measure(Fmt.pattern((t * 1000).toLong(), "d MMM", "d MMM"), label)
            drawText(m, topLeft = Offset(min(x(t), plotW - m.size.width.toFloat()), plotH + 3.dp.toPx()))
            t += 7 * 86400
        }
        // Catmull-Rom line through the nights.
        val pts = points.map { Offset(x(it.first), y(it.second)) }
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 0 until pts.size - 1) {
                val p0 = pts[max(0, i - 1)]; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts[min(pts.size - 1, i + 2)]
                cubicTo(p1.x + (p2.x - p0.x) / 6, p1.y + (p2.y - p0.y) / 6, p2.x - (p3.x - p1.x) / 6, p2.y - (p3.y - p1.y) / 6, p2.x, p2.y)
            }
        }
        drawPath(path, c.hrv, style = Stroke(2.dp.toPx()))
        points.forEachIndexed { i, p -> drawCircle(if (p.third) c.textTertiary else c.hrv, 2.4.dp.toPx(), pts[i]) }
    }
}

/** Round axis values covering lo...hi, about 4 of them. */
fun niceTicks(lo: Double, hi: Double, count: Int = 4): List<Double> {
    val span = max(hi - lo, 1.0)
    val raw = span / count
    val mag = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * mag }.first { it >= raw }
    val a = floor(lo / step) * step; val b = ceil(hi / step) * step
    return generateSequence(a) { it + step }.takeWhile { it <= b + step / 2 }.toList()
}

// MARK: Data

@Composable
private fun DataSection(entries: List<IntakeEntry>) {
    val c = W.colors
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val band = BandHub.ble
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(com.wateen.android.ui.Radius.card)).background(c.surface).padding(horizontal = Spacing.m)) {
        DataRow("Export as CSV", tr("%lld entries", entries.size), "doc.text") { shareCSV(ctx, entries) }
        WDivider()
        val bytes = BandStore.totalBytes
        DataRow("Raw band data", if (bytes == 0L) tr("None yet") else Fmt.bytes(bytes), "chevron.forward") { nav.push("band") { BandScreen() } }
        WDivider()
        DataRow("Wateen vs Whoop", tr(if (BandStore.savedImport() == null) "Needs a Whoop export" else "Compare"), "chevron.forward") {
            nav.push("comparison") { ComparisonScreen() }
        }
        WDivider()
        DataRow("Algorithms", tr("Caffeine model v1 · %@ h half-life", Fmt.decimal(S.caffeineHalfLife)) + "\n" + tr("Sleep, recovery and strain v1 (open methods, estimates)"), null)
        WDivider()
        val bandText = if (!band.isPaired) tr("Whoop 5.0, not paired")
        else "Whoop 5.0" + (band.firmware?.let { tr(", firmware %@", it) } ?: "") + (if (band.phase == WhoopBle.Phase.Connected) tr(", connected") else "")
        DataRow("Band", bandText, null)
    }
    WText(tr("Everything stays on this iPhone unless you export it."), style = Type.caption, color = c.textTertiary)
}

@Composable
private fun DataRow(title: String, value: String, symbol: String?, onClick: (() -> Unit)? = null) {
    val c = W.colors
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        WText(tr(title), style = Type.subheadline, modifier = Modifier.weight(1f, fill = false))
        WText(tr(value), style = Type.footnote, color = c.textSecondary, align = TextAlign.End, modifier = Modifier.weight(1f))
        if (symbol != null) Icon(Sym(symbol), null, tint = c.textSecondary, modifier = Modifier.size(18.dp))
    }
}

// MARK: CSV

/** Your logs as CSV (CSVExport in LabView.swift). */
object CSVExport {
    fun csv(entries: List<IntakeEntry>): String {
        val iso = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX").withZone(Fmt.zone)
        fun esc(s: String) = "\"" + s.replace("\"", "\"\"") + "\""
        fun num(d: Double?) = d?.let { BigDecimal(it).round(MathContext(6)).stripTrailingZeros().toPlainString() } ?: ""
        val lines = mutableListOf("time,kind,label,amount,unit,protein_g,carbs_g,fat_g")
        for (e in entries.sortedBy { it.date }) {
            val unit = when (e.kind) { IntakeKind.CAFFEINE -> "mg"; IntakeKind.WATER -> "ml"; IntakeKind.MEAL -> "kcal" }
            lines += listOf(iso.format(Instant.ofEpochMilli(e.date)), e.kindRaw, esc(e.label), num(e.amount), unit, num(e.protein), num(e.carbs), num(e.fat)).joinToString(",")
        }
        return lines.joinToString("\n")
    }
}

fun shareText(ctx: Context, name: String, text: String) {
    val dir = File(ctx.cacheDir, "exports").apply { mkdirs() }
    val f = File(dir, name).apply { writeText(text) }
    shareFiles(ctx, listOf(f))
}

private fun shareCSV(ctx: Context, entries: List<IntakeEntry>) = shareText(ctx, "wateen-log.csv", CSVExport.csv(entries))

