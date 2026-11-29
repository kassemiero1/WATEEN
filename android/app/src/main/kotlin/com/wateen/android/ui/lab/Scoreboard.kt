package com.wateen.android.ui.lab

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.data.AIStore
import com.wateen.android.data.BakeoffStore
import com.wateen.android.data.Insights
import com.wateen.android.data.aiErrorText
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.MethodNames
import com.wateen.android.l10n.latinDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.ContentRow
import com.wateen.android.ui.DateTimeRow
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.GlassText
import com.wateen.android.ui.LocalDismiss
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.PickerRow
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.Segmented
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.TimeCapsule
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WText
import com.wateen.android.ui.WateenColors
import com.wateen.android.ui.health.Confirm
import com.wateen.android.ui.nutrition.decodePhoto
import com.wateen.android.ui.nutrition.jpeg
import com.wateen.core.ai.AIMessage
import com.wateen.core.analytics.SleepStage
import com.wateen.core.bakeoff.BakeoffMetric
import com.wateen.core.bakeoff.MetricBoard
import com.wateen.core.bakeoff.ReferenceStages
import com.wateen.core.bakeoff.ScoresExport
import com.wateen.core.bakeoff.StageSegment
import com.wateen.core.bakeoff.VersionScore
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// MARK: - Lab > Scores (ScoreboardView.swift)
//
// Every metric, every method version, against Whoop.

@Composable
fun ScoreboardSection() {
    val c = W.colors
    val ctx = LocalContext.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var boards by remember { mutableStateOf<List<MetricBoard>>(emptyList()) }
    var running by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var group by remember { mutableIntStateOf(0) }
    var lastRun by remember { mutableStateOf<Date?>(null) }

    fun run() {
        if (running) return
        running = true
        scope.launch {
            boards = withContext(Dispatchers.Default) { BakeoffStore.run() }
            running = false; lastRun = Date.now(); Insights.refresh()
        }
    }
    LaunchedEffect(Unit) { if (boards.isEmpty()) run() }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        WText(tr("Each metric is worked out many ways (Wateen's own, NOOP's, OpenStrap's, published methods and their variations) on the same recorded nights, then checked against Whoop's numbers from your exports. After %lld nights with both, the closest one is used.", MetricBoard.autoPickNights),
            style = Type.footnote, color = c.textSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SecondaryButton(tr("Whoop sleep screenshot"), Modifier.weight(1f), leading = Sym("photo.badge.plus")) { importing = true }
            SecondaryButton(tr(if (running) "Scoring…" else "Score again"), Modifier.weight(1f), enabled = !running) { run() }
        }
        if (boards.isNotEmpty()) {
            SecondaryButton(tr("Share results"), Modifier.fillMaxWidth(), leading = Sym("square.and.arrow.up")) {
                val inUse = boards.mapNotNull { b -> b.inUse(BakeoffStore.manual(b.metric))?.id?.let { b.metric to it } }.toMap()
                shareText(ctx, "wateen-scores.csv", ScoresExport.csv(boards, inUse))
            }
            LockRow { run() }
        }
        Segmented(BakeoffMetric.Group.entries.map { tr(it.title) }, group) { group = it }
        for (b in boards.filter { it.metric.group == BakeoffMetric.Group.entries[group] }) {
            BoardCard(b) { nav.push("board-" + b.metric.raw) { MetricBoardScreen(b) { run() } } }
        }
        if (boards.isEmpty() && !running) PendingNote("Nothing to score yet. It fills in once the band has recorded nights and you've imported a Whoop export (Settings > Import from Whoop).")
        lastRun?.let {
            WText(tr("Scored %@. Whoop's numbers come from its data export, Apple Health and your screenshots.", Fmt.time(it)), style = Type.caption, color = c.textTertiary)
        }
    }
    if (importing) ScreenshotImportSheet { importing = false; run() }
}

/** Each metric wears its category colour, as on the approved Lab screen. */
fun BakeoffMetric.tint(c: WateenColors): Color = when (this) {
    BakeoffMetric.RECOVERY, BakeoffMetric.RESPIRATORY_RATE, BakeoffMetric.SPO2 -> c.recovery
    BakeoffMetric.HRV -> c.hrv
    BakeoffMetric.RESTING_HR, BakeoffMetric.SKIN_TEMP, BakeoffMetric.DAY_AVG_HR, BakeoffMetric.DAY_MAX_HR,
    BakeoffMetric.WORKOUT_AVG_HR, BakeoffMetric.WORKOUT_MAX_HR, BakeoffMetric.WORKOUT_ZONES -> c.heartRate
    BakeoffMetric.STRAIN, BakeoffMetric.CALORIES, BakeoffMetric.WORKOUT_FOUND, BakeoffMetric.WORKOUT_STRAIN, BakeoffMetric.WORKOUT_CALORIES -> c.activity
    else -> c.sleep
}

val BakeoffMetric.symbol: String get() = when (this) {
    BakeoffMetric.RECOVERY -> "bolt.heart.fill"
    BakeoffMetric.HRV -> "waveform.path.ecg"
    BakeoffMetric.RESTING_HR, BakeoffMetric.DAY_AVG_HR, BakeoffMetric.DAY_MAX_HR, BakeoffMetric.WORKOUT_AVG_HR, BakeoffMetric.WORKOUT_MAX_HR -> "heart.fill"
    BakeoffMetric.RESPIRATORY_RATE -> "lungs.fill"
    BakeoffMetric.SKIN_TEMP -> "thermometer.medium"
    BakeoffMetric.SPO2 -> "drop.fill"
    BakeoffMetric.STAGES -> "chart.bar.xaxis"
    BakeoffMetric.SLEEP_NEED, BakeoffMetric.SLEEP_DEBT, BakeoffMetric.SLEEP_PERFORMANCE -> "bed.double.fill"
    BakeoffMetric.STRAIN -> "bolt.fill"
    BakeoffMetric.CALORIES, BakeoffMetric.WORKOUT_CALORIES -> "flame.fill"
    BakeoffMetric.WORKOUT_ZONES -> "chart.bar.fill"
    BakeoffMetric.WORKOUT_FOUND, BakeoffMetric.WORKOUT_STRAIN -> "figure.run"
    else -> "moon.fill"
}

object BoardFormat {
    fun value(v: Double, m: BakeoffMetric): String = when (m) {
        BakeoffMetric.SKIN_TEMP, BakeoffMetric.RESPIRATORY_RATE, BakeoffMetric.STRAIN, BakeoffMetric.WORKOUT_STRAIN -> Fmt.decimal(v, 1)
        else -> Fmt.decimal(v, 0)
    }

    fun miss(s: VersionScore, m: BakeoffMetric): String {
        val miss = s.miss ?: return tr("no pairs yet")
        if (m == BakeoffMetric.STAGES) {
            var t = tr("%@%% agree", "%.0f".format(java.util.Locale.US, 100 - miss))
            s.kappa?.let { t += " · κ " + Fmt.decimal(it, 2) }
            return t
        }
        if (m == BakeoffMetric.WORKOUT_ZONES) return tr("%@ min apart", "%.0f".format(java.util.Locale.US, miss))
        if (m == BakeoffMetric.WORKOUT_FOUND) return tr("%@%% missed", "%.0f".format(java.util.Locale.US, miss))
        var t = plain(miss, m)
        s.bias?.let { b -> if (abs(b) >= 0.05) t += " " + tr(if (b > 0) "(reads high)" else "(reads low)") }
        return t
    }

    /** A miss alone, no bias note. */
    fun plain(miss: Double, m: BakeoffMetric): String {
        if (m == BakeoffMetric.STAGES) return tr("%@%% agree", "%.0f".format(java.util.Locale.US, 100 - miss))
        if (m == BakeoffMetric.WORKOUT_ZONES) return tr("%@ min apart", "%.0f".format(java.util.Locale.US, miss))
        if (m == BakeoffMetric.WORKOUT_FOUND) return tr("%@%% missed", "%.0f".format(java.util.Locale.US, miss))
        val unit = if (m.unit.isEmpty()) "" else " " + tr(m.unit)
        return "±" + value(miss, m) + unit
    }

    /** The honest check on nights that choosing never saw. */
    fun test(s: VersionScore, m: BakeoffMetric): String? {
        val t = s.testMiss ?: return null
        if (s.testPairs <= 0) return null
        return tr("Held-out %lld nights: %@", s.testPairs, plain(t, m))
    }
}

@Composable
private fun BoardCard(board: MetricBoard, onOpen: () -> Unit) {
    val c = W.colors
    val manual = BakeoffStore.manual(board.metric)
    val inUse = board.inUse(manual)
    val tint = board.metric.tint(c)
    Card(onClick = onOpen) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                CardTitle(board.metric.title, Sym(board.metric.symbol), tint, Modifier.weight(1f))
                WText(tr("%lld with Whoop", board.whoopNights), style = Type.caption, color = c.textSecondary)
                Icon(Sym("chevron.forward"), null, tint = c.textTertiary, modifier = Modifier.size(14.dp))
            }
            if (board.versions.isEmpty()) WText(tr("Wateen doesn't measure this yet; Whoop's numbers are kept for later."), style = Type.caption, color = c.textSecondary)
            for (v in board.top(3, manual)) {
                val on = v.info.id == inUse?.id
                Row(Modifier.semantics(mergeDescendants = true) { contentDescription = versionA11y(v.info.name, on, BoardFormat.miss(v, board.metric), v.pairs) },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Sym(if (on) "checkmark.circle.fill" else "circle"), null, tint = if (on) tint else c.textTertiary, modifier = Modifier.size(13.dp))
                    WText(MethodNames.display(v.info.name), style = Type.captionSemibold, modifier = Modifier.weight(1f))
                    WText(BoardFormat.miss(v, board.metric), style = Type.caption.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                }
            }
            board.versions.firstOrNull { it.info.id == inUse?.id }?.let { v ->
                BoardFormat.test(v, board.metric)?.let { WText(it, style = Type.caption2, color = c.textSecondary) }
            }
            if (board.versions.size > 3) WText(tr("%lld versions tested", board.versions.size), style = Type.caption2, color = c.textTertiary)
        }
    }
}

@Composable
fun MetricBoardScreen(board: MetricBoard, onChange: () -> Unit = {}) {
    val c = W.colors
    var manual by remember { mutableStateOf(BakeoffStore.manual(board.metric)) }
    val shown = board.top(3, manual)
    FormScreen(board.metric.title) {
        if (board.versions.isNotEmpty()) {
            val footer = (board.winner?.let { tr("Closest after %lld nights: %@.", it.allPairs, MethodNames.display(it.info.name)) }
                ?: tr("Automatic keeps Wateen's own until one version has %lld nights to compare.", MetricBoard.autoPickNights)) +
                " " + tr("Every 4th night is held out to check the pick, and when versions are within noise the simplest one wins.")
            FormSection(footer = footer) {
                val options = listOf("auto") + board.ranked.map { it.info.id }
                PickerRow("Use", options, manual ?: "auto", { id ->
                    if (id == "auto") tr("Automatic (closest to Whoop)")
                    else board.ranked.first { it.info.id == id }.info.let { MethodNames.versioned(it.name, it.version) }
                }) { v ->
                    manual = if (v == "auto") null else v
                    BakeoffStore.setManual(manual, board.metric)
                    onChange()
                }
            }
        }
        FormSection(tr("Versions, closest first (%lld)", board.versions.size)) {
            board.ranked.forEachIndexed { i, v ->
                if (i > 0) RowDivider()
                ContentRow {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row {
                            WText(MethodNames.versioned(v.info.name, v.info.version), style = Type.subheadlineSemibold, modifier = Modifier.weight(1f))
                            WText(BoardFormat.miss(v, board.metric), style = Type.caption.copy(fontFeatureSettings = "tnum"))
                        }
                        WText(tr(v.info.note), style = Type.caption, color = c.textSecondary)
                        WText(tr(if (v.pairs == 1) "%lld night compared" else "%lld nights compared", v.pairs), style = Type.caption2, color = c.textTertiary)
                        BoardFormat.test(v, board.metric)?.let { WText(it, style = Type.caption2.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = c.textSecondary) }
                    }
                }
            }
        }
        if (board.nights.count { it.reference != null } >= 2 && board.metric != BakeoffMetric.WORKOUT_ZONES && board.metric != BakeoffMetric.WORKOUT_FOUND) {
            FormSection("Against Whoop") { ContentRow { AgainstWhoopChart(board, shown, Modifier.fillMaxWidth().height(200.dp)) } }
        }
        FormSection(tr(if (board.metric.group == BakeoffMetric.Group.WORKOUTS) "Workout by workout" else "Night by night")) {
            board.nights.forEachIndexed { i, n ->
                if (i > 0) RowDivider()
                ContentRow {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row {
                            WText((n.label?.let { "$it, " } ?: "") + Fmt.weekdayDayMonth(n.day.millis), style = Type.captionSemibold, modifier = Modifier.weight(1f))
                            if (board.metric != BakeoffMetric.WORKOUT_ZONES && board.metric != BakeoffMetric.WORKOUT_FOUND && board.metric != BakeoffMetric.STAGES) {
                                WText("Whoop " + (n.reference?.let { BoardFormat.value(it, board.metric) } ?: "—"), style = Type.captionSemibold, color = c.textSecondary)
                            }
                        }
                        for (v in shown) n.values[v.info.id]?.let { x ->
                            Row {
                                WText(MethodNames.display(v.info.name), style = Type.caption, color = c.textSecondary, modifier = Modifier.weight(1f))
                                WText(BoardFormat.value(x, board.metric), style = Type.caption.copy(fontFeatureSettings = "tnum"))
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Whoop's line (thick) and the closest few versions, legend below (Swift Charts). */
@Composable
private fun AgainstWhoopChart(board: MetricBoard, shown: List<VersionScore>, modifier: Modifier) {
    val c = W.colors
    val measurer = rememberTextMeasurer()
    val label = TextStyle(fontSize = 10.sp, color = c.textSecondary)
    val rows = board.nights.filter { it.reference != null }.sortedBy { it.day.t }
    val colors = listOf(c.textPrimary) + shown.indices.map { listOf(board.metric.tint(c), c.ai, c.caution, c.textTertiary)[it % 4] }
    val names = listOf("Whoop") + shown.map { MethodNames.display(it.info.name) }
    val all = rows.mapNotNull { it.reference } + rows.flatMap { r -> shown.mapNotNull { r.values[it.info.id] } }
    if (all.isEmpty()) return
    val ticks = niceTicks(min(0.0, all.min()), all.max())
    val lo = ticks.first(); val hi = ticks.last()
    val t0 = rows.first().day.t; val t1 = max(rows.last().day.t, t0 + 86400)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val axisW = 30.dp.toPx(); val bottom = 16.dp.toPx()
            val plotW = size.width - axisW; val plotH = size.height - bottom
            fun x(t: Double) = ((t - t0) / (t1 - t0) * plotW).toFloat()
            fun y(v: Double) = (plotH * (1 - (v - lo) / (hi - lo))).toFloat()
            val grid = c.textTertiary.copy(alpha = 0.25f)
            for (v in ticks) {
                drawLine(grid, Offset(0f, y(v)), Offset(plotW, y(v)), 1f)
                val m = measurer.measure(BoardFormat.value(v, board.metric), label)
                drawText(m, topLeft = Offset(plotW + 4.dp.toPx(), y(v) - m.size.height / 2f))
            }
            listOf(rows.first().day.t, (t0 + t1) / 2, t1).forEach { t ->
                val m = measurer.measure(Fmt.pattern((t * 1000).toLong(), "d MMM"), label)
                drawText(m, topLeft = Offset((x(t) - m.size.width / 2f).coerceIn(0f, plotW - m.size.width), plotH + 2.dp.toPx()))
            }
            fun line(points: List<Offset>, color: Color, w: Float) {
                for (i in 0 until points.size - 1) drawLine(color, points[i], points[i + 1], w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            }
            line(rows.map { Offset(x(it.day.t), y(it.reference!!)) }, colors[0], 3.dp.toPx())
            shown.forEachIndexed { i, v ->
                line(rows.mapNotNull { r -> r.values[v.info.id]?.let { Offset(x(r.day.t), y(it)) } }, colors[i + 1], 2.dp.toPx())
            }
        }
        @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            names.forEachIndexed { i, n ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Canvas(Modifier.size(8.dp)) { drawCircle(colors[i]) }
                    WText(n, style = Type.caption2, color = c.textSecondary)
                }
            }
        }
    }
}

/** Lock-in: freezes the picks at the end of the Whoop month. */
@Composable
private fun LockRow(onChange: () -> Unit) {
    val c = W.colors
    var lockedOn by remember { mutableStateOf(BakeoffStore.lockedOn) }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            CardTitle(if (lockedOn == null) "Picks update automatically" else "Picks locked in", Sym(if (lockedOn == null) "lock.open" else "lock.fill"), c.ai)
            WText(lockedOn?.let { tr("Locked on %@. With no new Whoop numbers to check against, the versions in use stay as they were. Your own picks still apply.", Fmt.date(it)) }
                ?: tr("They lock in by themselves 3 days after your Whoop membership ends, so they don't drift once there's nothing to check against."),
                style = Type.caption, color = c.textSecondary)
            SecondaryButton(tr(if (lockedOn == null) "Lock in now" else "Unlock")) {
                if (lockedOn == null) BakeoffStore.lock(BakeoffStore.choice) else BakeoffStore.unlock()
                lockedOn = BakeoffStore.lockedOn
                onChange()
            }
        }
    }
}

/** VoiceOver label for one version row. */
private fun versionA11y(name: String, inUse: Boolean, miss: String, pairs: Int): String {
    val parts = mutableListOf(MethodNames.display(name))
    if (inUse) parts += tr("in use")
    parts += miss
    parts += tr("%lld nights", pairs)
    return parts.joinToString("، ")
}

// MARK: - Whoop sleep screenshot (ScreenshotImportView)
//
// Reads Whoop's sleep stage chart from a screenshot with the person's own AI,
// then lets them check and correct every segment before saving.

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScreenshotImportSheet(onDismiss: () -> Unit) = WSheet(onDismiss) {
    val c = W.colors
    val ctx = LocalContext.current
    val dismiss = LocalDismiss.current ?: onDismiss
    val scope = rememberCoroutineScope()
    val cal = WCalendar.current
    var wakeDay by remember { mutableStateOf(cal.startOfDay(Date.now())) }
    var image by remember { mutableStateOf<Bitmap?>(null) }
    val segments = remember { mutableStateListOf<StageSegment>() }
    var working by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var removeAt by remember { mutableStateOf<Int?>(null) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        image = runCatching { decodePhoto(ctx, uri) }.getOrNull(); segments.clear()
    }
    val client = AIStore.client

    /** Time pickers edit only the clock time: keep each end after its start. */
    fun fixed(): List<StageSegment> = segments.map { s ->
        var end = s.end
        while (end <= s.start) end = end.addingTimeInterval(86400.0)
        while (end.timeIntervalSince(s.start) > 86400) end = end.addingTimeInterval(-86400.0)
        s.copy(end = end)
    }

    fun read() {
        val cl = client ?: return
        val img = image ?: return
        working = true; error = null
        scope.launch {
            try {
                val reply = AIStore.complete(cl, ReferenceStages.instructions,
                    listOf(AIMessage(AIMessage.Role.USER, "Read the sleep stages from this chart.", withContext(Dispatchers.Default) { jpeg(img) })), 4000, "medium")
                val r = ReferenceStages.parse(reply.latinDigits(), wakeDay)
                if (r == null) error = tr("The AI couldn't read a stage chart from that image. Try a clearer screenshot with the time axis.")
                else { segments.clear(); segments.addAll(r.segments) }
            } catch (e: Throwable) { error = aiErrorText(e) }
            working = false
        }
    }

    FormScreen("Whoop sleep screenshot",
        leading = { GlassText(tr("Cancel"), bold = false) { dismiss() } },
        trailing = {
            GlassText(tr("Save"), enabled = segments.isNotEmpty()) {
                BakeoffStore.save(ReferenceStages(wakeDay, fixed(), "screenshot", checked = true))
                dismiss()
            }
        }) {
        FormSection(footer = if (client == null) "Connect your AI in Settings first. The image goes only to your own AI provider."
        else "In the Whoop app, open last night's sleep and screenshot the stage chart with its time axis. The image goes only to your own AI provider.") {
            DateTimeRow("Night ending", wakeDay.millis, { ms ->
                val new = cal.startOfDay(Date(ms / 1000.0))
                // Keep already-read segments on the night now chosen.
                val d = ((new.t - wakeDay.t) / 86400).let { Math.round(it).toInt() }
                if (d != 0) for (i in segments.indices) {
                    val s = segments[i]
                    segments[i] = StageSegment(s.stage, s.start.addingTimeInterval(d * 86400.0), s.end.addingTimeInterval(d * 86400.0))
                }
                wakeDay = new
            }, max = System.currentTimeMillis(), withTime = false)
            RowDivider()
            FormRow(onClick = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Icon(Sym("photo"), null, tint = c.brand, modifier = Modifier.size(20.dp))
                WText(tr(if (image == null) "Choose the screenshot" else "Choose another"), style = Type.body, color = c.brand)
            }
            image?.let {
                RowDivider()
                ContentRow {
                    Image(it.asImageBitmap(), tr("The chosen screenshot"), Modifier.fillMaxWidth().heightIn(max = 220.dp), contentScale = ContentScale.Fit)
                }
            }
            RowDivider()
            val canRead = image != null && !working && client != null
            FormRow(onClick = if (canRead) ({ read() }) else null) {
                WText(tr(if (working) "Reading the chart…" else "Read the stages with AI"), style = Type.body, color = if (canRead) c.brand else c.textTertiary)
            }
        }
        error?.let { e ->
            FormSection {
                FormRow {
                    Icon(Sym("exclamationmark.triangle.fill"), null, tint = c.alert, modifier = Modifier.size(18.dp))
                    WText(e, style = Type.body, color = c.alert)
                }
            }
        }
        if (segments.isNotEmpty()) {
            val r = ReferenceStages(wakeDay, fixed(), "screenshot")
            val summary = tr("Asleep %@: light %@, deep %@, REM %@. Awake %@.", Fmt.duration(r.asleepMinutes), Fmt.duration(r.minutes(SleepStage.LIGHT)),
                Fmt.duration(r.minutes(SleepStage.DEEP)), Fmt.duration(r.minutes(SleepStage.REM)), Fmt.duration(r.minutes(SleepStage.AWAKE)))
            FormSection("Check against the screenshot", footer = summary) {
                segments.forEachIndexed { i, s ->
                    if (i > 0) RowDivider()
                    Column(Modifier.combinedClickable(onLongClick = { removeAt = i }) {}) {
                        PickerRow("Stage", SleepStage.entries, s.stage, { tr(it.title) }) { segments[i] = StageSegment(it, s.start, s.end) }
                        FormRow {
                            TimeCapsule("From", minutesOf(s.start)) { m -> segments[i] = StageSegment(s.stage, withMinutes(s.start, m), s.end) }
                            WText(tr("to"), style = Type.body)
                            TimeCapsule("To", minutesOf(s.end)) { m -> segments[i] = StageSegment(s.stage, s.start, withMinutes(s.end, m)) }
                            Box(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    removeAt?.let { i ->
        Confirm("Remove this segment?", "", "Remove", onDismiss = { removeAt = null }) { if (i < segments.size) segments.removeAt(i) }
    }
}

private fun minutesOf(d: Date): Int = LocalDateTime.ofInstant(Instant.ofEpochMilli(d.millis), ZoneId.systemDefault()).let { it.hour * 60 + it.minute }

private fun withMinutes(d: Date, minutes: Int): Date {
    val z = ZoneId.systemDefault()
    val ldt = LocalDateTime.ofInstant(Instant.ofEpochMilli(d.millis), z).withHour(minutes / 60).withMinute(minutes % 60).withSecond(0)
    return Date(ldt.atZone(z).toEpochSecond().toDouble())
}
