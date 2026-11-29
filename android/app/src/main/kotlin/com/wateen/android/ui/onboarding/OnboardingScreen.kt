package com.wateen.android.ui.onboarding

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.health.connect.client.PermissionController
import com.wateen.android.data.BandStore
import com.wateen.android.data.HealthConnectSync
import com.wateen.android.data.RamadanMode
import com.wateen.android.data.S
import com.wateen.android.data.Sex
import com.wateen.android.l10n.AppDigits
import com.wateen.android.l10n.AppLanguage
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.L10n
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AtmosphereGlow
import com.wateen.android.ui.CategoryGradient
import com.wateen.android.ui.DrawnMark
import com.wateen.android.ui.ElMessiri
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Radius
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Stepper
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WDivider
import com.wateen.android.ui.WSwitch
import com.wateen.android.ui.WText
import com.wateen.android.ui.WTextField
import com.wateen.android.ui.WateenSpinner
import com.wateen.android.ui.coach.AIConnectPanel
import com.wateen.android.ui.glassCapsule
import com.wateen.android.ui.importer.WhoopImportPanel
import com.wateen.core.nutrition.ActivityLevel
import com.wateen.core.nutrition.BiologicalSex
import com.wateen.core.nutrition.EnergyTarget
import com.wateen.core.nutrition.WeightGoal
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

// MARK: - First-run setup (OnboardingView.swift)
//
// In the Atmosphere style: welcome, man or woman, features, body basics, goals,
// pair the band. Everything is stored on the phone and can be changed later in
// Settings, where setup can also be run again.

enum class Step { WELCOME, SEX, FEATURES, HEALTH, BODY, GOALS, REPORT, AI, BAND, WHOOP, DONE }

@Composable
fun OnboardingScreen(initial: Step = Step.WELCOME, motion: Boolean = true, onDone: () -> Unit = { S.onboarded = true }) {
    val c = W.colors
    val haptic = LocalHapticFeedback.current
    var stepRaw by rememberSaveable { mutableStateOf(initial.ordinal) }
    val step = Step.entries[stepRaw]
    var forward by remember { mutableStateOf(true) }
    var targetApplied by rememberSaveable { mutableStateOf(false) }

    fun go(delta: Int) {
        var next = Step.entries.getOrNull(stepRaw + delta) ?: return
        // Phones without Health Connect skip that step.
        if (next == Step.HEALTH && !HealthConnectSync.isAvailable) next = Step.entries.getOrNull(next.ordinal + delta) ?: return
        forward = delta > 0
        stepRaw = next.ordinal
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    BackHandler(enabled = step != Step.WELCOME && step != Step.BAND) { go(-1) }

    val glow = when (step) {
        Step.WELCOME, Step.DONE -> GlowStyle.TODAY
        Step.SEX, Step.FEATURES, Step.AI -> GlowStyle.COACH
        Step.BODY, Step.GOALS -> GlowStyle.NUTRITION
        Step.HEALTH, Step.WHOOP -> GlowStyle.SLEEP
        Step.REPORT -> GlowStyle.COACH
        Step.BAND -> GlowStyle.STRAIN
    }

    Box(Modifier.fillMaxSize().background(c.background)) {
        Crossfade(glow, animationSpec = tween(800), label = "glow") { g ->
            AtmosphereGlow(g, Modifier.fillMaxWidth().height(520.dp).offset(y = (-120).dp))
        }

        val chromeAlpha by animateFloatAsState(if (step == Step.BAND) 0f else 1f, tween(300), label = "chrome")
        Column(Modifier.fillMaxSize().alpha(chromeAlpha).windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = Spacing.l).padding(bottom = Spacing.m)) {
            if (step != Step.WELCOME && step != Step.DONE) Progress(step, Modifier.padding(top = Spacing.s))
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(step, transitionSpec = {
                    val dir = if (forward) 1 else -1
                    (slideInHorizontally(spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessLow)) { it * dir } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally(spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessLow)) { -it * dir } + fadeOut(tween(300)))
                }, label = "step") { s ->
                    when (s) {
                        Step.WELCOME -> Welcome(motion)
                        Step.SEX -> SexStep()
                        Step.FEATURES -> FeaturesStep()
                        Step.HEALTH -> HealthStep()
                        Step.BODY -> BodyStep()
                        Step.GOALS -> GoalsStep(targetApplied) { targetApplied = true }
                        Step.AI -> Scrolling { StepLayout("Your AI", "Optional. Connect your own Claude, ChatGPT or Gemini to switch on Coach and meal logging by photo or text. You can do this later in Settings.") {
                            Surface { AIConnectPanel() }
                        } }
                        Step.BAND -> Box(Modifier.fillMaxSize())
                        Step.WHOOP -> Scrolling { StepLayout("Coming from Whoop?", "Optional. Import your Whoop history so recovery has a baseline from day one. You can do this later in Settings.") {
                            Surface { WhoopImportPanel() }
                        } }
                        Step.REPORT -> Scrolling { StepLayout("Share a daily report?", "Optional. If a friend is helping test Wateen, copy the setup message they sent you and tap Paste. Each day Wateen sends them your scores and the band's data, so you don't have to send screenshots. You can turn it off any time in Settings.") {
                            com.wateen.android.ui.settings.DailyReportSection()
                        } }
                        Step.DONE -> DoneStep(motion)
                    }
                }
            }
            Controls(step, onBack = { go(-1) }) { if (step == Step.DONE) onDone() else go(1) }
        }

        AnimatedVisibility(step == Step.BAND, enter = fadeIn(), exit = fadeOut()) {
            PairingFlow(onBack = { go(-1) }, onSkip = { go(1) }, onFinish = { go(1) }, motion = motion)
        }
    }
}

// MARK: Progress and controls

@Composable
private fun Progress(step: Step, modifier: Modifier = Modifier) {
    val c = W.colors
    val total = Step.DONE.ordinal - 1
    Row(modifier.fillMaxWidth().semantics { contentDescription = tr("Step %lld of %lld", step.ordinal, total) },
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (i in 1 until Step.DONE.ordinal) {
            Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(
                if (i <= step.ordinal) Brush.horizontalGradient(CategoryGradient.ai) else Brush.horizontalGradient(listOf(c.track, c.track))))
        }
    }
}

@Composable
private fun Controls(step: Step, onBack: () -> Unit, onPrimary: () -> Unit) {
    val c = W.colors
    val stamp = BandStore.importStamp
    val imported = remember(stamp, step) { step == Step.WHOOP && BandStore.savedImport() != null }
    val title = when (step) {
        Step.WELCOME -> "Get started"
        Step.BAND -> "Pair later"
        Step.WHOOP -> if (imported) "Continue" else "Skip"
        Step.REPORT -> if (com.wateen.android.data.DailyReport.connected) "Continue" else "Skip"
        Step.AI -> if (S.aiConnected) "Continue" else "Skip for now"
        Step.HEALTH -> if (S.healthSync) "Continue" else "Skip for now"
        Step.DONE -> "Open Wateen"
        else -> "Continue"
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
        if (step != Step.WELCOME && step != Step.DONE) {
            Box(Modifier.heightIn(min = 44.dp).glassCapsule().clickable(role = Role.Button, onClick = onBack)
                .semantics { contentDescription = tr("Back") }.padding(horizontal = Spacing.m, vertical = 12.dp), contentAlignment = Alignment.Center) {
                Icon(Sym("chevron.backward"), null, tint = c.textPrimary, modifier = Modifier.width(20.dp).height(20.dp))
            }
        }
        PrimaryButton(tr(title), Modifier.weight(1f), enabled = !(step == Step.SEX && S.sex == Sex.UNSET), onClick = onPrimary)
    }
}

// MARK: Steps

@Composable
private fun Welcome(motion: Boolean) {
    Column(Modifier.fillMaxSize().padding(bottom = Spacing.l), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Spacer(Modifier.weight(1f))
        WelcomeLockup(motion)
        Spacer(Modifier.weight(1f))
        LanguageChoice()
        DigitChoice()
        WText(tr("Everything Wateen measures and works out stays on this iPhone."), style = Type.footnote, color = W.colors.textTertiary, align = TextAlign.Center)
    }
}

@Composable
private fun StepLayout(title: String, subtitle: String, content: @Composable ColumnScope.() -> Unit) {
    val c = W.colors
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Column(Modifier.padding(top = Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            WText(tr(title), style = Type.largeTitle, modifier = Modifier.semantics { heading() })
            WText(tr(subtitle), style = Type.subheadline, color = c.textSecondary)
        }
        content()
    }
}

@Composable
private fun Scrolling(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(bottom = Spacing.m)) { content() }
}

/** A surface card, the iPhone's .background(.wSurface, in: card shape). */
@Composable
private fun Surface(padding: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(W.colors.surface)
        .padding(horizontal = Spacing.m, vertical = if (padding) Spacing.m else 0.dp), content = content)
}

@Composable
private fun SexStep() {
    val c = W.colors
    StepLayout("About you", "This sets your baselines and which features Wateen turns on. You can change it later.") {
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(Radius.card)).background(c.surface).padding(horizontal = Spacing.m),
            contentAlignment = Alignment.CenterStart) {
            WTextField(S.name, { S.name = it }, "Your first name", Modifier.fillMaxWidth(), KeyboardType.Text, style = Type.headline)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            ChoiceCard(Sex.MAN, "Male", "figure.stand", Modifier.weight(1f))
            ChoiceCard(Sex.WOMAN, "Female", "figure.stand.dress", Modifier.weight(1f))
        }
    }
}

@Composable
private fun ChoiceCard(value: Sex, title: String, symbol: String, modifier: Modifier) {
    val c = W.colors
    val selected = S.sex == value
    val scale by animateFloatAsState(if (selected) 1.03f else 1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "card")
    val shape = RoundedCornerShape(Radius.card)
    Column(modifier.scale(scale).clip(shape).background(c.surface)
        .border(2.dp, if (selected) Brush.linearGradient(CategoryGradient.ai) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)), shape)
        .clickable(role = Role.RadioButton) { S.sex = value; S.featureCycle = value == Sex.WOMAN }
        .semantics { this.selected = selected }
        .padding(vertical = Spacing.xl), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        GradientIcon(Sym(symbol), if (selected) CategoryGradient.ai else listOf(c.textSecondary, c.textSecondary), 48.dp, bounce = selected)
        WText(tr(title), style = Type.headline)
    }
}

/** An icon filled with a gradient, with the iPhone's bounce when it lights up. */
@Composable
private fun GradientIcon(icon: ImageVector, colors: List<Color>, size: androidx.compose.ui.unit.Dp, bounce: Boolean = false) {
    val pop = remember { Animatable(1f) }
    LaunchedEffect(bounce) {
        if (bounce) { pop.animateTo(1.18f, tween(120)); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)) }
    }
    Icon(icon, null, tint = Color.White, modifier = Modifier.size(size).scale(pop.value)
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val brush = Brush.linearGradient(colors, Offset.Zero, Offset(this.size.width, this.size.height))
            onDrawWithContent { drawContent(); drawRect(brush, blendMode = BlendMode.SrcAtop) }
        })
}

@Composable
private fun FeaturesStep() {
    val c = W.colors
    val woman = S.sex == Sex.WOMAN
    StepLayout("Your features", if (woman) "Picked for you. Cycle tracking uses your skin temperature and resting heart rate once the band is on."
    else "Picked for you. Turn on or off anything you like.") {
        Surface(padding = false) {
            FeatureRow("Recovery, sleep and strain", "From your band", "heart.fill", c.recovery, true, locked = true) {}
            WDivider()
            if (woman) {
                FeatureRow("Cycle tracking", "Phases, and how they shift your recovery", "circle.circle", c.sleep, S.featureCycle) { S.featureCycle = it }
                WDivider()
            }
            FeatureRow("Caffeine", "How much is still active, and when it's sleep-safe", "cup.and.saucer.fill", c.nutrition, S.featureCaffeine) { S.featureCaffeine = it }
            WDivider()
            FeatureRow("Hijri date", "Shown next to today's date", "moon.stars.fill", c.ai, S.featureHijri) { S.featureHijri = it }
            WDivider()
            FeatureRow("Ramadan mode", "Fasting timer and hydration plan during Ramadan", "moon.haze.fill", c.ai,
                RamadanMode.of(S.ramadanModeRaw) != RamadanMode.OFF) { S.ramadanModeRaw = (if (it) RamadanMode.AUTOMATIC else RamadanMode.OFF).raw }
        }
    }
}

@Composable
private fun FeatureRow(title: String, detail: String, symbol: String, color: Color, on: Boolean, locked: Boolean = false, onChange: (Boolean) -> Unit) {
    val c = W.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Box(Modifier.width(28.dp), contentAlignment = Alignment.Center) { Icon(Sym(symbol), null, tint = color, modifier = Modifier.size(20.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            WText(tr(title), style = Type.subheadlineSemibold, color = if (locked) c.textPrimary.copy(alpha = 0.5f) else c.textPrimary)
            WText(tr(detail), style = Type.caption, color = if (locked) c.textSecondary.copy(alpha = 0.5f) else c.textSecondary)
        }
        Box(Modifier.semantics { contentDescription = tr(title) }) { WSwitch(on, enabled = !locked, tint = c.brand, onChange = onChange) }
    }
}

@Composable
private fun StepperLine(title: String, value: String, minus: Boolean, plus: Boolean, onMinus: () -> Unit, onPlus: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        WText(tr(title), style = Type.subheadline, modifier = Modifier.weight(1f))
        WText(value.displayDigits(), style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"))
        Stepper(onMinus, onPlus, minus, plus)
    }
}

@Composable
private fun BodyStep() {
    StepLayout("Body basics", "Used for heart-rate zones, calories and strain. Rough numbers are fine.") {
        Surface(padding = false) {
            StepperLine("Born in", S.birthYear.toString(), S.birthYear > 1930, S.birthYear < 2015, { S.birthYear -= 1 }, { S.birthYear += 1 })
            WDivider()
            StepperLine("Height", tr("%lld cm", S.heightCm.toInt()), S.heightCm > 120, S.heightCm < 230,
                { S.heightCm = max(120.0, S.heightCm - 1) }, { S.heightCm = minOf(230.0, S.heightCm + 1) })
            WDivider()
            StepperLine("Weight", tr("%lld kg", S.weightKg.toInt()), S.weightKg > 35, S.weightKg < 220,
                { S.weightKg = max(35.0, S.weightKg - 1) }, { S.weightKg = minOf(220.0, S.weightKg + 1) })
        }
    }
}

private fun target() = EnergyTarget(
    if (S.sex == Sex.WOMAN) BiologicalSex.FEMALE else BiologicalSex.MALE,
    max(14, LocalDate.now().year - S.birthYear), S.heightCm, S.weightKg, ActivityLevel.of(S.activityRaw), WeightGoal.of(S.weightGoalRaw),
)

private fun applyTarget() {
    val t = target()
    S.kcalGoal = t.kcal; S.proteinGoal = t.proteinG; S.carbsGoal = t.carbsG; S.fatGoal = t.fatG
}

@Composable
private fun GoalsStep(targetApplied: Boolean, markApplied: () -> Unit) {
    val c = W.colors
    LaunchedEffect(Unit) {
        // Once: coming Back to this step must not wipe the person's edits.
        if (!targetApplied) { applyTarget(); markApplied() }
        if (S.waterGoal == 2500.0) S.waterGoal = (S.weightKg * 35 / 250).roundToInt() * 250.0
    }
    val activity = ActivityLevel.of(S.activityRaw)
    val goal = WeightGoal.of(S.weightGoalRaw)
    val t = target()
    StepLayout("Daily goals", "Worked out from your body and activity. Adjust anything.") {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Surface(padding = false) {
                MenuLine("Activity", ActivityLevel.entries, activity, { tr(it.title) }) { S.activityRaw = it.raw; applyTarget() }
                WDivider()
                MenuLine("Goal", WeightGoal.entries, goal, { tr(it.title) }) { S.weightGoalRaw = it.raw; applyTarget() }
                WText(tr(goal.detail), style = Type.footnote, color = c.textSecondary, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
            }
            Surface(padding = false) {
                StepperLine("Calories", Fmt.kcal(S.kcalGoal), S.kcalGoal > 1200, S.kcalGoal < 4500,
                    { S.kcalGoal = max(1200.0, S.kcalGoal - 50) }, { S.kcalGoal = minOf(4500.0, S.kcalGoal + 50) })
                WDivider()
                StepperLine("Protein", Fmt.grams(S.proteinGoal), S.proteinGoal > 40, S.proteinGoal < 300,
                    { S.proteinGoal = max(40.0, S.proteinGoal - 5) }, { S.proteinGoal = minOf(300.0, S.proteinGoal + 5) })
                WDivider()
                StepperLine("Water", Fmt.water(S.waterGoal), S.waterGoal > 1000, S.waterGoal < 5000,
                    { S.waterGoal = max(1000.0, S.waterGoal - 250) }, { S.waterGoal = minOf(5000.0, S.waterGoal + 250) })
            }
            WText(tr("Resting energy %lld kcal (Mifflin-St Jeor), maintenance %lld kcal.", t.restingKcal.toInt(), t.maintenanceKcal.toInt()),
                style = Type.caption, color = c.textTertiary)
        }
    }
}

/** Title on the left, the iPhone's menu picker on the right. */
@Composable
private fun <T> MenuLine(title: String, options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    val c = W.colors
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        WText(tr(title), style = Type.subheadline, modifier = Modifier.weight(1f))
        Box {
            Row(Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.DropdownList) { open = true }.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                WText(label(selected), style = Type.body, maxLines = 1, modifier = Modifier.widthIn(max = 220.dp))
                Icon(Sym("chevron.up.chevron.down"), null, tint = c.textPrimary, modifier = Modifier.size(14.dp))
            }
            DropdownMenu(open, { open = false }, containerColor = c.raised) {
                for (o in options) DropdownMenuItem(text = { Text(label(o), color = c.textPrimary, style = Type.body) },
                    leadingIcon = { if (o == selected) Icon(Sym("checkmark"), null, tint = c.textPrimary, modifier = Modifier.size(18.dp)) else Spacer(Modifier.size(18.dp)) },
                    onClick = { open = false; onSelect(o) })
            }
        }
    }
}

@Composable
private fun HealthStep() {
    val c = W.colors
    val scope = rememberCoroutineScope()
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        scope.launch {
            if (HealthConnectSync.handleGrant(granted)) {
                S.healthSync = true
                val (w, h) = HealthConnectSync.latestBody()
                w?.let { S.weightKg = Math.round(it).toDouble() }
                h?.let { S.heightCm = Math.round(it).toDouble() }
                note = if (w == null && h == null) "Connected. No weight or height in Health yet, so you'll enter them next."
                else "Connected. Weight and height filled in from Health."
            } else {
                S.healthSync = false
                note = HealthConnectSync.lastProblem ?: "Apple Health didn't allow access. You can try again later in Settings."
            }
            busy = false
        }
    }
    StepLayout("Apple Health", "Optional. Save what you log to Health, and fill in your weight and height from it.") {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
            Box(Modifier.size(96.dp).clip(CircleShape).background(Brush.linearGradient(CategoryGradient.sleep)), contentAlignment = Alignment.Center) {
                Bouncy(S.healthSync) { Icon(Sym("heart.fill"), null, tint = Color.White, modifier = Modifier.size(44.dp)) }
            }
            SecondaryButton(tr(if (busy) "Asking Apple Health…" else if (S.healthSync) "Connected to Apple Health" else "Connect Apple Health"),
                Modifier.fillMaxWidth(), enabled = !S.healthSync && !busy, leading = Sym(if (S.healthSync) "checkmark" else "heart.text.square")) {
                note = null; busy = true
                ask.launch(HealthConnectSync.permissions)
            }
            note?.let { WText(tr(it), style = Type.footnote, color = c.textSecondary, align = TextAlign.Center) }
            WText(tr("Water, caffeine and meal calories and macros go to Health as you log them."), style = Type.caption, color = c.textTertiary, align = TextAlign.Center)
        }
    }
}

@Composable
private fun Bouncy(trigger: Boolean, content: @Composable () -> Unit) {
    val pop = remember { Animatable(1f) }
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(trigger) {
        if (first) { first = false; return@LaunchedEffect }
        pop.animateTo(1.2f, tween(120)); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
    }
    Box(Modifier.scale(pop.value)) { content() }
}

@Composable
private fun DoneStep(motion: Boolean) {
    val c = W.colors
    val haptic = LocalHapticFeedback.current
    val pop = remember { Animatable(if (motion) 0.6f else 1f) }
    LaunchedEffect(Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (motion) pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow))
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(96.dp).clip(CircleShape).background(Brush.linearGradient(CategoryGradient.recovery)), contentAlignment = Alignment.Center) {
            Icon(Sym("checkmark"), null, tint = Color.White, modifier = Modifier.size(48.dp).scale(pop.value))
        }
        WText(tr("You're set"), style = Type.largeTitle)
        WText(tr("Wear the band tonight. Your first recovery score comes tomorrow morning."), style = Type.headline, color = c.textSecondary, align = TextAlign.Center)
        Spacer(Modifier.weight(1f))
    }
}

// MARK: - Animations

/**
 * Welcome: the waw draws itself, moves up, then وتين in El Messiri Bold is
 * revealed by an ink wipe from right to left, the way Arabic is written.
 */
@Composable
fun WelcomeLockup(motion: Boolean = true) {
    val c = W.colors
    val lift = remember { Animatable(if (motion) 0f else 1f) }
    val ink = remember { Animatable(if (motion) 0f else 1f) }
    val latin = remember { Animatable(if (motion) 0f else 1f) }
    val tagline = remember { Animatable(if (motion) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!motion) return@LaunchedEffect
        launch { delay(1500); lift.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 80f)) }
        launch { delay(1800); ink.animateTo(1f, tween(1500, easing = CubicBezierEasing(0.45f, 0f, 0.25f, 1f))) }
        launch { delay(3200); latin.animateTo(1f, tween(600, easing = EaseOut)) }
        launch { delay(3320); tagline.animateTo(1f, tween(600, easing = EaseOut)) }
    }
    val gradient = if (c.dark) listOf(Color(0xFFA98BFF), Color(0xFF7C7CFF), Color(0xFF4A9BFF)) else listOf(Color(0xFF7C5CFF), Color(0xFF3D6BEF))
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        DrawnMark(104.dp, animate = motion, modifier = Modifier.offset(y = (70 * (1 - lift.value)).dp).height(104.dp))
        Column(Modifier.alpha(lift.value.coerceIn(0f, 1f)), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Text("وتين", style = TextStyle(fontFamily = ElMessiri, fontSize = 64.sp, lineHeight = 80.sp, brush = Brush.horizontalGradient(gradient)),
                    modifier = Modifier.semantics { contentDescription = tr("Wateen") }
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent {
                            drawContent()
                            // Mask [clear | 10 % soft edge | ink] sliding left: ink appears at the right edge and runs leftwards.
                            val w = size.width
                            val edge = w * 1.1f * (1 - ink.value)
                            drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = edge - w * 0.1f, endX = edge), blendMode = BlendMode.DstIn)
                        })
            }
            WText("WATEEN", style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (13 * 0.32).sp), color = c.textSecondary,
                modifier = Modifier.alpha(latin.value).offset(y = (8 * (1 - latin.value)).dp).semantics { })
            WText(tr("Understand your body. Own your day."), style = Type.headline, color = c.textSecondary, align = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.xs).alpha(tagline.value).offset(y = (8 * (1 - tagline.value)).dp))
        }
    }
}

/** First thing in setup: English or Saudi Arabic. Switches the app at once. */
@Composable
fun LanguageChoice() {
    val c = W.colors
    val activity = LocalContext.current as? Activity
    val current = AppLanguage.resolved(S.language)
    Row(Modifier.clip(CircleShape).background(c.track).padding(4.dp).semantics { contentDescription = tr("Language") },
        horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        for (lang in AppLanguage.choices) {
            val on = current == lang
            Box(Modifier.widthIn(min = 96.dp).heightIn(min = 40.dp).clip(CircleShape).background(if (on) c.ink else Color.Transparent)
                .clickable(role = Role.RadioButton) {
                    if (on) return@clickable
                    S.language = lang.raw
                    activity?.let { L10n.refresh(it); it.recreate() }
                }.semantics { selected = on }, contentAlignment = Alignment.Center) {
                Text(lang.nativeName, color = if (on) c.onInk else c.textSecondary, style = Type.subheadlineSemibold, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}

/** Under the language in setup, in Arabic only: Western (123) or Arabic (١٢٣) digits. */
@Composable
fun DigitChoice() {
    val c = W.colors
    val activity = LocalContext.current as? Activity
    if (AppLanguage.resolved(S.language) != AppLanguage.ARABIC) return
    val current = AppDigits.of(S.digits)
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        WText(tr("Numbers"), style = Type.footnoteSemibold, color = c.textSecondary)
        Row(Modifier.clip(CircleShape).background(c.track).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (d in AppDigits.entries) {
                val on = current == d
                Box(Modifier.widthIn(min = 72.dp).heightIn(min = 36.dp).clip(CircleShape).background(if (on) c.ink else Color.Transparent)
                    .clickable(role = Role.RadioButton) {
                        if (on) return@clickable
                        S.digits = d.raw
                        activity?.let { L10n.refresh(it); it.recreate() }
                    }
                    .semantics { selected = on; contentDescription = tr(if (d == AppDigits.ARABIC) "Arabic digits" else "Western digits") },
                    contentAlignment = Alignment.Center) {
                    // Verbatim: the sample shows its own digits whatever is chosen.
                    Text(d.sample, color = if (on) c.onInk else c.textSecondary, style = Type.subheadlineSemibold.copy(fontFeatureSettings = "tnum"))
                }
            }
        }
    }
}
