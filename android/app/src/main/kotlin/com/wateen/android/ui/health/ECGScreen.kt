package com.wateen.android.ui.health

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.wateen.android.ble.BandHub
import com.wateen.android.ble.WhoopBle
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.PrimaryButton
import com.wateen.android.ui.Screen
import com.wateen.android.ui.Segmented
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.core.band.ECGOutcome
import com.wateen.core.band.ECGWrist
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// MARK: - ECG (Whoop MG only)
//
// One 30-second reading from the MG clasp, drawn live. Wateen only turns on the
// band's live trace: nothing is written to the band's history, so the Whoop
// app's data stays as it was. The decoding comes from public protocol notes
// and hasn't been checked on a real MG yet, so the screen says what happened
// plainly and never labels a rhythm.

/** The Band screen's entry card, shown only for a Whoop MG. */
@Composable
fun ECGCard(onOpen: () -> Unit) {
    val c = W.colors
    Card {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            CardTitle("ECG", Sym("waveform.path.ecg"), c.heartRate)
            WText(tr("Take a 30-second ECG with your Whoop MG."), style = Type.footnote, color = c.textSecondary)
            SecondaryButton(tr("Take an ECG"), Modifier.fillMaxWidth(), leading = Sym("waveform.path.ecg")) { onOpen() }
        }
    }
}

@Composable
fun ECGScreen() {
    val c = W.colors
    val band = BandHub.ble
    val scope = rememberCoroutineScope()
    var wrist by remember { mutableStateOf(ECGWrist.LEFT) }
    var seconds by remember { mutableStateOf(0) }
    val running = band.ecgRunning
    val connected = band.phase == WhoopBle.Phase.Connected

    // A reading lasts 30 seconds, then stops itself.
    LaunchedEffect(running) {
        seconds = 0
        while (band.ecgRunning && seconds < 30) { delay(1_000); seconds++ }
        if (band.ecgRunning) band.stopECG()
    }
    // Leaving the screen ends the reading.
    DisposableEffect(Unit) { onDispose { if (band.ecgRunning) scope.launch { band.stopECG() } } }

    Screen("ECG", glow = GlowStyle.STRAIN) {
        if (!band.variant.hasECG) {
            Card { WText(tr("ECG needs a Whoop MG. This band is a Whoop 5.0, or Wateen hasn't recognised it yet."), style = Type.subheadline) }
            return@Screen
        }
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                CardTitle("How to take it", Sym("waveform.path.ecg"), c.heartRate)
                WText(tr("Sit still and rest your arm on a table. Touch the band's clasp with a finger of your other hand and hold it there for 30 seconds."), style = Type.subheadline)
                WText(tr("Which wrist is the band on?"), style = Type.footnoteSemibold, color = c.textSecondary)
                Segmented(listOf(tr("Left"), tr("Right")), if (wrist == ECGWrist.LEFT) 0 else 1, Modifier.fillMaxWidth()) {
                    if (!running) wrist = if (it == 0) ECGWrist.LEFT else ECGWrist.RIGHT
                }
            }
        }

        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    WText(status(band, running, seconds), style = Type.headline, modifier = Modifier.weight(1f))
                    if (running) WText(tr("%lld s", 30 - seconds), style = Type.headline.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                }
                Trace(band.ecgWave)
                if (running) SecondaryButton(tr("Stop"), Modifier.fillMaxWidth()) { scope.launch { band.stopECG() } }
                else PrimaryButton(tr("Start ECG"), Modifier.fillMaxWidth(), enabled = connected) { scope.launch { band.startECG(wrist) } }
                if (!connected) WText(tr("Connect the band first: open Wateen near it and wait for Connected."), style = Type.footnote, color = c.textSecondary)
            }
        }

        Card {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                Icon(Sym("exclamationmark.triangle.fill"), null, tint = c.caution, modifier = Modifier.size(18.dp))
                WText(tr("Wateen is not a medical device. It shows the raw trace from the band and can't tell you whether your rhythm is normal. If you have chest pain, fainting or a racing heartbeat, see a doctor or call 997."),
                    style = Type.footnote, color = c.textSecondary)
            }
        }
    }
}

private fun status(band: WhoopBle, running: Boolean, seconds: Int): String = when (val o = band.ecgOutcome) {
    null -> tr(if (running) "Starting…" else "Ready")
    ECGOutcome.NotMG -> tr("ECG needs a Whoop MG.")
    ECGOutcome.NotReady -> tr("The band didn't answer. Keep it close and try again.")
    ECGOutcome.WristRefused, ECGOutcome.StartRefused -> tr("The band said no. Close the Whoop app and try again.")
    ECGOutcome.AcknowledgedNoData -> tr(if (seconds < 5) "Starting…" else "Waiting for the trace. Keep your finger on the clasp.")
    is ECGOutcome.Receiving -> tr(if (band.ecgFinger) "Recording. Hold still." else "Touch the clasp with your finger.")
    is ECGOutcome.Stopped -> tr(if (o.records > 0) "Done. Your trace is above." else "No trace came from the band.")
}

/** The trace, newest on the right, always left to right (time runs left to right in both languages). */
@Composable
private fun Trace(samples: List<Int>) {
    val c = W.colors
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Canvas(Modifier.fillMaxWidth().height(160.dp).semantics { contentDescription = tr("ECG trace") }) {
            // Faint grid like ECG paper.
            val step = size.height / 8
            var y = 0f
            while (y <= size.height) { drawLine(c.separator, Offset(0f, y), Offset(size.width, y), 1f); y += step }
            var x = 0f
            while (x <= size.width) { drawLine(c.separator, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            val shown = samples.takeLast(600)
            if (shown.size < 2) return@Canvas
            val lo = shown.min().toFloat(); val hi = shown.max().toFloat()
            val span = (hi - lo).takeIf { it > 0f } ?: 1f
            val dx = size.width / (600 - 1)
            val start = size.width - dx * (shown.size - 1)
            val path = Path()
            shown.forEachIndexed { i, v ->
                val px = start + i * dx
                val py = size.height * 0.9f - (v - lo) / span * size.height * 0.8f
                if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
            }
            drawPath(path, c.heartRate, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}
