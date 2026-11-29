package com.wateen.android.ui.health

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.wateen.android.ble.BandHub
import com.wateen.android.ble.WhoopBle
import com.wateen.android.data.BandStore
import com.wateen.android.data.Insights
import com.wateen.android.data.Prefs
import com.wateen.android.data.UnlockWindow
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.AICard
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.ClaimChip
import com.wateen.android.ui.ClaimKind
import com.wateen.android.ui.DateTimeRow
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.ButtonRow
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSwitch
import com.wateen.android.ui.WText
import com.wateen.android.ui.WateenSpinner
import com.wateen.core.band.FirmwareVersion
import com.wateen.core.band.LockDetector
import com.wateen.core.band.Replay
import com.wateen.core.band.ReplayResult
import com.wateen.core.time.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Asks for Nearby devices (Bluetooth) permission, then runs [then]. */
@Composable
fun rememberBluetoothAsk(then: () -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { then() }
    return { if (BandHub.ble.hasPermission) then() else launcher.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)) }
}

// MARK: - Band (BandView.swift)
//
// Band status: pair, connection, firmware, battery, data lock, live heart
// rate, sync, and the raw data files for export.

@Composable
fun BandScreen() {
    val c = W.colors
    val band = BandHub.ble
    Screen("Band", glow = GlowStyle.STRAIN) {
        band.problem?.let { p ->
            Card {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Icon(Sym("exclamationmark.triangle.fill"), null, tint = c.caution, modifier = Modifier.size(18.dp))
                    WText(tr(p), style = Type.subheadline)
                }
            }
        }
        (band.phase as? WhoopBle.Phase.Unavailable)?.let { Card { WText(tr(it.reason), style = Type.subheadline) } }
        if (band.isPaired) PairedCards(band) else PairCard(band)
    }
}

@Composable
private fun PairCard(band: WhoopBle) {
    val c = W.colors
    val search = rememberBluetoothAsk { band.startScanning() }
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            CardTitle("Pair your Whoop 5.0", Sym("dot.radiowaves.left.and.right"), c.activity)
            WText(tr("Put the band in pairing mode (blinking blue light) and keep it close to this iPhone."), style = Type.footnote, color = c.textSecondary)
            FoundBands(band)
            SecondaryButton(tr(if (band.phase == WhoopBle.Phase.Scanning) "Searching…" else "Search for bands"), enabled = band.phase != WhoopBle.Phase.Scanning) { search() }
        }
    }
}

/** Bands found while scanning; tap one to pair. */
@Composable
fun FoundBands(band: WhoopBle, onPick: ((String) -> Unit)? = null) {
    val c = W.colors
    for (f in band.found) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { band.connect(f.id); onPick?.invoke(f.id) }.padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Icon(Sym("dot.radiowaves.right"), null, tint = c.activity, modifier = Modifier.size(18.dp))
            WText(f.name, style = Type.subheadlineSemibold, modifier = Modifier.weight(1f))
            WText(tr(if (band.savedID == f.id && band.phase == WhoopBle.Phase.Connecting) "Connecting…" else "Pair"), style = Type.footnoteSemibold, color = c.activity)
        }
    }
}

@Composable
private fun PairedCards(band: WhoopBle) {
    val c = W.colors
    val ctx = LocalContext.current
    val nav = LocalNav.current
    var membershipAsked by remember { mutableStateOf(Prefs.sp.getBoolean("band.membershipAsked", false)) }
    var membershipStart by remember { mutableStateOf(UnlockWindow.membershipStart ?: Date.now()) }
    var confirmErase by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    var storage by remember { mutableStateOf("") }
    fun refreshStorage() { val b = BandStore.totalBytes; storage = if (b == 0L) "" else tr("Using %@.", Fmt.bytes(b)) }
    LaunchedEffect(Unit) { refreshStorage() }
    val reconnect = rememberBluetoothAsk { band.resume() }

    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardTitle("Whoop 5.0", Sym("applewatch.side.right"), c.activity, Modifier.weight(1f))
                StatusDot(band.phase)
            }
            InfoRow("Connection", when (band.phase) {
                WhoopBle.Phase.Connected -> "Connected"
                WhoopBle.Phase.Connecting -> "Waiting for the band"
                WhoopBle.Phase.Scanning -> "Searching"
                WhoopBle.Phase.Idle -> "Not connected"
                is WhoopBle.Phase.Unavailable -> "Bluetooth unavailable"
            })
            InfoRow("Battery", band.battery?.let { Fmt.percent(it) + if (band.charging) "، " + tr("charging") else "" })
            InfoRow("Firmware", band.firmware)
            InfoRow("Serial", band.serialSuffix?.let { tr("ending %@", it) })
            InfoRow("Data", when (band.lock) {
                LockDetector.State.Unknown -> "Checking"
                LockDetector.State.Unlocked -> "History available"
                is LockDetector.State.Locked -> "Live heart rate only"
            })
            if (FirmwareVersion.parse(band.firmware)?.mayNeedToken == true) WText(
                tr("Firmware 50.43 and later may hold back history until the official app has set the band up. Wateen never forges or copies that token. Live heart rate keeps working either way."),
                style = Type.caption, color = c.textTertiary)
        }
    }

    if (!membershipAsked) {
        AICard(title = "Whoop membership") {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                WText(tr("Did you activate the Whoop membership?"), style = Type.subheadlineSemibold)
                WText(tr("While it's active, Wateen should only listen, so the Whoop app scores every night."), style = Type.footnote, color = c.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    PrimaryButton(tr("Yes, keep listening")) {
                        band.benchmark = true; membershipAsked = true; Prefs.sp.edit().putBoolean("band.membershipAsked", true).apply()
                        if (UnlockWindow.membershipStart == null) UnlockWindow.membershipStart = Date(Fmt.startOfDay(System.currentTimeMillis()) / 1000.0)
                        membershipStart = UnlockWindow.membershipStart ?: Date.now()
                    }
                    SecondaryButton(tr("No Whoop app")) { band.benchmark = false; membershipAsked = true; Prefs.sp.edit().putBoolean("band.membershipAsked", true).apply() }
                }
            }
        }
    }

    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    WText(tr("Benchmark mode"), style = Type.subheadlineSemibold)
                    WText(tr("For the Whoop membership month"), style = Type.caption, color = c.textSecondary)
                }
                WSwitch(band.benchmark, tint = c.brand) { band.benchmark = it }
            }
            WText(tr(if (band.benchmark) "Wateen only listens: it records live heart rate next to the Whoop app and sends nothing to the band. It never downloads or clears history, so Whoop scores every night and you can compare. Turn on \"Broadcast Heart Rate\" in the Whoop app so the live stream is available."
                else "Wateen talks to the band itself and downloads history, which removes it from the band. Don't use this while the Whoop app is scoring your nights."),
                style = Type.caption, color = c.textSecondary)
        }
    }

    if (UnlockWindow.membershipStart != null || UnlockWindow.firstUnlocked != null) {
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                CardTitle("Whoop month", Sym("calendar"), c.ai)
                if (UnlockWindow.membershipStart != null) {
                    DateTimeRow("Membership started", membershipStart.millis, {
                        membershipStart = Date(it / 1000.0); UnlockWindow.membershipStart = Date(Fmt.startOfDay(it) / 1000.0)
                    }, withTime = false, inCard = true)
                    val end = UnlockWindow.membershipEnd
                    val left = UnlockWindow.daysLeft(end)
                    if (end != null && left != null) InfoRow("Membership ends", tr(if (left == 1) "%@ · %lld day left" else "%@ · %lld days left", Fmt.date(end), left))
                }
                val wEnd = UnlockWindow.windowEnd
                val wLeft = UnlockWindow.daysLeft(wEnd)
                if (wEnd != null && wLeft != null) {
                    InfoRow("Unlock window", tr(if (wLeft == 1) "about %lld day left" else "about %lld days left", wLeft))
                    InfoRow("Last seen unlocked", UnlockWindow.lastUnlocked?.let { Fmt.dateTime(it) })
                }
                WText(tr("You'll get a reminder the day before and on the last day to sync the Whoop app and export your data. The unlock window is an estimate (about 45 days from when the band first unlocked)."),
                    style = Type.caption, color = c.textTertiary)
            }
        }
    }

    Card {
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = tr("Live heart rate") + ", " + (band.liveBPM?.let { Fmt.bpm(it) } ?: tr("No data yet")) },
            horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.CenterVertically) {
            val pulse = if (band.liveBPM != null && com.wateen.android.ui.Motion.enabled) {
                val t = rememberInfiniteTransition(label = "pulse")
                t.animateFloat(1f, 0.35f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "a").value
            } else 1f
            Icon(Sym("heart.fill"), null, tint = c.heartRate, modifier = Modifier.size(26.dp).alpha(pulse))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                WText(band.liveBPM?.let { Fmt.bpm(it) } ?: "—", style = Type.title2.copy(fontFeatureSettings = "tnum"))
                WText(tr("Live heart rate"), style = Type.caption, color = c.textSecondary)
            }
            ClaimChip(ClaimKind.MEASURED)
        }
    }

    if (band.variant.hasECG) ECGCard { nav.push("ecg") { ECGScreen() } }

    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            CardTitle("Sync", Sym("arrow.triangle.2.circlepath"), c.recovery)
            InfoRow("Status", when (val s = band.sync) {
                WhoopBle.SyncStatus.Idle -> tr("Idle")
                is WhoopBle.SyncStatus.Syncing -> tr("Syncing, %lld seconds saved", s.records)
                is WhoopBle.SyncStatus.Done -> tr("Done, %lld seconds saved", s.records)
                is WhoopBle.SyncStatus.Failed -> s.message
            })
            InfoRow("Last sync", band.lastSync?.let { Fmt.dateTime(it) })
            InfoRow("Nights recorded", (Insights.baseline.nights + if (Insights.night == null) 0 else 1).toString().displayDigits())
            SecondaryButton(tr("Sync now"), enabled = band.phase == WhoopBle.Phase.Connected && !band.benchmark) { band.syncNow() }
        }
    }

    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            CardTitle("Raw data", Sym("doc.zipper"), c.ai)
            WText(tr("Every frame from the band is kept on this iPhone so the algorithms can be checked and improved. Hello replies and console text are never saved, because they hold the serial and session token. %@", storage).trim(),
                style = Type.footnote, color = c.textSecondary)
            SecondaryButton(tr("Export files"), Modifier.fillMaxWidth(), leading = Sym("square.and.arrow.up")) { shareFiles(ctx, BandStore.files) }
            SecondaryButton(tr("Replay a log"), Modifier.fillMaxWidth(), leading = Sym("play.rectangle")) { nav.push("replay") { ReplayScreen() } }
            WText(tr("Erase band data"), style = Type.footnoteSemibold, color = c.alert, modifier = Modifier.clickable(role = Role.Button) { confirmErase = true })
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        SecondaryButton(tr(if (band.phase == WhoopBle.Phase.Connected) "Disconnect" else "Connect")) {
            if (band.phase == WhoopBle.Phase.Connected) band.disconnect() else reconnect()
        }
        Box(Modifier.weight(1f))
        WText(tr("Forget band"), style = Type.subheadlineSemibold, color = c.alert, modifier = Modifier.clickable(role = Role.Button) { confirmForget = true })
    }

    if (confirmErase) Confirm("Erase all band data on this iPhone?", "Nights, baselines and raw files are deleted. This can't be undone.", "Erase",
        onDismiss = { confirmErase = false }) { BandStore.eraseAll(); refreshStorage(); Insights.refresh() }
    if (confirmForget) Confirm("Forget this band?", "Your data stays on this iPhone. To pair again, also forget it in Settings > Bluetooth.", "Forget",
        onDismiss = { confirmForget = false }) { band.forget() }
}

@Composable
private fun InfoRow(label: String, value: String?) {
    val c = W.colors
    Row(verticalAlignment = Alignment.Top) {
        WText(tr(label), style = Type.subheadline, color = c.textSecondary, modifier = Modifier.weight(1f))
        WText(value?.let { tr(it) } ?: "—", style = Type.subheadlineSemibold, color = if (value == null) c.textTertiary else c.textPrimary, align = TextAlign.End,
            modifier = Modifier.weight(1.4f, fill = false))
    }
}

/** A destructive confirmation (confirmationDialog). */
@Composable
fun Confirm(title: String, message: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val c = W.colors
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = c.surface,
        title = { WText(tr(title), style = Type.headline) },
        text = { WText(tr(message), style = Type.subheadline, color = c.textSecondary) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { WText(tr(action), color = c.alert, style = Type.headline) } },
        dismissButton = { TextButton(onClick = onDismiss) { WText(tr("Cancel"), color = c.brand) } },
    )
}

/** Shares files through the system share sheet (ShareLink). */
fun shareFiles(ctx: Context, files: List<File>) {
    if (files.isEmpty()) return
    val auth = ctx.packageName + ".files"
    val uris = ArrayList(files.mapNotNull { runCatching { FileProvider.getUriForFile(ctx, auth, it) }.getOrNull() })
    val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    send.type = "application/octet-stream"
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

// MARK: - Replay (ReplayView.swift)

/** Runs a recorded log through the decoders and shows what came out. Nothing is sent and nothing is saved. */
@Composable
fun ReplayScreen() {
    val c = W.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<ReplayResult?>(null) }
    var name by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun run(label: String, read: () -> ByteArray) {
        busy = true; result = null; name = label
        scope.launch { val r = withContext(Dispatchers.Default) { Replay.run(runCatching(read).getOrDefault(ByteArray(0))) }; result = r; busy = false }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri?.let { u -> run(u.lastPathSegment?.substringAfterLast('/') ?: "log") { ctx.contentResolver.openInputStream(u)!!.use { it.readBytes() } } }
    }
    val own = BandStore.files.filter { it.name.startsWith("raw-") }
    FormScreen("Replay a log") {
        FormSection(footer = "Plays a recorded log through the same decoders the app uses, to check them. Nothing is sent to the band, and nothing is saved.") {
            ButtonRow(tr("Choose a log file"), icon = Sym("doc.badge.plus")) { pick.launch(arrayOf("*/*")) }
        }
        if (own.isNotEmpty()) FormSection(header = "This iPhone's logs") {
            own.forEachIndexed { i, f ->
                ButtonRow(f.name) { run(f.name) { f.readBytes() } }
                if (i < own.lastIndex) RowDivider()
            }
        }
        if (busy) FormSection {
            Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                WateenSpinner(18.dp); WText(tr("Replaying…"), style = Type.body, color = c.textSecondary)
            }
        }
        result?.let { r ->
            FormSection(header = name) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (line in r.summary) WText(line, style = Type.footnote.copy(fontFeatureSettings = "tnum"))
                    val f = r.first; val l = r.last
                    if (f != null && l != null) WText(tr("%@ to %@", Fmt.dateTime(f), Fmt.time(l)), style = Type.footnote, color = c.textSecondary)
                }
            }
        }
    }
}
