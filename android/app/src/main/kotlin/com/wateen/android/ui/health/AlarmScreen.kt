package com.wateen.android.ui.health

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wateen.android.alarm.BandAlarmSync
import com.wateen.android.alarm.PhoneAlarm
import com.wateen.android.ble.BandError
import com.wateen.android.ble.BandHub
import com.wateen.android.data.AlarmStrength
import com.wateen.android.data.Reminders
import com.wateen.android.data.S
import com.wateen.android.data.rememberNotificationAsk
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.tr
import com.wateen.android.ui.Card
import com.wateen.android.ui.CardTitle
import com.wateen.android.ui.GlowStyle
import com.wateen.android.ui.PendingNote
import com.wateen.android.ui.Screen
import com.wateen.android.ui.SecondaryButton
import com.wateen.android.ui.SectionHeader
import com.wateen.android.ui.Segmented
import com.wateen.android.ui.Spacing
import com.wateen.android.ui.Sym
import com.wateen.android.ui.TimeWheelPicker
import com.wateen.android.ui.Type
import com.wateen.android.ui.W
import com.wateen.android.ui.WSwitch
import com.wateen.android.ui.WText
import com.wateen.core.band.BandCommand
import com.wateen.core.time.Date
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle

// MARK: - Band alarm (AlarmView.swift)
//
// A silent wake alarm that vibrates the Whoop on the wrist. The band stores the
// next occurrence itself, so it fires even if the phone is away; the band
// clears it after firing, so Wateen arms the next one on each sync.

@Composable
fun AlarmScreen() {
    val c = W.colors
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var status by remember { mutableStateOf<String?>(null) }
    var phoneStatus by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var phoneJob by remember { mutableStateOf<Job?>(null) }
    val askNotify = rememberNotificationAsk { }

    fun arm() { scope.launch { status = BandAlarmSync.apply() } }
    // One sync at a time, after taps settle.
    fun armPhone() { phoneJob?.cancel(); phoneJob = scope.launch { delay(400); phoneStatus = PhoneAlarm.sync() } }

    // Changes from the controls below re-arm, like the iPhone's onChange handlers.
    var first by remember { mutableStateOf(true) }
    LaunchedEffect(S.alarmOn, S.alarmMinutes, S.alarmDays, S.alarmStrengthRaw) { if (!first) { arm(); Reminders.syncWindDown() } }
    LaunchedEffect(S.phoneAlarmOn, S.breathCheck, S.alarmMinutes, S.alarmDays) { if (!first) armPhone(); first = false }

    Screen("Alarm", glow = GlowStyle.SLEEP) {
        WText(tr("A silent alarm on your wrist. Only you feel it."), style = Type.footnoteSemibold, color = c.textSecondary)

        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CardTitle("Wake up", Sym("alarm.fill"), c.sleep, Modifier.weight(1f))
                    Box(Modifier.semantics { contentDescription = tr("Band alarm on") }) { WSwitch(S.alarmOn, tint = c.sleep) { S.alarmOn = it } }
                }
                TimeWheelPicker(S.alarmMinutes, { S.alarmMinutes = it },
                    Modifier.fillMaxWidth().alpha(if (S.alarmOn || S.phoneAlarmOn) 1f else 0.45f).semantics { contentDescription = tr("Time") })
                WText(nextLine(), style = Type.footnote, color = c.textSecondary)
            }
        }

        SectionHeader("Repeat")
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            // Saudi week: Sunday first (Calendar.firstWeekday = 1 on the iPhone).
            for (day in 1..7) {
                val on = S.alarmDays and (1 shl day) != 0
                val dow = DayOfWeek.of(if (day == 1) 7 else day - 1)
                val bg by animateColorAsState(if (on) c.sleep else c.raised, label = "day")
                Box(Modifier.weight(1f).heightIn(min = 40.dp).clip(CircleShape).background(bg)
                    .clickable(role = Role.Checkbox) { S.alarmDays = S.alarmDays xor (1 shl day); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    .semantics { selected = on; contentDescription = dow.getDisplayName(TextStyle.FULL, Fmt.locale) },
                    contentAlignment = Alignment.Center) {
                    WText(dow.getDisplayName(TextStyle.NARROW, Fmt.locale), style = Type.subheadlineSemibold, color = if (on) c.onInk else c.textPrimary)
                }
            }
        }
        WText(tr(if (S.alarmDays == 0) "No days picked: it rings once." else "Wateen re-arms the band for each picked day."),
            style = Type.caption, color = c.textTertiary)

        SectionHeader("Vibration")
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Segmented(AlarmStrength.entries.map { tr(it.title) }, AlarmStrength.of(S.alarmStrengthRaw).ordinal) { S.alarmStrengthRaw = AlarmStrength.entries[it].raw }
                SecondaryButton(tr(if (testing) "Buzzing…" else "Test on band"), Modifier.fillMaxWidth(), enabled = !testing, leading = Sym("waveform")) {
                    testing = true
                    scope.launch {
                        status = try {
                            BandHub.ble.send(BandCommand.RunHaptics(AlarmStrength.of(S.alarmStrengthRaw).pattern)); "Sent to the band."
                        } catch (e: BandError.NotConnected) { "Pair the band to feel a test buzz." } catch (e: Throwable) { BandAlarmSync.message(e) }
                        testing = false
                    }
                }
                status?.let { WText(tr(it), style = Type.footnote, color = c.textSecondary) }
            }
        }

        SectionHeader("iPhone alarm")
        Card {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Icon(Sym("iphone.radiowaves.left.and.right"), null, tint = c.brand, modifier = Modifier.padding(end = 8.dp))
                    WText(tr("Also ring the iPhone"), style = Type.subheadlineSemibold, modifier = Modifier.weight(1f))
                    WSwitch(S.phoneAlarmOn, tint = c.sleep) { S.phoneAlarmOn = it; if (it) askNotify() }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        WText(tr("Breathing check to stop"), style = Type.subheadlineSemibold, color = if (S.phoneAlarmOn) c.textPrimary else c.textTertiary)
                        WText(tr("Three slow breaths in Wateen. Until then it rings again every 3 minutes."), style = Type.caption, color = c.textSecondary)
                    }
                    WSwitch(S.breathCheck, enabled = S.phoneAlarmOn, tint = c.sleep) { S.breathCheck = it }
                }
                phoneStatus?.let { WText(tr(it), style = Type.footnote, color = c.textSecondary) }
                WText(tr("Try the breathing check"), style = Type.footnoteSemibold, color = c.brand,
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(role = Role.Button) { S.pendingBreathCheck = true }.padding(vertical = 4.dp))
            }
        }

        PendingNote("The band holds the alarm itself, so it goes off even if your phone is in another room. It needs the band paired, which comes with the Bluetooth layer.")
    }
}

private fun nextLine(): String {
    if (!S.alarmOn && !S.phoneAlarmOn) return tr("Off")
    val next = BandAlarmSync.alarm().nextOccurrence(Date.now()) ?: return "—"
    val mins = ((next.millis - System.currentTimeMillis()) / 60_000).toDouble()
    return tr("Rings %@, in %@", Fmt.pattern(next, "EEEE h:mm a", "EEEE h:mm a"), Fmt.duration(mins))
}
