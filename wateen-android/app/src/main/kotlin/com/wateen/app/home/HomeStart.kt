package com.wateen.app.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.wateen.app.design.*
import com.wateen.shared.health.InsightCard
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.math.abs
import kotlinx.coroutines.launch

private val aiColors = listOf(hex(0xFF5ED9), hex(0xC04BE0), hex(0x8A5CFF))
val aiBrush = Brush.linearGradient(aiColors)

/** Today's insights stacked, the next ones peeking out below (InsightStack in DailyInsights.swift). The check or a swipe removes the top one. */
@Composable
fun InsightStack(cards: List<InsightCard>, refreshing: Boolean, dismiss: (String) -> Unit, modifier: Modifier) {
    val top = cards.firstOrNull() ?: return
    val still = LocalStill.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val touch = LocalHapticFeedback.current
    val left = if (cards.size > 1) tr("%lld more insights after this one", cards.size - 1) else ""
    val remove = tr("Dismiss")
    Column(modifier.fillMaxWidth()) {
        key(top.id) {
            val dx = remember { Animatable(0f) }
            fun fly(way: Int) { scope.launch { if (!still) dx.animateTo(way * 520 * density, tween(200)); dismiss(top.id) } }
            Box(Modifier.graphicsLayer {
                translationX = dx.value; rotationZ = if (still) 0f else dx.value / density / 45; transformOrigin = TransformOrigin(0.5f, 1f)
                alpha = 1 - minOf(0.6f, abs(dx.value) / density / 500)
            }.draggable(rememberDraggableState { d -> scope.launch { dx.snapTo(dx.value + d) } }, Orientation.Horizontal, onDragStopped = { v ->
                val far = abs(dx.value) > 100 * density || abs(dx.value + v * 0.25f) > 260 * density
                if (far) fly(if (dx.value > 0) 1 else -1) else dx.animateTo(0f, spring(0.8f, 400f))
            }).semantics { customActions = listOf(CustomAccessibilityAction(remove) { fly(1); true }); if (left.isNotEmpty()) contentDescription = left }) {
                Insight(top, cards.size, refreshing) { touch.performHapticFeedback(HapticFeedbackType.Confirm); fly(1) }
            }
        }
        for (i in 1 until minOf(cards.size, 3))
            Spacer(Modifier.fillMaxWidth().padding(horizontal = 12.dp * i).height(7.dp).background(cardEdge.now.copy(alpha = if (i == 1) 0.75f else 0.45f), RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp)))
    }
}

private val cardEdge = Tone(0xFFFFFF, 0x2A2E31)

@Composable
private fun Insight(card: InsightCard, left: Int, refreshing: Boolean, done: () -> Unit) {
    fun words(w: Words, key: String) = if (card.arg.isEmpty()) w.tr(key) else w.tr(key, card.arg)
    val w = LocalWords.current
    Row(Modifier.fillMaxWidth().card(14.dp).padding(16.dp), Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f).padding(end = 12.dp), Arrangement.spacedBy(4.dp)) {
            W(words(w, card.title), 17.0, FontWeight.SemiBold)
            W(words(w, card.body), 15.0, color = Palette.body)
        }
        Column(Modifier.size(38.dp, 58.dp).tap(tr("Mark as read"), onClick = done).background(Palette.text.now.copy(alpha = 0.08f), RoundedCornerShape(8.dp)), Arrangement.spacedBy(6.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            if (refreshing) Box(Modifier.size(22.dp), Alignment.Center) {
                WateenMark(13.dp)
                val c = Palette.text.now
                Turning { Canvas(Modifier.size(22.dp)) { drawArc(c, -90f, 100f, false, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round)) } }
            } else Glyph(Icon.CHECK, 18.dp, Palette.text, 2.2.dp)
            W("$left", 13.0, FontWeight.SemiBold, lines = 1)
        }
    }
}

/** The first days' cards. */
@Composable
fun GetStarted(paired: Boolean, actions: HomeActions, modifier: Modifier) = Column(modifier, Arrangement.spacedBy(12.dp)) {
    SectionTitle(tr("Get Started"), Modifier) { Box(Modifier.size(36.dp).tap(tr("Hide Get Started"), onClick = actions.hideGetStarted), Alignment.Center) { Glyph(Icon.CLOSE, 15.dp, weight = 1.8.dp) } }
    if (!paired) StartCard("Pair your band", "Wear it day and night. Sleep, Recovery and Strain come from its heart rate.", "Pair band", true, actions.openBand)
    StartCard("Ready to get moving?", "Start an activity and see its Strain build from your heart rate.", "Start activity", paired) {}
    StartCard("Unlock new potential", "Bring in your Apple Health or WHOOP history so Wateen knows you sooner.", "Explore integrations", false) {}
}

@Composable
private fun StartCard(title: String, text: String, link: String, outlined: Boolean, open: () -> Unit) =
    Column(Modifier.fillMaxWidth().tap(onClick = open).card().then(if (outlined) Modifier.border(1.5.dp, aiBrush, RoundedCornerShape(12.dp)) else Modifier).padding(20.dp), Arrangement.spacedBy(8.dp)) {
        W(tr(title), 17.0, FontWeight.SemiBold)
        W(tr(text), 15.0, color = Palette.text2, lineSpacing = 2.0)
        Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) { Caps(tr(link), 12.0, Palette.ai); Glyph(Icon.ARROW, 14.dp, Palette.ai, 2.dp) }
    }

/** "Go to a day": a month at a time, back to the first day with anything saved. */
@Composable
fun DayCalendar(shown: Moment, first: Moment, today: Moment, pick: (Moment) -> Unit, close: () -> Unit) {
    BackHandler(onBack = close)
    val cal = remember { Cal() }
    val arabic = isArabic
    var month by remember { mutableStateOf(cal.addingDays(shown, 1 - dayNumber(shown).toInt())) }
    val lead = cal.weekday(month) - 1
    val next = cal.addingDays(month, 32).let { cal.addingDays(it, 1 - dayNumber(it).toInt()) }
    val count = cal.daysBetween(month, next)
    val still = LocalStill.current
    val up = remember { Animatable(if (still) 0f else 1f) }
    LaunchedEffect(Unit) { up.animateTo(0f, spring(0.9f, 400f)) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.3f)).clickable(null, null, onClick = close), Alignment.BottomCenter) {
        Column(Modifier.graphicsLayer { translationY = size.height * up.value }.fillMaxWidth().background(sheet.now, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)).clickable(null, null) {}.padding(horizontal = 16.dp).aboveNavigation().padding(bottom = 16.dp)) {
            Box(Modifier.fillMaxWidth().height(60.dp)) {
                Box(Modifier.align(Alignment.CenterStart).tap(onClick = close).padding(8.dp)) { W(tr("Close"), 16.0, FontWeight.Medium, Palette.brand) }
                W(tr("Go to a day"), 17.0, FontWeight.SemiBold, modifier = Modifier.align(Alignment.Center))
                if (!cal.sameDay(shown, today)) Box(Modifier.align(Alignment.CenterEnd).tap { pick(today) }.padding(8.dp)) { W(tr("Today"), 16.0, FontWeight.SemiBold, Palette.brand) }
            }
            Row(Modifier.fillMaxWidth().height(44.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                W(monthYear(month, arabic), 17.0, FontWeight.SemiBold, modifier = Modifier.weight(1f))
                for ((icon, label, to) in listOf(Triple(Icon.BACK, "Previous month", cal.addingDays(month, -1).let { cal.addingDays(it, 1 - dayNumber(it).toInt()) }), Triple(Icon.FORWARD, "Next month", next))) {
                    val on = if (icon == Icon.BACK) month > first else next <= today
                    Box(Modifier.size(44.dp).tap(tr(label), on) { month = to }, Alignment.Center) { Glyph(icon, 17.dp, if (on) Palette.brand else Palette.text3, 2.dp) }
                }
            }
            Row { for (d in 0..6) Box(Modifier.weight(1f).height(26.dp), Alignment.Center) { val day = cal.addingDays(month, d - lead); W(weekday(day, arabic, true).let { if (arabic) it else it.uppercase() }, if (arabic) 11.0 else 12.0, FontWeight.SemiBold, Palette.text3, lines = 1, shrinkTo = 0.7) } }
            for (week in 0..5) Row(Modifier.height(44.dp)) {
                for (d in 0..6) {
                    val n = week * 7 + d - lead
                    val day = cal.addingDays(month, n)
                    val on = n in 0 until count && day >= cal.startOfDay(first) && day <= today
                    val chosen = n in 0 until count && cal.sameDay(day, shown)
                    val name = dayTitle(day, arabic)
                    Box(Modifier.weight(1f).height(44.dp), Alignment.Center) {
                        if (n in 0 until count) Box(Modifier.size(42.dp).tap(name, on) { pick(day) }.background(if (chosen) Palette.brand.now.copy(alpha = 0.16f) else Color.Transparent, CircleShape), Alignment.Center) {
                            W("${n + 1}", 19.0, if (chosen) FontWeight.SemiBold else FontWeight.Normal, if (chosen || cal.sameDay(day, today)) Palette.brand else if (on) Palette.text else Palette.text3)
                        }
                    }
                }
            }
        }
    }
}
private val sheet = Tone(0xFFFFFF, 0x1E2225)
