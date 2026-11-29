package com.wateen.android.ui.importer

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.health.connect.client.PermissionController
import com.wateen.android.data.BandStore
import com.wateen.android.data.DemoMode
import com.wateen.android.data.HealthConnectSync
import com.wateen.android.data.HealthImport
import com.wateen.android.data.Insights
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.ButtonRow
import com.wateen.android.ui.FormRow
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.android.ui.health.Confirm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// MARK: - Settings > Import from Health Connect (AppleHealthImportView.swift)
//
// On the iPhone this reads the Health app's export file. On Android, Health
// Connect is readable directly, so Wateen asks for sleep and resting heart
// rate and reads them on the phone; nothing is sent anywhere.

@Composable
fun HealthConnectImportScreen() {
    val c = W.colors
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<HealthImport?>(BandStore.savedHealthImport()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }

    fun read() {
        working = true; error = null
        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) { HealthConnectSync.readHistory().also { BandStore.saveHealthImport(it) } }
                result = data
                Insights.refresh()
                if (data.nights.isEmpty()) error = "Health Connect has no sleep yet. Apps like Samsung Health or Whoop write it there."
            } catch (e: Throwable) {
                error = tr("Couldn't read it: %@", e.message ?: e.toString())
            }
            working = false
        }
    }

    val ask = rememberLauncherForActivityResult(PermissionController.createRequestPermissionResultContract()) { granted ->
        if (granted.containsAll(HealthConnectSync.importPermissions)) read()
        else error = "Allow Sleep and Resting heart rate for Wateen in Health Connect to import."
    }

    FormScreen("Import from Apple Health") {
        FormSection {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Step(1, "Make sure Samsung Health, Whoop or your other apps share sleep with Health Connect.")
                Step(2, "Tap below and allow Sleep and Resting heart rate.")
                Step(3, "Wateen reads them on this iPhone; nothing is sent anywhere.")
            }
        }
        FormSection(footerContent = when {
            DemoMode.isOn -> ({ WText(tr("Turn off Demo mode in Settings to import your own."), style = Type.footnote, color = c.textSecondary) })
            !HealthConnectSync.isAvailable -> ({ WText(tr("Health Connect isn't on this phone. Install it from Google Play."), style = Type.footnote, color = c.textSecondary) })
            error != null -> ({
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Sym("exclamationmark.triangle.fill"), null, tint = c.alert, modifier = Modifier.size(16.dp))
                    WText(tr(error!!), style = Type.footnoteSemibold, color = c.alert)
                }
            })
            else -> null
        }) {
            FormRow(onClick = if (working || DemoMode.isOn || !HealthConnectSync.isAvailable) null else ({
                scope.launch {
                    val have = runCatching { HealthConnectSync.grantedPermissions() }.getOrDefault(emptySet())
                    if (have.containsAll(HealthConnectSync.importPermissions)) read() else ask.launch(HealthConnectSync.importRequest)
                }
            })) {
                if (working) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = c.textSecondary)
                val enabled = !working && !DemoMode.isOn && HealthConnectSync.isAvailable
                WText(tr(if (working) "Reading Health Connect…" else if (result == null) "Import from Apple Health" else "Import again"),
                    style = Type.body, color = if (enabled) c.brand else c.textTertiary, modifier = Modifier.weight(1f))
            }
        }
        result?.let { r ->
            FormSection("Imported") {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    val a = r.first; val b = r.last
                    if (a != null && b != null) WText(tr("%lld days from %@ to %@, %lld nights of sleep.", r.days.size, Fmt.date(a), Fmt.date(b), r.nights.size), style = Type.footnote)
                    WText(tr("Sleep nights fill your history where the band and Whoop have none, and don't set your recovery baseline."), style = Type.footnote, color = c.textSecondary)
                }
                RowDivider()
                ButtonRow(tr("Remove imported Health data"), color = c.alert) { confirmRemove = true }
            }
        }
    }

    if (confirmRemove) Confirm("Remove the imported Health data?", "Nights measured by your band, and Whoop's, stay.", "Remove", onDismiss = { confirmRemove = false }) {
        BandStore.removeHealthImport(); result = null; Insights.refresh()
    }
}

@Composable
private fun Step(n: Int, text: String) {
    val c = W.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(c.ink), contentAlignment = Alignment.Center) {
            WText(n.toString().displayDigits(), style = Type.footnoteSemibold.copy(fontWeight = FontWeight.Bold), color = c.onInk)
        }
        WText(tr(text), style = Type.subheadline)
    }
}
