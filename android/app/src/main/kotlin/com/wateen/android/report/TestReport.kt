package com.wateen.android.report

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.wateen.android.BuildConfig
import com.wateen.android.ble.BandTestState
import com.wateen.android.ble.BandTester
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One text file the tester can send by WhatsApp or email: phone, app, band
 * info, each test step, the log and the raw Bluetooth frames. Never the full
 * serial, the band's Bluetooth address, the hello reply or a location.
 */
object TestReport {
    fun build(context: Context, tester: BandTester, s: BandTestState, batteryUnrestricted: Boolean): String = buildString {
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.US).format(Date())
        appendLine("Wateen Android band test report")
        appendLine("Created: $now")
        appendLine("App: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
        appendLine("Mode: ${listOf("0 listen only", "1 band info", "2 history peek")[s.mode]}")
        appendLine("Battery use unrestricted: $batteryUnrestricted")
        appendLine()
        appendLine("Band")
        appendLine("  Name: ${s.bandName ?: "-"}")
        appendLine("  Type: ${s.variant.displayName} (${s.evidence.joinToString().ifEmpty { "no signals yet" }})")
        appendLine("  Model: ${s.model ?: "-"}")
        appendLine("  Firmware: ${s.firmware ?: "-"}")
        appendLine("  Hardware: ${s.hardware ?: "-"}")
        appendLine("  Serial ends: ${s.serialSuffix ?: "-"}")
        appendLine("  Battery: ${s.battery?.let { "%.1f%%".format(Locale.US, it) } ?: "-"}${if (s.charging) " (charging)" else ""}")
        appendLine()
        appendLine("Steps")
        appendLine("  Found: ${s.bandName != null}  Connected: ${s.phase}  Info read: ${s.infoRead}")
        appendLine("  Live HR: ${s.liveBpm ?: "-"} via ${s.liveSource ?: "-"}")
        appendLine("  Whoop frames: ${s.whoopFrames}  by type: ${s.framesByType.toSortedMap()}")
        appendLine("  Hello sent: ${s.helloSent}  answered: ${s.helloAnswered}")
        appendLine("  History asked: ${s.historyAsked}  frames: ${s.historyFrames}  chunk ended: ${s.historyChunkEnded}  timed out: ${s.historyTimedOut}")
        appendLine("  Pairing problem: ${s.authProblem}")
        appendLine()
        appendLine("Log")
        tester.log.forEach { appendLine("  $it") }
        appendLine()
        appendLine("Raw frames (channel, time, hex)")
        tester.raw.forEach { appendLine("  $it") }
    }

    fun share(context: Context, text: String, title: String) {
        val dir = File(context.cacheDir, "reports").apply { mkdirs() }
        val name = "wateen-band-test-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".txt"
        val file = File(dir, name).apply { writeText(text) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, title))
    }
}
