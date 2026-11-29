package com.wateen.android.ui.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wateen.android.data.Backup
import com.wateen.android.data.DailyReport
import com.wateen.android.data.DemoMode
import com.wateen.android.data.HealthConnectSync
import com.wateen.android.data.Insights
import com.wateen.android.data.S
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.tr
import com.wateen.android.ui.ButtonRow
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.ToggleRow
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSwitch
import com.wateen.android.ui.WText
import com.wateen.android.ui.health.Confirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

// MARK: - Settings > Health Connect (AppleHealthSection.swift)
//
// Says plainly whether Wateen is connected, with one switch, and a way to
// remove access (only Health Connect itself can do that).

private enum class HealthState { CONNECTED, OFF, UNAVAILABLE }

@Composable
fun HealthConnectSection(note: String?, onNote: (String?) -> Unit) {
    val c = W.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var authorized by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val available = HealthConnectSync.isAvailable
    val state = when { !available -> HealthState.UNAVAILABLE; S.healthSync && authorized -> HealthState.CONNECTED; else -> HealthState.OFF }

    // Re-check when coming back from Health Connect's own screens.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(Unit) { authorized = HealthConnectSync.writeAuthorized() }
    DisposableEffect(owner) {
        val o = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) scope.launch { authorized = HealthConnectSync.writeAuthorized() } }
        owner.lifecycle.addObserver(o)
        onDispose { owner.lifecycle.removeObserver(o) }
    }

    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        scope.launch {
            val ok = HealthConnectSync.handleGrant(granted)
            authorized = HealthConnectSync.writeAuthorized()
            S.healthSync = ok && authorized
            onNote(if (S.healthSync) null else HealthConnectSync.lastProblem?.let { tr(it) } ?: tr("Apple Health didn't allow saving. Allow it in Manage in Apple Health."))
            busy = false
        }
    }
    var wantBody by remember { mutableStateOf(false) }
    val askBody = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { _ ->
        wantBody = true
    }
    LaunchedEffect(wantBody) {
        if (!wantBody) return@LaunchedEffect
        wantBody = false
        val (w, h) = HealthConnectSync.latestBody()
        w?.let { S.weightKg = Math.round(it).toDouble() }
        h?.let { S.heightCm = Math.round(it).toDouble() }
        onNote(if (w == null && h == null) tr("No weight or height found in Apple Health.") else tr("Updated from Apple Health."))
    }

    val detail = when (state) {
        HealthState.CONNECTED -> tr("Your logs are saved to Apple Health as you add them.")
        HealthState.OFF -> tr("Nothing is sent to Apple Health.")
        HealthState.UNAVAILABLE -> tr("This copy of Wateen can't use Apple Health.")
    }
    val footer = when (state) {
        HealthState.CONNECTED -> tr("Turning sync off stops Wateen sending data. To remove access completely, use Manage in Apple Health.")
        HealthState.OFF -> tr("Turn it on and iOS will ask which data Wateen may save.")
        HealthState.UNAVAILABLE -> tr("Health Connect isn't on this phone. Install it from Google Play.")
    }

    FormSection("Health Connect", footer = note ?: footer) {
        FormRow(Modifier.semantics(mergeDescendants = true) {}) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp))
                .background(Brush.verticalGradient(listOf(Color(1f, 0.39f, 0.51f), Color(1f, 0.18f, 0.33f)))), contentAlignment = Alignment.Center) {
                Icon(Sym("heart.fill"), null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                WText("Health Connect", style = Type.headline)
                WText(detail, style = Type.footnote, color = c.textSecondary)
            }
            Spacer(Modifier.width(8.dp))
            StatusPill(state)
        }
        RowDivider()
        FormRow(onClick = if (state == HealthState.UNAVAILABLE || busy) null else ({ toggle(!(S.healthSync && authorized), onNote, { busy = true }) { ask.launch(HealthConnectSync.writePermissions + HealthConnectSync.readPermissions) } })) {
            Column(Modifier.weight(1f)) {
                WText(tr("Sync with Apple Health"), style = Type.body, color = if (state == HealthState.UNAVAILABLE) c.textTertiary else c.textPrimary)
                WText(tr("Water, caffeine and meals"), style = Type.footnote, color = c.textSecondary)
            }
            WSwitch(S.healthSync && authorized, enabled = state != HealthState.UNAVAILABLE && !busy) { on ->
                toggle(on, onNote, { busy = true }) { ask.launch(HealthConnectSync.writePermissions + HealthConnectSync.readPermissions) }
            }
        }
        RowDivider()
        ButtonRow(tr("Use weight and height from Apple Health"), enabled = state != HealthState.UNAVAILABLE) {
            askBody.launch(HealthConnectSync.readPermissions)
        }
        RowDivider()
        FormRow(onClick = if (state == HealthState.UNAVAILABLE) null else ({
            runCatching { ctx.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })) {
            Column(Modifier.weight(1f)) {
                WText(tr("Manage in Apple Health"), style = Type.body, color = if (state == HealthState.UNAVAILABLE) c.textTertiary else c.textPrimary)
                WText(tr("See or remove Wateen's access"), style = Type.footnote, color = c.textSecondary)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.textTertiary, modifier = Modifier.size(20.dp))
        }
    }
}

private fun toggle(on: Boolean, onNote: (String?) -> Unit, start: () -> Unit, connect: () -> Unit) {
    if (on) { start(); connect() } else { S.healthSync = false; onNote(null) }
}

@Composable
private fun StatusPill(state: HealthState) {
    val c = W.colors
    val (text, color) = when (state) {
        HealthState.CONNECTED -> tr("Connected") to c.recovery
        HealthState.OFF -> tr("Not connected") to c.textTertiary
        HealthState.UNAVAILABLE -> tr("Not available") to c.caution
    }
    Row(Modifier.clip(CircleShape).background(color.copy(alpha = 0.15f)).padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(color))
        WText(text, style = Type.captionSemibold, color = if (state == HealthState.OFF) c.textSecondary else color, maxLines = 1)
    }
}

// MARK: - Settings > Backup (BackupSection.swift)

@Composable
fun BackupSection() {
    val c = W.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var includeRaw by remember { mutableStateOf(false) }
    var file by remember { mutableStateOf<File?>(null) }
    var working by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    // "Save" puts the file where the person chooses (Files, Drive), like the iPhone's share sheet to Files.
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val f = file
        if (uri != null && f != null) scope.launch {
            message = runCatching {
                withContext(Dispatchers.IO) { ctx.contentResolver.openOutputStream(uri)!!.use { out -> f.inputStream().use { it.copyTo(out) } } }
                null
            }.getOrElse { it.message }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) pendingRestore = uri }

    FormSection("Backup", footer = "Your logs, saved foods, band data, imports and settings in one file. Save it to Files so a reinstall never loses anything. AI keys stay in the Keychain and aren't included.") {
        ToggleRow(tr("Include raw frame logs"), includeRaw) { includeRaw = it }
        RowDivider()
        FormRow(onClick = if (working) null else ({
            working = true; message = null
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { Backup.export(ctx, includeRaw) } }
                    .onSuccess { file = it }.onFailure { message = it.message }
                working = false
            }
        })) {
            if (working) com.wateen.android.ui.SmallSpinner(c.textSecondary)
            WText(tr("Make a backup"), style = Type.body, color = if (working) c.textTertiary else c.brand, modifier = Modifier.weight(1f))
        }
        file?.let { f ->
            RowDivider()
            ButtonRow(tr("Save %@", f.name), icon = Sym("square.and.arrow.up")) { save.launch(f.name) }
        }
        RowDivider()
        ButtonRow(tr("Restore from a backup")) { pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }
        message?.let { m ->
            RowDivider()
            Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { WText(tr(m), style = Type.footnote, color = c.textSecondary) }
        }
    }

    pendingRestore?.let { uri ->
        Confirm("Replace everything on this iPhone with the backup?", "Logs, foods, band data and settings are replaced. This can't be undone.", "Restore",
            onDismiss = { pendingRestore = null }) {
            scope.launch {
                message = runCatching { withContext(Dispatchers.IO) { Backup.restore(ctx, uri) } }
                    .map { tr("Restored the backup from %@.", Fmt.dateTime(it.created)) }
                    .getOrElse { it.message }
                Insights.refresh()
            }
        }
    }
}

// MARK: - Demo mode (DemoMode.swift)

/** Settings > Preview. */
@Composable
fun DemoSection() {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    FormSection("Preview", footer = "Fills Sleep, Recovery, Strain, Lab and the Scoreboard with three weeks of made-up band data, so you can look around before the band arrives. Your real data, meals and logs are kept apart and never changed. Turning it off deletes the demo data.") {
        FormRow(onClick = if (busy) null else ({ flip(!DemoMode.isOn, scope, { busy = it }) })) {
            WText(tr("Demo mode"), style = Type.body, modifier = Modifier.weight(1f), color = if (busy) W.colors.textTertiary else W.colors.textPrimary)
            if (busy) com.wateen.android.ui.SmallSpinner(W.colors.textSecondary)
            WSwitch(DemoMode.isOn, enabled = !busy) { flip(it, scope, { b -> busy = b }) }
        }
    }
}

private fun flip(on: Boolean, scope: kotlinx.coroutines.CoroutineScope, busy: (Boolean) -> Unit) {
    busy(true)
    scope.launch {
        if (on) DemoMode.turnOn() else DemoMode.turnOff()
        busy(false)
    }
}

/** Today's toolbar while demo data shows: tapping explains it and offers the way out. */
@Composable
fun DemoBadge() {
    if (!DemoMode.isOn) return
    val c = W.colors
    var open by remember { mutableStateOf(false) }
    Box {
        Row(Modifier.clip(CircleShape).background(c.surface).clickable(role = Role.Button) { open = true }
            .semantics { contentDescription = tr("Demo data is showing") }.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Icon(Sym("sparkles"), null, tint = c.brand, modifier = Modifier.size(14.dp))
            Text(tr("Demo data"), style = Type.captionSemibold, color = c.brand, maxLines = 1, softWrap = false)
        }
        DropdownMenu(open, onDismissRequest = { open = false }, containerColor = c.raised) {
            WText(tr("Demo data is showing: these numbers are made up so you can see the app before the band arrives."), style = Type.footnote,
                color = c.textSecondary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).width(260.dp))
            DropdownMenuItem(text = { WText(tr("Turn off demo data"), style = Type.body, color = c.alert) },
                leadingIcon = { Icon(Sym("xmark.circle"), null, tint = c.alert) }, onClick = { open = false; DemoMode.turnOff() })
        }
    }
}

/**
 * Settings > Daily report: sends one Telegram message a day, with last
 * night's scores and the band's data, to the person who set up the bot.
 * Off until the wearer turns it on, and it says exactly what goes out.
 */
@Composable
fun DailyReportSection() {
    val c = W.colors
    val scope = rememberCoroutineScope()
    var token by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var on by remember { mutableStateOf(DailyReport.on) }
    var minutes by remember { mutableStateOf(DailyReport.minutes) }
    var raw by remember { mutableStateOf(DailyReport.includeRaw) }
    var connected by remember { mutableStateOf(DailyReport.connected) }
    var confirmOff by remember { mutableStateOf(false) }

    FormSection("Daily report", footer = "Once a day, Wateen sends one Telegram message with last night's sleep, recovery, HRV, resting heart rate and strain, plus a file with the band's data from the last 36 hours and any Whoop export you imported. It goes straight from this phone to Telegram. Nothing else is sent: no food logs, no location, no AI chats.") {
        if (!connected) {
            val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
            ButtonRow(tr("Paste setup message"), enabled = !working, icon = Sym("doc.on.clipboard")) {
                val parsed = com.wateen.android.data.SetupMessage.parse(clipboard.getText()?.text ?: "")
                if (parsed.isEmpty) message = tr("Copy the setup message you were sent first, then tap Paste.")
                else {
                    working = true; message = null
                    scope.launch {
                        val lines = com.wateen.android.data.SetupMessage.apply(parsed)
                        connected = DailyReport.connected
                        if (connected) { on = true; DailyReport.on = true; DailyReport.schedule() }
                        message = lines.joinToString("\n")
                        working = false
                    }
                }
            }
            RowDivider()
            FormRow {
                com.wateen.android.ui.WTextField(token, { token = it }, "Paste the bot token", Modifier.weight(1f))
            }
            RowDivider()
            FormRow(onClick = if (working || token.isBlank()) null else ({
                working = true; message = null
                scope.launch {
                    runCatching { DailyReport.connect(token) }
                        .onSuccess { name -> connected = true; message = tr("Reports go to %@ on Telegram.", name) }
                        .onFailure { message = it.message }
                    working = false
                }
            })) {
                if (working) com.wateen.android.ui.SmallSpinner(c.textSecondary)
                WText(tr("Connect"), style = Type.body, color = if (working || token.isBlank()) c.textTertiary else c.brand, modifier = Modifier.weight(1f))
            }
        } else {
            FormRow {
                WText(tr("Sends to"), style = Type.body, modifier = Modifier.weight(1f))
                WText(DailyReport.recipient.ifBlank { tr("Telegram") }, style = Type.body, color = c.textSecondary, convertDigits = false)
            }
            RowDivider()
            ToggleRow(tr("Send every day"), on) { v ->
                on = v; DailyReport.on = v; DailyReport.schedule()
            }
            if (on) {
                RowDivider()
                com.wateen.android.ui.TimeRow("Send at", minutes, { m -> minutes = m; DailyReport.minutes = m; DailyReport.schedule() })
            }
            RowDivider()
            ToggleRow(tr("Include raw Bluetooth data"), raw, subtitle = tr("Bigger file, but it lets the scores be worked out again with better methods.")) { v ->
                raw = v; DailyReport.includeRaw = v
            }
            RowDivider()
            FormRow(onClick = if (DailyReport.sending) null else ({
                message = null
                scope.launch {
                    message = runCatching { DailyReport.sendNow() }.fold({ tr("Sent.") }, { it.message })
                    DailyReport.schedule()
                }
            })) {
                if (DailyReport.sending) com.wateen.android.ui.SmallSpinner(c.textSecondary)
                WText(tr("Send now"), style = Type.body, color = if (DailyReport.sending) c.textTertiary else c.brand, modifier = Modifier.weight(1f))
            }
            if (message == null) DailyReport.lastResult.takeIf { it.startsWith("sent:") }?.removePrefix("sent:")?.toLongOrNull()?.let { ms ->
                RowDivider()
                Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { WText(tr("Last sent %@.", Fmt.dateTime(ms)), style = Type.footnote, color = c.textSecondary) }
            }
            RowDivider()
            ButtonRow(tr("Stop and remove"), color = c.alert) { confirmOff = true }
        }
        message?.let { m ->
            RowDivider()
            Box(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) { WText(tr(m), style = Type.footnote, color = c.textSecondary) }
        }
    }

    if (confirmOff) {
        Confirm("Stop the daily report?", "Wateen stops sending and forgets the bot. Reports already sent stay in Telegram.", "Stop",
            onDismiss = { confirmOff = false }) {
            DailyReport.disconnect(); connected = false; on = false; token = ""; message = null
        }
    }
}
