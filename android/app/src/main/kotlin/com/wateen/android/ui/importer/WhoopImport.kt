package com.wateen.android.ui.importer

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.wateen.android.ble.BandHub
import com.wateen.android.data.BandStore
import com.wateen.android.data.DemoMode
import com.wateen.android.data.Insights
import com.wateen.android.data.Prefs
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.displayDigits
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.android.ui.health.Confirm
import com.wateen.core.importer.WhoopExport
import com.wateen.core.importer.WhoopImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

// MARK: - Import from Whoop (WhoopImportView.swift)
//
// Moving from the Whoop app: read its data export (the ZIP, or the CSVs inside
// it) from Files. Nothing logs in to Whoop.

object WhoopImporter {
    class NotZip : Exception("zip")

    fun read(ctx: Context, uris: List<Uri>): WhoopImport {
        val files = LinkedHashMap<String, ByteArray>()
        for (uri in uris) {
            val name = displayName(ctx, uri)
            val bytes = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: continue
            val isZip = name.endsWith(".zip", true) || (bytes.size > 3 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte())
            if (isZip) {
                try {
                    ZipInputStream(bytes.inputStream()).use { zip ->
                        while (true) {
                            val e = zip.nextEntry ?: break
                            if (!e.isDirectory && e.name.endsWith(".csv", true)) files.putIfAbsent(e.name, zip.readBytes())
                        }
                    }
                } catch (e: ZipException) { throw NotZip() }
            } else files[name] = bytes
        }
        return WhoopExport.parse(files)
    }

    private fun displayName(ctx: Context, uri: Uri): String =
        ctx.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        } ?: uri.lastPathSegment ?: "file"
}

@Composable
fun WhoopImportPanel(compact: Boolean = false) {
    val c = W.colors
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var working by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf(BandStore.savedImport()) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        working = true
        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) { WhoopImporter.read(ctx, uris).also { BandStore.saveImport(it) } }
                result = data
                // A Whoop user: listen-only by default during the membership.
                if (!Prefs.sp.contains("band.benchmark")) BandHub.ble.benchmark = true
                Insights.refresh()
            } catch (e: Throwable) {
                error = if (e is WhoopExport.NoWhoopFiles || e is WhoopImporter.NotZip)
                    "That doesn't look like a Whoop export. Choose the ZIP Whoop emailed you, or the CSV files inside it."
                else tr("Couldn't read it: %@", e.message ?: e.toString())
            }
            working = false
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        val r = result
        if (r != null) Summary(r) else if (!compact) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Step(1, "In the Whoop app, find Data Export in the app settings and request your data.")
                Step(2, "Whoop emails you a ZIP file. Save it to Files.")
                Step(3, "Choose that ZIP here. Wateen reads it on this iPhone; nothing is sent anywhere.")
            }
        }

        // An import made in demo mode would land in the demo store and be deleted with it.
        SecondaryButton(tr(if (working) "Reading your export…" else if (r == null) "Choose the Whoop export" else "Import a newer export"),
            Modifier.fillMaxWidth(), enabled = !working && !DemoMode.isOn, leading = Sym("square.and.arrow.down")) {
            error = null
            pick.launch(arrayOf("application/zip", "application/x-zip-compressed", "text/csv", "text/comma-separated-values", "application/octet-stream"))
        }
        if (DemoMode.isOn) WText(tr("Turn off Demo mode in Settings to import your own."), style = Type.footnote, color = c.textSecondary)

        error?.let {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Sym("exclamationmark.triangle.fill"), null, tint = c.alert, modifier = Modifier.size(16.dp))
                WText(tr(it), style = Type.footnoteSemibold, color = c.alert)
            }
        }

        if (r != null && !compact) {
            WText(tr("Remove imported data"), style = Type.footnoteSemibold, color = c.alert,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { confirmRemove = true }.padding(vertical = 4.dp))
        }
    }

    if (confirmRemove) Confirm("Remove the imported Whoop data?", "Nights measured by your band stay.", "Remove", onDismiss = { confirmRemove = false }) {
        BandStore.removeImport()
        result = null
        Insights.refresh()
    }
}

@Composable
private fun Step(n: Int, text: String) {
    val c = W.colors
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(c.ink), contentAlignment = Alignment.Center) {
            WText(n.toString().displayDigits(), style = Type.footnoteSemibold.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), color = c.onInk)
        }
        WText(tr(text), style = Type.subheadline)
    }
}

@Composable
private fun Summary(r: WhoopImport) {
    val c = W.colors
    val nights = r.nights
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Sym("checkmark.circle.fill"), null, tint = c.recovery, modifier = Modifier.size(18.dp))
            WText(tr("Whoop data imported"), style = Type.subheadlineSemibold, color = c.recovery)
        }
        val a = r.first; val b = r.last
        if (a != null && b != null) WText(tr("%lld days from %@ to %@, %lld nights and %lld workouts.", r.days.size, Fmt.date(a), Fmt.date(b), nights.size, r.workouts.size),
            style = Type.footnote, color = c.textSecondary)
        WText(tr(if (nights.count { it.rmssd != null && it.restingHR != null } >= 3)
            "Your recent nights set your starting baseline, so recovery works from your first night with the band."
        else "Not enough nights with HRV and resting heart rate to set a baseline yet."), style = Type.footnote, color = c.textSecondary)
    }
}

/** Settings > Import from Whoop. */
@Composable
fun WhoopImportScreen() = Screen("Import from Whoop", glow = GlowStyle.SLEEP) {
    WText(tr("Bring your history from the Whoop app: recovery, sleep, HRV, resting heart rate, strain and workouts. Imported data is marked as Whoop's, and Wateen uses it as your starting baseline."),
        style = Type.footnoteSemibold, color = W.colors.textSecondary)
    Card { WhoopImportPanel() }
}
