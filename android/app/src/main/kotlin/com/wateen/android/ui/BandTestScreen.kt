package com.wateen.android.ui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wateen.android.AppPrefs
import com.wateen.android.BuildConfig
import com.wateen.android.R
import com.wateen.android.ble.BandTestState
import com.wateen.android.ble.BandTester
import com.wateen.android.ble.Phase
import com.wateen.android.report.TestReport
import com.wateen.core.band.BandVariant
import kotlinx.coroutines.delay

private enum class StepStatus { OK, WARN, FAIL, RUNNING, WAIT, SKIP }

private data class Step(val label: String, val detail: String?, val status: StepStatus, val isId: Boolean = false)

@Composable
fun BandTestScreen(
    tester: BandTester,
    prefs: AppPrefs,
    resumeTick: Int,
    hasPermission: () -> Boolean,
    batteryUnrestricted: () -> Boolean,
    openBatterySettings: () -> Unit,
    restart: () -> Unit,
) {
    val c = W.colors
    val context = LocalContext.current
    val state by tester.state.collectAsState()
    var mode by remember { mutableIntStateOf(prefs.testMode) }
    var showSettings by remember { mutableStateOf(false) }
    // Re-read on resume (after the permission or battery screens).
    val permission = remember(resumeTick, state.running) { hasPermission() }
    val unrestricted = remember(resumeTick) { batteryUnrestricted() }
    val bluetoothOn = remember(resumeTick, state.running) { tester.bluetoothOn }

    var pendingStart by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.all { it } && pendingStart) tester.start(mode)
        pendingStart = false
    }
    val startOrStop = {
        if (state.running) tester.stop()
        else if (hasPermission()) tester.start(mode)
        else {
            pendingStart = true
            launcher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT))
        }
    }

    // Live heart rate counts as stale after 10 s without a beat.
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state.running) { while (state.running) { now = System.currentTimeMillis(); delay(1_000) } }
    val liveFresh = state.liveBpm != null && now - state.liveAtMillis < 10_000
    val title = stringResource(R.string.report_share_title)

    BandTestContent(
        state = state,
        mode = mode,
        onMode = { mode = it; prefs.testMode = it },
        permission = permission,
        bluetoothOn = bluetoothOn,
        unrestricted = unrestricted,
        liveFresh = liveFresh,
        onStartStop = startOrStop,
        onAllowBackground = openBatterySettings,
        onSendReport = { TestReport.share(context, TestReport.build(context, tester, state, unrestricted), title) },
        settingsOpen = showSettings,
        onToggleSettings = { showSettings = !showSettings },
        settings = { SettingsCard(prefs, restart = restart, onDone = { showSettings = false }) },
    )
}

/** The Band test layout, with no Bluetooth or Android services (also used for screenshots). */
@Composable
fun BandTestContent(
    state: BandTestState,
    mode: Int,
    onMode: (Int) -> Unit,
    permission: Boolean,
    bluetoothOn: Boolean,
    unrestricted: Boolean,
    liveFresh: Boolean,
    onStartStop: () -> Unit,
    onAllowBackground: () -> Unit,
    onSendReport: () -> Unit,
    settingsOpen: Boolean,
    onToggleSettings: () -> Unit,
    settings: @Composable () -> Unit,
) {
    val c = W.colors
    val steps = buildSteps(state, permission, bluetoothOn, unrestricted)

    Box(Modifier.fillMaxSize().background(c.background)) {
        AtmosphereGlow(Modifier.fillMaxWidth().height(320.dp))
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            // Header: Waw mark, wordmark, settings.
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                WateenMark(34.dp, spin = state.running && state.phase != Phase.CONNECTED)
                Spacer(Modifier.width(10.dp))
                WText(stringResource(R.string.app_name), size = 24.sp, weight = FontWeight.Bold,
                    style = androidx.compose.ui.text.TextStyle(fontFamily = ElMessiri))
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onToggleSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings), tint = c.textSecondary)
                }
            }

            AnimatedVisibility(settingsOpen) { settings() }

            Spacer(Modifier.height(20.dp))
            WText(stringResource(R.string.band_test_title), size = 34.sp, weight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            WText(stringResource(R.string.band_test_subtitle), color = c.textSecondary, size = 16.sp, lineHeight = 22.sp)

            // Live heart rate, the one number that matters during a test.
            AnimatedVisibility(liveFresh) {
                Column(Modifier.padding(top = 20.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        WText("${state.liveBpm ?: 0}", color = c.heartRate, size = 64.sp, weight = FontWeight.Bold)
                        Spacer(Modifier.width(8.dp))
                        WText(stringResource(R.string.bpm, "").trim(), color = c.textSecondary, size = 18.sp,
                            modifier = Modifier.padding(bottom = 12.dp))
                    }
                    WText(stringResource(R.string.live_label), color = c.textTertiary, size = 13.sp)
                }
            }

            Spacer(Modifier.height(20.dp))
            ModePicker(mode, enabled = !state.running, onSelect = onMode)

            Spacer(Modifier.height(16.dp))
            PrimaryButton(stringResource(if (state.running) R.string.stop else R.string.start), onClick = onStartStop)

            if (!permission && !state.running) {
                Spacer(Modifier.height(8.dp))
                WText(stringResource(R.string.permission_needed), color = c.textSecondary, size = 14.sp)
            }

            if (state.variant == BandVariant.MG) {
                Spacer(Modifier.height(16.dp))
                Notice(stringResource(R.string.mg_note), c.ai)
            }
            if (state.authProblem) {
                Spacer(Modifier.height(16.dp))
                Notice(stringResource(R.string.auth_problem), c.alert)
            }

            Spacer(Modifier.height(20.dp))
            Card {
                Column {
                    steps.forEachIndexed { i, step ->
                        StepRow(step)
                        if (i < steps.lastIndex) HorizontalDivider(color = c.separator, modifier = Modifier.padding(start = 36.dp))
                    }
                }
            }

            if (!unrestricted) {
                Spacer(Modifier.height(12.dp))
                SecondaryButton(stringResource(R.string.allow_background), onClick = onAllowBackground)
            }

            Spacer(Modifier.height(24.dp))
            SecondaryButton(stringResource(R.string.send_report), onClick = onSendReport)
            Spacer(Modifier.height(8.dp))
            WText(stringResource(R.string.report_note), color = c.textTertiary, size = 13.sp, lineHeight = 18.sp)

            Spacer(Modifier.height(28.dp))
            WText(stringResource(R.string.version, BuildConfig.VERSION_NAME), color = c.textTertiary, size = 12.sp,
                modifier = Modifier.fillMaxWidth(), style = androidx.compose.ui.text.TextStyle(textAlign = TextAlign.Center))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun buildSteps(s: BandTestState, permission: Boolean, bluetoothOn: Boolean, unrestricted: Boolean): List<Step> {
    val connected = s.phase == Phase.CONNECTED
    val ok = StepStatus.OK
    val list = mutableListOf<Step>()
    list += Step(stringResource(R.string.step_permission),
        stringResource(if (permission) R.string.allowed else R.string.not_allowed), if (permission) ok else StepStatus.FAIL)
    list += Step(stringResource(R.string.step_bluetooth),
        stringResource(if (bluetoothOn) R.string.on else R.string.off), if (bluetoothOn) ok else StepStatus.FAIL)
    list += when {
        s.bandName != null -> Step(stringResource(R.string.step_found), s.bandName, ok, isId = true)
        s.running && s.phase == Phase.SCANNING -> Step(stringResource(R.string.step_found), stringResource(R.string.searching), StepStatus.RUNNING)
        s.scanTimedOut -> Step(stringResource(R.string.step_found), stringResource(R.string.not_found), StepStatus.FAIL)
        else -> Step(stringResource(R.string.step_found), null, StepStatus.WAIT)
    }
    list += when (s.phase) {
        Phase.CONNECTED -> Step(stringResource(R.string.step_connected), stringResource(R.string.connected), ok)
        Phase.CONNECTING -> Step(stringResource(R.string.step_connected), stringResource(R.string.connecting), StepStatus.RUNNING)
        Phase.DISCONNECTED -> Step(stringResource(R.string.step_connected), stringResource(R.string.disconnected),
            if (s.mode == 2 && s.historyChunkEnded) ok else StepStatus.WARN)
        else -> Step(stringResource(R.string.step_connected), null, StepStatus.WAIT)
    }
    list += when {
        s.infoRead -> Step(stringResource(R.string.step_info),
            s.firmware?.let { stringResource(R.string.firmware, it) } ?: s.model ?: stringResource(R.string.unknown),
            if (s.firmware != null || s.model != null) ok else StepStatus.WARN)
        connected -> Step(stringResource(R.string.step_info), null, StepStatus.RUNNING)
        else -> Step(stringResource(R.string.step_info), null, StepStatus.WAIT)
    }
    list += when {
        s.variant != BandVariant.UNKNOWN -> Step(stringResource(R.string.step_type), s.variant.displayName, ok)
        s.infoRead -> Step(stringResource(R.string.step_type), stringResource(R.string.unknown), StepStatus.WARN)
        else -> Step(stringResource(R.string.step_type), null, if (connected) StepStatus.RUNNING else StepStatus.WAIT)
    }
    list += when {
        s.liveBpm != null -> Step(stringResource(R.string.step_hr), stringResource(R.string.bpm, "${s.liveBpm}"), ok)
        connected -> Step(stringResource(R.string.step_hr), stringResource(R.string.waiting), StepStatus.RUNNING)
        else -> Step(stringResource(R.string.step_hr), null, StepStatus.WAIT)
    }
    list += when {
        s.battery != null -> Step(stringResource(R.string.step_battery), stringResource(R.string.percent, "${s.battery.toInt()}"), ok)
        else -> Step(stringResource(R.string.step_battery), null, if (connected) StepStatus.RUNNING else StepStatus.WAIT)
    }
    list += when {
        s.whoopFrames > 0 -> Step(stringResource(R.string.step_stream), stringResource(R.string.packets, "${s.whoopFrames}"), ok)
        else -> Step(stringResource(R.string.step_stream), if (connected) stringResource(R.string.waiting) else null,
            if (connected) StepStatus.RUNNING else StepStatus.WAIT)
    }
    list += when {
        s.mode < 1 -> Step(stringResource(R.string.step_hello), stringResource(R.string.not_in_mode), StepStatus.SKIP)
        s.helloAnswered -> Step(stringResource(R.string.step_hello), stringResource(R.string.answered), ok)
        s.helloSent -> Step(stringResource(R.string.step_hello), stringResource(R.string.no_answer), StepStatus.RUNNING)
        else -> Step(stringResource(R.string.step_hello), null, StepStatus.WAIT)
    }
    list += when {
        s.mode < 2 -> Step(stringResource(R.string.step_history), stringResource(R.string.not_in_mode), StepStatus.SKIP)
        s.historyFrames > 0 -> Step(stringResource(R.string.step_history), stringResource(R.string.history_records, "${s.historyFrames}"), ok)
        s.historyTimedOut -> Step(stringResource(R.string.step_history), stringResource(R.string.history_locked), StepStatus.WARN)
        s.historyAsked -> Step(stringResource(R.string.step_history), stringResource(R.string.waiting), StepStatus.RUNNING)
        else -> Step(stringResource(R.string.step_history), null, StepStatus.WAIT)
    }
    list += Step(stringResource(R.string.step_background),
        stringResource(if (unrestricted) R.string.unrestricted else R.string.restricted), if (unrestricted) ok else StepStatus.WARN)
    return list
}

@Composable
private fun StepRow(step: Step) {
    val c = W.colors
    Row(Modifier.fillMaxWidth().padding(vertical = 11.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically) {
        StatusMark(step.status)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            WText(step.label, size = 16.sp, weight = FontWeight.Medium,
                color = if (step.status == StepStatus.SKIP) c.textTertiary else c.textPrimary)
            step.detail?.let {
                WText(it, size = 14.sp, lineHeight = 19.sp, convertDigits = !step.isId, color = when (step.status) {
                    StepStatus.FAIL -> c.alert
                    StepStatus.WARN -> c.caution
                    else -> c.textSecondary
                })
            }
        }
    }
}

/** Status dot: check (done), ring (waiting), spinner (running), ! (warning), × (failed). */
@Composable
private fun StatusMark(status: StepStatus) {
    val c = W.colors
    val tint = when (status) {
        StepStatus.OK -> c.recovery
        StepStatus.WARN -> c.caution
        StepStatus.FAIL -> c.alert
        StepStatus.RUNNING -> c.brand
        else -> c.textTertiary
    }
    val color by animateColorAsState(tint, label = "status")
    Box(Modifier.size(22.dp), contentAlignment = Alignment.Center) {
        if (status == StepStatus.RUNNING) {
            CircularProgressIndicator(Modifier.size(18.dp), color = color, strokeWidth = 2.dp, trackColor = c.track)
        } else {
            Canvas(Modifier.size(22.dp)) {
                val w = size.width
                when (status) {
                    StepStatus.OK -> {
                        drawCircle(color)
                        drawLine(Color.White, Offset(w * 0.28f, w * 0.52f), Offset(w * 0.44f, w * 0.67f), w * 0.1f, StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.44f, w * 0.67f), Offset(w * 0.73f, w * 0.36f), w * 0.1f, StrokeCap.Round)
                    }
                    StepStatus.WARN -> {
                        drawCircle(color)
                        drawLine(Color.White, Offset(w / 2, w * 0.27f), Offset(w / 2, w * 0.56f), w * 0.1f, StrokeCap.Round)
                        drawCircle(Color.White, w * 0.06f, Offset(w / 2, w * 0.73f))
                    }
                    StepStatus.FAIL -> {
                        drawCircle(color)
                        drawLine(Color.White, Offset(w * 0.33f, w * 0.33f), Offset(w * 0.67f, w * 0.67f), w * 0.1f, StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.67f, w * 0.33f), Offset(w * 0.33f, w * 0.67f), w * 0.1f, StrokeCap.Round)
                    }
                    StepStatus.SKIP -> drawLine(color, Offset(w * 0.3f, w / 2), Offset(w * 0.7f, w / 2), w * 0.08f, StrokeCap.Round)
                    else -> drawCircle(color, w * 0.42f, style = androidx.compose.ui.graphics.drawscope.Stroke(w * 0.08f))
                }
            }
        }
    }
}

@Composable
private fun ModePicker(selected: Int, enabled: Boolean, onSelect: (Int) -> Unit) {
    val c = W.colors
    val options = listOf(
        Triple(R.string.mode_listen, R.string.mode_listen_desc, true),
        Triple(R.string.mode_info, R.string.mode_info_desc, false),
        Triple(R.string.mode_history, R.string.mode_history_desc, false),
    )
    WText(stringResource(R.string.mode_title), size = 13.sp, weight = FontWeight.SemiBold, color = c.textSecondary,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, (title, desc, recommended) ->
            val isOn = i == selected
            val border by animateColorAsState(if (isOn) c.brand else Color.Transparent, label = "mode")
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(c.surface)
                    .border(1.5.dp, border, RoundedCornerShape(18.dp))
                    .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(i) }
                    .padding(14.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.padding(top = 2.dp).size(20.dp).border(2.dp, if (isOn) c.brand else c.textTertiary, CircleShape),
                    contentAlignment = Alignment.Center) {
                    if (isOn) Box(Modifier.size(10.dp).clip(CircleShape).background(c.brand))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        WText(stringResource(title), size = 16.sp, weight = FontWeight.SemiBold,
                            color = if (enabled || isOn) c.textPrimary else c.textTertiary)
                        if (recommended) {
                            Spacer(Modifier.width(8.dp))
                            WText(stringResource(R.string.recommended), size = 11.sp, weight = FontWeight.SemiBold, color = c.recovery,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(c.recovery.copy(alpha = 0.12f))
                                    .padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    WText(stringResource(desc), size = 14.sp, lineHeight = 19.sp, color = c.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun Notice(text: String, tint: Color) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(tint.copy(alpha = 0.12f)).padding(14.dp)) {
        WText(text, color = tint, size = 15.sp, lineHeight = 20.sp)
    }
}

@Composable
fun PrimaryButton(label: String, onClick: () -> Unit) {
    val c = W.colors
    Box(
        Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(16.dp)).background(c.ink)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { WText(label, color = c.onInk, size = 17.sp, weight = FontWeight.SemiBold) }
}

@Composable
fun SecondaryButton(label: String, onClick: () -> Unit) {
    val c = W.colors
    Box(
        Modifier.fillMaxWidth().height(50.dp).clip(RoundedCornerShape(16.dp)).background(c.surface)
            .border(1.dp, c.separator, RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { WText(label, color = c.textPrimary, size = 16.sp, weight = FontWeight.Medium) }
}

@Composable
fun SettingsCard(prefs: AppPrefs, restart: () -> Unit, onDone: () -> Unit) {
    val c = W.colors
    Column(Modifier.padding(top = 12.dp)) {
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                WText(stringResource(R.string.settings), size = 18.sp, weight = FontWeight.Bold)
                Segmented(stringResource(R.string.language), listOf("English", "العربية"),
                    if (prefs.language == "ar") 1 else 0) { prefs.language = if (it == 1) "ar" else "en"; restart() }
                if (prefs.language == "ar") {
                    Segmented(stringResource(R.string.digits), listOf("123", "١٢٣"), if (prefs.arabicDigits) 1 else 0) {
                        prefs.arabicDigits = it == 1; restart()
                    }
                }
                val looks = listOf("auto", "light", "dark")
                Segmented(stringResource(R.string.appearance),
                    listOf(stringResource(R.string.automatic), stringResource(R.string.light), stringResource(R.string.dark)),
                    looks.indexOf(prefs.appearance).coerceAtLeast(0)) { prefs.appearance = looks[it]; restart() }
                WText(stringResource(R.string.done), color = c.brand, weight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(role = Role.Button, onClick = onDone).padding(vertical = 4.dp))
            }
        }
    }
}

/** Segmented control. Option labels are shown exactly (no digit conversion), so "123" stays a sample. */
@Composable
private fun Segmented(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val c = W.colors
    Column {
        WText(title, size = 13.sp, weight = FontWeight.SemiBold, color = c.textSecondary, modifier = Modifier.padding(bottom = 6.dp))
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.raised).padding(3.dp)) {
            options.forEachIndexed { i, label ->
                val on = i == selected
                Box(
                    Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (on) c.surface else Color.Transparent)
                        .clickable(role = Role.Tab) { if (!on) onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.material3.Text(label, color = if (on) c.textPrimary else c.textSecondary, fontSize = 14.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}
