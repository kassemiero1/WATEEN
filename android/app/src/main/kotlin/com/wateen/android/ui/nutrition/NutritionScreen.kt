package com.wateen.android.ui.nutrition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.data.Intake
import com.wateen.android.data.IntakeEntry
import com.wateen.android.data.IntakeKind
import com.wateen.android.data.S
import com.wateen.android.data.caffeineDoses
import com.wateen.android.data.displayName
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.DateTimeRow
import com.wateen.android.ui.Drops
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.GlassIcon
import com.wateen.android.ui.GlassText
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.CancelButton
import com.wateen.android.ui.LocalDismiss
import com.wateen.android.ui.MetricSize
import com.wateen.android.ui.NumberRow
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Radius
import com.wateen.android.ui.RingCenter
import com.wateen.android.ui.RingSummary
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.SectionHeader
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.StepperRow
import com.wateen.android.ui.Sym
import com.wateen.android.ui.TextRow
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WDivider
import com.wateen.android.ui.WSheet
import com.wateen.android.ui.WText
import com.wateen.android.ui.glassCapsule
import com.wateen.android.ui.numberText
import com.wateen.android.ui.parseNumber
import com.wateen.android.ui.today.rememberMinuteClock
import com.wateen.core.intake.CaffeineModel
import com.wateen.core.intake.CaffeinePreset
import java.time.Instant
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** Nutrition tab: calories ring and macros, quick actions, caffeine, water and the day's log (NutritionView.swift). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NutritionScreen() {
    val c = W.colors
    val haptic = LocalHapticFeedback.current
    val clock = rememberMinuteClock()
    val now = maxOf(clock, System.currentTimeMillis())
    val entries by Intake.entries.collectAsState()
    var showMeal by remember { mutableStateOf(false) }
    var showCaffeine by remember { mutableStateOf(false) }
    var caffeineMenu by remember { mutableStateOf(false) }
    var waterMenu by remember { mutableStateOf(false) }
    var rowMenu by remember { mutableStateOf<IntakeEntry?>(null) }
    fun logged() = haptic.performHapticFeedback(HapticFeedbackType.LongPress)

    val dayStart = Fmt.startOfDay(now)
    val today = entries.filter { it.date >= dayStart && it.date < dayStart + 86_400_000 }
    val meals = today.filter { it.kind == IntakeKind.MEAL }
    val kcal = meals.sumOf { it.amount }
    val protein = meals.sumOf { it.protein ?: 0.0 }
    val carbs = meals.sumOf { it.carbs ?: 0.0 }
    val fat = meals.sumOf { it.fat ?: 0.0 }
    val water = today.filter { it.kind == IntakeKind.WATER }.sumOf { it.amount }
    val kcalGoal = S.kcalGoal

    Screen("Nutrition", glow = GlowStyle.NUTRITION) {
        WText(Fmt.weekdayDayMonth(now), style = Type.footnoteSemibold, color = c.textSecondary)

        // No red "+0" at 2,300.4 of 2,300.
        val over = Math.round(kcal) > Math.round(kcalGoal)
        RingSummary(
            progress = kcal / maxOf(kcalGoal, 1.0), stops = if (over) CategoryGradient.heartRate else CategoryGradient.nutrition,
            headline = tr("%@ of %@ kcal", Fmt.number(kcal), Fmt.number(kcalGoal)),
            rows = listOf(
                "Protein" to tr("%lld / %lld g", protein.roundToLong(), S.proteinGoal.roundToLong()),
                "Carbs" to tr("%lld / %lld g", carbs.roundToLong(), S.carbsGoal.roundToLong()),
                "Fat" to tr("%lld / %lld g", fat.roundToLong(), S.fatGoal.roundToLong()),
            ),
        ) {
            // Over the goal shows the real overage, never 0.
            RingCenter((if (over) "+" else "") + Fmt.number(Math.round(abs(kcalGoal - kcal)).toDouble()), if (over) "kcal over" else "kcal left")
        }

        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(tr("Log a meal"), Modifier.weight(1f), leading = Sym("plus")) { showMeal = true }
            Box(Modifier.semantics { contentDescription = tr("Log 250 millilitres of water") }) {
                SecondaryButton(tr("250 ml"), leading = Sym("drop.fill")) { Intake.logWater(250.0); logged() }
            }
            if (S.featureCaffeine) Box {
                GlassIcon(Sym("cup.and.saucer.fill"), tr("Log caffeine")) { caffeineMenu = true }
                DropdownMenu(caffeineMenu, onDismissRequest = { caffeineMenu = false }, containerColor = c.raised) {
                    for (p in CaffeinePreset.all) DropdownMenuItem(
                        text = { WText(tr("%@, %lld mg", tr(p.name), p.milligrams.toLong()), style = Type.body) },
                        onClick = { caffeineMenu = false; Intake.logCaffeine(p.milligrams, p.name); logged() })
                    HorizontalDivider(color = c.separator)
                    DropdownMenuItem(text = { WText(tr("Custom amount or time…"), style = Type.body) }, onClick = { caffeineMenu = false; showCaffeine = true })
                }
            }
        }

        if (S.featureCaffeine) {
            SectionHeader("Caffeine")
            CaffeineCard(now, entries)
        }

        SectionHeader("Water")
        Box {
            Card(Modifier.combinedClickable(onClick = {}, onLongClick = { waterMenu = true })) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        val parts = Fmt.water(water).split(" ")
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            WText(parts.firstOrNull() ?: "0", style = Type.metric(MetricSize.card))
                            WText(tr("%@ of %@", parts.lastOrNull() ?: "", Fmt.water(S.waterGoal)), style = Type.caption, color = c.textSecondary,
                                modifier = Modifier.padding(bottom = 5.dp))
                        }
                        Drops(floor(water / maxOf(S.waterGoal, 1.0) * 10).toInt())
                    }
                    SecondaryButton(Fmt.ml(250.0), leading = Sym("plus")) { Intake.logWater(250.0); logged() }
                }
            }
            val last = today.lastOrNull { it.kind == IntakeKind.WATER }
            DropdownMenu(waterMenu && last != null, onDismissRequest = { waterMenu = false }, containerColor = c.raised) {
                if (last != null) DropdownMenuItem(text = { WText(tr("Undo last %lld ml", last.amount.toLong()), color = c.alert, style = Type.body) },
                    onClick = { waterMenu = false; Intake.delete(last) })
            }
        }

        SectionHeader("Meals")
        val log = today.filter { it.kind != IntakeKind.WATER }
        if (log.isEmpty()) {
            Card { PendingNote("Nothing logged today. Meals and caffeine you log show up here.") }
        } else {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(c.surface).padding(horizontal = Spacing.m, vertical = 4.dp)) {
                log.forEachIndexed { i, e ->
                    Box {
                        Box(Modifier.combinedClickable(onClick = {}, onLongClick = { rowMenu = e })) { MealRow(e) }
                        DropdownMenu(rowMenu == e, onDismissRequest = { rowMenu = null }, containerColor = c.raised) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Sym("trash"), null, tint = c.alert) },
                                text = { WText(tr("Delete"), color = c.alert, style = Type.body) },
                                onClick = { rowMenu = null; Intake.delete(e) })
                        }
                    }
                    if (i < log.lastIndex) WDivider()
                }
            }
            WText(tr("Touch and hold an entry to delete it."), style = Type.caption, color = c.textTertiary)
        }
    }

    if (showMeal) AddFoodSheet(onDismiss = { showMeal = false }) { name, k, p, cb, f, date -> Intake.logMeal(name, k, p, cb, f, date); logged() }
    if (showCaffeine) CustomCaffeineSheet(onDismiss = { showCaffeine = false }) { mg, date -> Intake.logCaffeine(mg, "Caffeine", date); logged() }
}

// MARK: Caffeine card

@Composable
fun CaffeineCard(now: Long, entries: List<IntakeEntry>) {
    val c = W.colors
    val halfLife = S.caffeineHalfLife
    val threshold = S.caffeineThreshold
    val model = CaffeineModel(halfLife)
    // A moving window: 6 hours back, 18 ahead, so "now" and the sleep-safe time are both on screen.
    val start = now - 6 * 3_600_000L
    val end = now + 18 * 3_600_000L
    val doses = entries.filter { it.kind == IntakeKind.CAFFEINE && it.date > now - model.lookbackMs && it.date <= now }.caffeineDoses()
    val loggedToday = doses.filter { Fmt.startOfDay(it.timeMs) == Fmt.startOfDay(now) }.sumOf { it.milligrams }
    val level = model.amount(now, doses)
    val curve = model.curve(start, end, 600_000, doses)
    val past = curve.filter { it.first <= now } + (now to level)
    val future = listOf(now to level) + curve.filter { it.first > now }
    val clearBy = model.timeBelow(threshold, now, doses)
    val top = maxOf(threshold * 2, level * 1.15, (curve.maxOfOrNull { it.second } ?: 0.0) * 1.1)
    val summary = summary(now, threshold, halfLife, clearBy, doses.isNotEmpty())

    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CardTitle("Caffeine in your body", Sym("cup.and.saucer.fill"), c.nutrition)
                    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        WText(level.roundToLong().toString(), style = Type.metric(MetricSize.card))
                        WText(tr("mg now"), style = Type.caption, color = c.textSecondary, modifier = Modifier.padding(bottom = 5.dp))
                    }
                    if (loggedToday > 0) WText(tr("%lld mg logged today", loggedToday.roundToLong()), style = Type.caption, color = c.textTertiary)
                }
                ClaimChip(ClaimKind.ESTIMATE)
            }
            val measurer = rememberTextMeasurer()
            val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
            val label = TextStyle(fontSize = 11.sp, color = c.textTertiary)
            val axis = TextStyle(fontSize = 11.sp, color = c.textSecondary)
            val nowStyle = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.textSecondary)
            val line = CategoryGradient.nutrition
            Canvas(Modifier.fillMaxWidth().padding(top = Spacing.m).height(120.dp + 18.dp).semantics { contentDescription = tr("Caffeine in your body") + ". " + summary }) {
                val plotH = 120.dp.toPx() - 18.dp.toPx()
                val top0 = 0f
                fun x(t: Long): Float { val f = (t - start).toFloat() / (end - start); return (if (rtl) 1 - f else f) * size.width }
                fun y(mg: Double): Float = top0 + plotH * (1 - (mg / top).toFloat())
                // Hour grid every 6 hours, labels skipping the edges.
                val z = Instant.ofEpochMilli(start).atZone(Fmt.zone)
                var g = z.withMinute(0).withSecond(0).withNano(0).withHour(z.hour / 6 * 6)
                while (g.toInstant().toEpochMilli() <= end) {
                    val t = g.toInstant().toEpochMilli()
                    if (t >= start) {
                        drawLine(c.textTertiary.copy(alpha = 0.15f), Offset(x(t), top0), Offset(x(t), top0 + plotH), 1f)
                        if (t > start + 5_400_000 && t < end - 7_200_000) {
                            val txt = Fmt.pattern(t, "h a", "h a").displayDigits()
                            val m = measurer.measure(txt, axis)
                            drawText(m, topLeft = Offset(x(t) - (if (rtl) m.size.width.toFloat() else 0f), top0 + plotH + 4.dp.toPx()))
                        }
                    }
                    g = g.plusHours(6)
                }
                // Sleep-safe rule with its label.
                val dash = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
                drawLine(c.textTertiary, Offset(0f, y(threshold)), Offset(size.width, y(threshold)), 1.dp.toPx(), pathEffect = dash)
                val safe = measurer.measure(tr("Sleep-safe %lld mg", threshold.toLong()).displayDigits(), label)
                drawText(safe, topLeft = Offset(if (rtl) 0f else size.width - safe.size.width, y(threshold) - safe.size.height - 2.dp.toPx()))
                // Past: area and gradient line.
                if (past.size >= 2) {
                    val area = Path().apply {
                        moveTo(x(past.first().first), y(0.0))
                        for ((t, v) in past) lineTo(x(t), y(v))
                        lineTo(x(past.last().first), y(0.0)); close()
                    }
                    drawPath(area, Brush.verticalGradient(listOf(line[1].copy(alpha = if (c.dark) 0.32f else 0.22f), line[1].copy(alpha = 0f)), top0, top0 + plotH))
                    val p = Path().apply { past.forEachIndexed { i, (t, v) -> if (i == 0) moveTo(x(t), y(v)) else lineTo(x(t), y(v)) } }
                    drawPath(p, Brush.horizontalGradient(line), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
                }
                // Projection: dashed.
                val f = Path().apply { future.forEachIndexed { i, (t, v) -> if (i == 0) moveTo(x(t), y(v)) else lineTo(x(t), y(v)) } }
                drawPath(f, c.textTertiary, style = Stroke(1.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
                // Now rule, label and point.
                drawLine(c.textTertiary.copy(alpha = 0.5f), Offset(x(now), top0), Offset(x(now), top0 + plotH), 1.dp.toPx())
                val nl = measurer.measure(tr("Now"), nowStyle)
                drawText(nl, topLeft = Offset(x(now) - nl.size.width / 2f, top0 - nl.size.height - 2.dp.toPx()))
                drawCircle(line[2], 4.7.dp.toPx(), Offset(x(now), y(level)))
                if (clearBy != null && clearBy > now && clearBy < end) drawCircle(c.textTertiary, 3.dp.toPx(), Offset(x(clearBy), y(threshold)))
            }
            WText(summary, style = Type.footnote, color = c.textSecondary)
        }
    }
}

private fun summary(now: Long, threshold: Double, halfLife: Double, clearBy: Long?, hasDoses: Boolean): String {
    val t = threshold.toLong()
    if (!hasDoses) return tr("No caffeine logged in the last day. The dashed line is the %lld mg sleep-safe level.", t)
    if (clearBy == now) return tr("Below %lld mg, the dashed line. You're clear for sleep.", t)
    if (clearBy == null || Fmt.daysAfter(clearBy, now) >= 2) return tr("Stays above %lld mg for more than a day.", t)
    if (Fmt.daysAfter(clearBy, now) == 0L)
        return tr("Halves about every %@. Drops below %lld mg, okay for sleep, around %@.", Fmt.durationHours(halfLife), t, Fmt.time(clearBy))
    return tr("Halves about every %@. Drops below %lld mg, okay for sleep, around %@ tomorrow.", Fmt.durationHours(halfLife), t, Fmt.time(clearBy))
}

// MARK: Pieces

@Composable
private fun MealRow(e: IntakeEntry) {
    val c = W.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        WText(Fmt.time(e.date), style = Type.footnote.copy(fontFeatureSettings = "tnum"), color = c.textSecondary, modifier = Modifier.width(64.dp), maxLines = 1)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(e.displayName, style = Type.subheadlineSemibold)
            WText(mealDetail(e), style = Type.caption, color = c.textSecondary)
        }
        if (e.kind == IntakeKind.MEAL) WText(Fmt.kcal(e.amount), style = Type.subheadlineSemibold.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
    }
}

private fun mealDetail(e: IntakeEntry): String = when (e.kind) {
    IntakeKind.CAFFEINE -> tr("%lld mg caffeine", e.amount.toLong())
    IntakeKind.WATER -> tr("%lld ml water", e.amount.toLong())
    IntakeKind.MEAL -> listOfNotNull(e.protein?.let { tr("%lld g protein", it.toLong()) }, e.carbs?.let { tr("%lld g carbs", it.toLong()) },
        e.fat?.let { tr("%lld g fat", it.toLong()) }).let { if (it.isEmpty()) tr("kcal") else it.joinToString(" · ") }
}

/** Checks typed meal numbers: no negatives and no runaway values (MealValues). */
object MealValues {
    const val maxKcal = 20_000.0
    const val maxGrams = 2_000.0
    fun valid(kcal: Double, vararg macros: Double?): Boolean {
        if (!kcal.isFinite() || kcal < 0 || kcal > maxKcal) return false
        return macros.all { m -> m == null || (m.isFinite() && m >= 0 && m <= maxGrams) }
    }
    val hint: String get() = tr("Calories go up to 20,000 and each macro up to 2,000 g, with no negatives.")
}

/** Manual meal entry (MealSheet). */
@Composable
fun MealSheet(onDismiss: () -> Unit, onSave: (String, Double, Double?, Double?, Double?, Long) -> Unit) = WSheet(onDismiss) {
    var name by remember { mutableStateOf("") }
    var kcal by remember { mutableStateOf("") }
    var protein by remember { mutableStateOf("") }
    var carbs by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(System.currentTimeMillis()) }
    val k = parseNumber(kcal)
    val ok = (k ?: 0.0) > 0 && MealValues.valid(k ?: 0.0, parseNumber(protein), parseNumber(carbs), parseNumber(fat))
    FormScreen("Log a meal", leading = { CancelButton(onDismiss) }, trailing = {
        GlassText(tr("Log"), enabled = ok) {
            onSave(name.trim().ifEmpty { "Meal" }, k ?: 0.0, parseNumber(protein), parseNumber(carbs), parseNumber(fat), date); onDismiss()
        }
    }) {
        FormSection {
            TextRow(name, { name = it }, "What did you eat?")
            RowDivider()
            NumberRow("Calories", kcal, { kcal = it }, "kcal")
        }
        FormSection(header = "Macros (optional)",
            footer = if (k != null && !MealValues.valid(k, parseNumber(protein), parseNumber(carbs), parseNumber(fat))) MealValues.hint else null) {
            NumberRow("Protein", protein, { protein = it }, "g"); RowDivider()
            NumberRow("Carbs", carbs, { carbs = it }, "g"); RowDivider()
            NumberRow("Fat", fat, { fat = it }, "g")
        }
        FormSection { DateTimeRow("Time", date, { date = it }, max = System.currentTimeMillis() + 60_000) }
    }
}

/** Custom caffeine amount and time (CustomCaffeineSheet). */
@Composable
fun CustomCaffeineSheet(onDismiss: () -> Unit, onSave: (Double, Long) -> Unit) = WSheet(onDismiss) {
    var mg by remember { mutableStateOf(80.0) }
    var date by remember { mutableStateOf(System.currentTimeMillis()) }
    FormScreen("Log caffeine", leading = { CancelButton(onDismiss) }, trailing = { GlassText(tr("Log")) { onSave(mg, date); onDismiss() } }) {
        FormSection {
            StepperRow(tr("Amount"), Fmt.mg(mg), minusEnabled = mg > 5, plusEnabled = mg < 500, onMinus = { mg = maxOf(5.0, mg - 5) }, onPlus = { mg = minOf(500.0, mg + 5) })
            RowDivider()
            DateTimeRow("Time", date, { date = it }, max = System.currentTimeMillis() + 60_000)
        }
    }
}
