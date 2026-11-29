package com.wateen.android.ui.health

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.wateen.android.alarm.PhoneAlarm
import com.wateen.android.data.Intake
import com.wateen.android.data.IntakeKind
import com.wateen.android.data.SleepPlanner
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AtmosphereGlow
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// MARK: - Breathing check (BreathingCheckView.swift)
//
// Proves you're awake: three slow breaths. Press and hold while you breathe in
// (4 s), let go and breathe out while the circle shrinks (4 s). Letting go too
// early restarts that breath. Then a short good-morning with today's plan.

private enum class BreathPhase { READY, INHALING, EXHALING, DONE }

@Composable
fun BreathingCheckScreen(onDone: () -> Unit) {
    val c = W.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val rounds = 3
    val inhaleMs = 4_000L
    val exhaleMs = 4_000L
    var phase by remember { mutableStateOf(BreathPhase.READY) }
    var completed by remember { mutableIntStateOf(0) }
    var holdStart by remember { mutableLongStateOf(0L) }
    var hint by remember { mutableStateOf("Press and hold the circle, and breathe in") }
    val scale = remember { Animatable(0.55f) }
    BackHandler { /* can't be dismissed half asleep */ }

    fun beginInhale() {
        phase = BreathPhase.INHALING
        holdStart = System.currentTimeMillis()
        hint = "Keep holding while you breathe in"
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch { scale.animateTo(1f, tween(inhaleMs.toInt(), easing = EaseInOut)) }
    }

    fun endInhale() {
        if (phase != BreathPhase.INHALING) return
        if (System.currentTimeMillis() - holdStart < inhaleMs - 300) {
            phase = BreathPhase.READY
            hint = "A little longer. Hold for the whole breath in"
            scope.launch { scale.animateTo(0.55f, tween(600, easing = EaseOut)) }
            return
        }
        phase = BreathPhase.EXHALING
        hint = "Let go and breathe out slowly"
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            scale.animateTo(0.55f, tween(exhaleMs.toInt(), easing = EaseInOut))
            completed += 1
            if (completed >= rounds) {
                phase = BreathPhase.DONE
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                PhoneAlarm.breathCheckCompleted()
            } else { phase = BreathPhase.READY; hint = "Again: hold and breathe in" }
        }
    }

    Box(Modifier.fillMaxSize().background(c.background)) {
        AtmosphereGlow(if (phase == BreathPhase.DONE) GlowStyle.TODAY else GlowStyle.COACH, Modifier.fillMaxWidth().height(520.dp).offset(y = (-120).dp))
        AnimatedContent(phase == BreathPhase.DONE, transitionSpec = { fadeIn(tween(500)) togetherWith fadeOut(tween(500)) }, label = "breath") { done ->
            if (done) Morning(onDone) else Column(
                Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = Spacing.l),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xl),
            ) {
                Column(Modifier.padding(top = Spacing.xxl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    WText(tr("Wake-up check"), style = Type.largeTitle)
                    WText(tr("Three slow breaths to stop the alarm"), style = Type.subheadline, color = c.textSecondary)
                }
                Spacer(Modifier.weight(1f))
                val label = when (phase) { BreathPhase.READY -> "Hold"; BreathPhase.INHALING -> "Breathe in"; BreathPhase.EXHALING -> "Breathe out"; BreathPhase.DONE -> "" }
                Box(Modifier.size(280.dp).clip(CircleShape)
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            if (phase == BreathPhase.READY) beginInhale()
                            waitForUpOrCancellation()
                            endInhale()
                        }
                    }
                    .semantics {
                        role = Role.Button
                        contentDescription = tr("Breathing circle. %@", tr(hint))
                        customActions = listOf(CustomAccessibilityAction(tr("Breathe in"), action = {
                            if (phase == BreathPhase.READY) { beginInhale(); scope.launch { delay(inhaleMs); endInhale() } }
                            true
                        }))
                    },
                    contentAlignment = Alignment.Center) {
                    Box(Modifier.size(280.dp).clip(CircleShape).background(Brush.linearGradient(CategoryGradient.ai.map { it.copy(alpha = 0.18f) })))
                    Box(Modifier.size(280.dp).scale(scale.value).shadow(30.dp, CircleShape, ambientColor = CategoryGradient.ai[1].copy(alpha = 0.45f), spotColor = CategoryGradient.ai[1].copy(alpha = 0.45f))
                        .clip(CircleShape).background(Brush.linearGradient(CategoryGradient.ai)))
                    WText(tr(label), style = Type.title3, color = Color.White)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    for (i in 0 until rounds) Box(Modifier.size(12.dp).clip(CircleShape).background(
                        if (i < completed) Brush.horizontalGradient(CategoryGradient.ai) else Brush.horizontalGradient(listOf(c.track, c.track))))
                }
                WText(tr(hint), style = Type.subheadline, color = c.textSecondary, align = TextAlign.Center)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Morning(onDone: () -> Unit) {
    val c = W.colors
    val entries by Intake.entries.collectAsState()
    val plan = SleepPlanner.plan(entries)
    val start = Fmt.startOfDay(System.currentTimeMillis())
    val lastCaffeine = entries.filter { it.kind == IntakeKind.CAFFEINE && it.date >= start - 86_400_000 && it.date < start }.maxOfOrNull { it.date }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Spacer(Modifier.weight(1f))
        Icon(Sym("sun.max.fill"), null, tint = CategoryGradient.heartRate[1], modifier = Modifier.size(48.dp))
        WText(tr("Good morning"), style = Type.largeTitle)
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            lastCaffeine?.let { WText(tr("Your last caffeine yesterday was at %@.", Fmt.time(it)), style = Type.headline, color = c.textSecondary) }
            WText(tr("Tonight, aim to be in bed by %@.", Fmt.time(plan.bedtimeMs)), style = Type.headline, color = c.textSecondary)
            WText(tr("Once the band is on, this is where your recovery score shows up."), style = Type.headline, color = c.textTertiary)
        }
        Spacer(Modifier.weight(1f))
        PrimaryButton(tr("Start the day"), Modifier.fillMaxWidth(), onClick = onDone)
    }
}
