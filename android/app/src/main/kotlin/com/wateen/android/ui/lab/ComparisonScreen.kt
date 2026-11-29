package com.wateen.android.ui.lab

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wateen.android.data.BandStore
import com.wateen.android.data.S
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.tr
import com.wateen.android.ui.ContentRow
import com.wateen.android.ui.FormScreen
import com.wateen.android.ui.FormSection
import com.wateen.android.ui.LocalNav
import com.wateen.android.ui.NavRow
import com.wateen.android.ui.RowDivider
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WText
import com.wateen.android.ui.importer.WhoopImportScreen
import com.wateen.core.analytics.CompareRow
import com.wateen.core.analytics.MetricAgreement
import com.wateen.core.analytics.RecoveryHistory
import com.wateen.core.analytics.WhoopComparison
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

// MARK: - Wateen vs Whoop (ComparisonView.swift)
//
// Wateen's numbers next to Whoop's, day by day, for the membership month.
// Whoop's side comes from a Whoop data export (Settings > Import from Whoop).

@Composable
fun ComparisonScreen() {
    val c = W.colors
    val nav = LocalNav.current
    var rows by remember { mutableStateOf<List<CompareRow>>(emptyList()) }
    var agreement by remember { mutableStateOf<List<MetricAgreement>>(emptyList()) }
    var hasImport by remember { mutableStateOf(false) }
    LaunchedEffect(BandStore.importStamp) {
        withContext(Dispatchers.Default) {
            val imported = BandStore.savedImport()
            hasImport = imported != null
            if (imported == null) return@withContext
            val nights = BandStore.nights()
            // Wateen's own recovery: scored only on nights it measured.
            val own = RecoveryHistory.scores(nights, S.sleepNeed).filter { it.night.source == null }.map { it.night.outOfBed to it.score.score }
            val r = WhoopComparison.rows(imported.days, nights, own, BandStore.days())
            rows = r; agreement = WhoopComparison.agreement(r)
        }
    }

    FormScreen("Wateen vs Whoop") {
        FormSection {
            ContentRow {
                WText(tr("During your Whoop month both apps read the same nights. Export your data from Whoop, import it here, and see how close Wateen gets. Differences help tune the algorithms."),
                    style = Type.footnote, color = c.textSecondary)
            }
            if (!hasImport) { RowDivider(); NavRow("Import from Whoop") { nav.push("whoopImport") { WhoopImportScreen() } } }
        }
        if (hasImport && rows.isEmpty()) FormSection {
            ContentRow {
                WText(tr("No days to compare yet. You need nights that Wateen measured itself on the same days as the Whoop export. Export from Whoop again near the end of the month."),
                    style = Type.footnote, color = c.textSecondary)
            }
        }
        if (agreement.isNotEmpty()) FormSection("How close") {
            agreement.forEachIndexed { i, a ->
                if (i > 0) RowDivider()
                ContentRow(Modifier.semantics(mergeDescendants = true) {}) { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row {
                        WText(tr(a.metric), style = Type.subheadlineSemibold, modifier = Modifier.weight(1f))
                        WText(tr(if (a.pairs == 1) "%lld day" else "%lld days", a.pairs), style = Type.caption, color = c.textSecondary)
                    }
                    WText(detail(a), style = Type.caption.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                } }
            }
        }
        if (rows.isNotEmpty()) FormSection("Day by day (Whoop / Wateen)") {
            rows.forEachIndexed { i, r ->
                if (i > 0) RowDivider()
                ContentRow(Modifier.semantics(mergeDescendants = true) {}) { Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    WText(Fmt.weekdayDayMonth(r.day.millis), style = Type.subheadlineSemibold)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Pair("Recovery", r.whoop.recovery, r.wateen.recovery) { Fmt.percent(it) }
                        Pair("HRV", r.whoop.hrv, r.wateen.hrv) { Fmt.ms(it) }
                        Pair("Resting HR", r.whoop.restingHR, r.wateen.restingHR) { Fmt.bpm(it) }
                        Pair("Sleep", r.whoop.sleepHours, r.wateen.sleepHours) { Fmt.durationHours(it) }
                        Pair("Strain", r.whoop.strain, r.wateen.strain) { Fmt.decimal(it) }
                    }
                } }
            }
        }
    }
}

@Composable
private fun Pair(name: String, a: Double?, b: Double?, fmt: (Double) -> String) {
    if (a == null && b == null) return
    val c = W.colors
    val style = Type.caption.copy(fontFeatureSettings = "tnum")
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        WText(tr(name), style = style, color = c.textSecondary, modifier = Modifier.width(78.dp))
        WText(a?.let(fmt) ?: "—", style = style, modifier = Modifier.width(64.dp))
        WText(b?.let(fmt) ?: "—", style = style, color = c.ai)
    }
}

private fun detail(a: MetricAgreement): String {
    val unit = if (a.unit.isEmpty()) "" else " " + tr(a.unit)
    val mean: String; val spread: String
    if (a.unit == "h") {
        mean = (if (a.meanDiff >= 0) "+" else "−") + Fmt.durationHours(abs(a.meanDiff))
        spread = Fmt.durationHours(a.meanAbsDiff)
    } else {
        mean = Fmt.signed(a.meanDiff) + unit
        spread = Fmt.decimal(a.meanAbsDiff) + unit
    }
    var s = tr("Wateen reads %@ on average, typically %@ apart", mean, spread)
    a.correlation?.let { s += " · " + tr("r = %@", Fmt.decimal(it, 2)) }
    return s
}
