package com.wateen.app.friends

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import com.wateen.app.MainActivity
import com.wateen.app.R
import com.wateen.app.WateenApp
import com.wateen.app.design.*
import com.wateen.app.pages.Rule
import com.wateen.app.pages.number
import com.wateen.shared.friends.*
import com.wateen.shared.health.Today
import com.wateen.shared.health.Vital
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import com.wateen.shared.time.roundedInt

// Asleep or awake, and alerts about a friend's health (FriendAlerts.swift): what is off, how it is said, and the phone's own look for news.

object Alerts {
    /** What is off this morning, by the Health monitor's own ranges. Only from a night the band measured, and only once it is over: half a night reads differently. */
    fun of(t: Today, now: Moment, hideRecovery: Boolean, cal: Cal = Cal()): List<FriendAlert> {
        val n = t.night?.takeIf { !it.isImported && !it.lowQuality && cal.sameDay(it.outOfBed, now) && now.since(it.outOfBed) >= 30 * 60 && t.asleepNow?.asleep != true } ?: return emptyList()
        val day = FriendNumbers.key(n.outOfBed); val out = mutableListOf<FriendAlert>()
        for (kind in Vital.Kind.entries) {
            val has = when (kind) { Vital.Kind.BREATHING -> n.respiratoryRate; Vital.Kind.RESTING_HR -> n.restingHR; Vital.Kind.HRV -> n.rmssd; Vital.Kind.SKIN_TEMP -> n.skinTemp }
            if (has == null) continue
            val v = Vital.of(kind, t.nights, now, cal); val high = v.status == Vital.Status.ABOVE
            // A higher HRV, and a lower resting or breathing rate, are nothing to alert about. Skin temperature counts both ways.
            if (!high && v.status != Vital.Status.BELOW || !v.concern && kind != Vital.Kind.SKIN_TEMP) continue
            out += FriendAlert(alertOf(kind).raw, day, high, v.unusual || v.farBelow, v.latest!!, v.low, v.high)
        }
        t.oxygen?.takeIf { !it.imported && cal.sameDay(it.day, n.outOfBed) && it.value < 90 }?.let { out += FriendAlert(HealthAlert.OXYGEN.raw, day, false, true, it.value) }
        t.recovery?.score?.takeIf { !hideRecovery && it < 34 }?.let { out += FriendAlert(HealthAlert.RECOVERY.raw, day, false, true, it.toDouble()) }
        return out
    }
    private fun alertOf(k: Vital.Kind) = when (k) { Vital.Kind.BREATHING -> HealthAlert.BREATHING; Vital.Kind.RESTING_HR -> HealthAlert.RESTING_HR; Vital.Kind.HRV -> HealthAlert.HRV; Vital.Kind.SKIN_TEMP -> HealthAlert.SKIN_TEMP }

    fun title(a: HealthAlert) = when (a) { HealthAlert.RESTING_HR -> "Resting heart rate"; HealthAlert.HRV -> "HRV"; HealthAlert.BREATHING -> "Respiratory rate"; HealthAlert.SKIN_TEMP -> "Skin temperature"; HealthAlert.OXYGEN -> "Blood oxygen"; HealthAlert.RECOVERY -> "Recovery" }
    fun icon(a: HealthAlert) = when (a) { HealthAlert.RESTING_HR -> Icon.HEART_DOWN; HealthAlert.HRV -> Icon.PULSE; HealthAlert.BREATHING -> Icon.LUNGS; HealthAlert.SKIN_TEMP -> Icon.THERMOMETER; HealthAlert.OXYGEN -> Icon.OXYGEN; HealthAlert.RECOVERY -> null }

    private fun apart(s: String) = "\u2066$s\u2069"
    /** "Resting heart rate 68 bpm, above the usual 52–58". */
    fun says(a: FriendAlert, w: Words): String? {
        val kind = HealthAlert.of(a.kind) ?: return null; val name = w.tr(title(kind))
        val vital = when (kind) { HealthAlert.RESTING_HR -> Vital.Kind.RESTING_HR; HealthAlert.HRV -> Vital.Kind.HRV; HealthAlert.BREATHING -> Vital.Kind.BREATHING; HealthAlert.SKIN_TEMP -> Vital.Kind.SKIN_TEMP; else -> null }
            ?: return w.tr("%@ %@, low", name, "${a.value.roundedInt()}%")
        val value = when (vital) { Vital.Kind.SKIN_TEMP -> apart(vital.number(a.value) + " °C"); Vital.Kind.BREATHING -> vital.number(a.value) + " " + w.tr("rpm"); Vital.Kind.HRV -> vital.number(a.value) + " " + w.tr("ms"); else -> vital.number(a.value) + " " + w.tr("bpm") }
        val low = a.low; val top = a.top
        if (low == null || top == null) return w.tr(if (a.high) "%@ %@, higher than usual" else "%@ %@, lower than usual", name, value)
        // Each signed number apart, so Arabic keeps its sign in front; never split over two lines.
        val range = if (vital == Vital.Kind.SKIN_TEMP) apart(vital.number(low)) + (if (w.arabic) "\u00a0إلى\u00a0" else "\u00a0to\u00a0") + apart(vital.number(top)) else apart(vital.number(low) + "–" + vital.number(top))
        return w.tr(if (a.high) "%@ %@, above the usual %@" else "%@ %@, below the usual %@", name, value, range)
    }

    /** One notification for each friend, with everything new about them. */
    fun tell(app: WateenApp, all: List<Pair<Friend, FriendAlert>>) {
        val w = app.words; val notices = app.getSystemService(NotificationManager::class.java)
        for ((f, its) in all.groupBy({ it.first }, { it.second })) {
            val body = its.mapNotNull { says(it, w) }.ifEmpty { null }?.joinToString("\n") ?: continue
            notices.createNotificationChannel(NotificationChannel("friends", w.tr("Friends' health alerts"), NotificationManager.IMPORTANCE_DEFAULT))
            notices.notify("friend/${f.id}", 7, NotificationCompat.Builder(app, "friends").setSmallIcon(R.drawable.notice_mark).setContentTitle(w.tr("Health alert: %@", f.name.ifEmpty { w.tr("Friend") })).setContentText(body).setStyle(NotificationCompat.BigTextStyle().bigText(body)).setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setContentIntent(PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java).setAction("page/friend/${f.id}"), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)).build())
        }
    }
}
/** As [Vital.unusual], on the low side: skin temperature is the one that counts there. */
private val Vital.farBelow get() = kind == Vital.Kind.SKIN_TEMP && latest != null && wideLow != null && (latest!! * 10).roundedInt() < (wideLow!! * 10).roundedInt()

/** Android wakes Wateen about every 15 minutes, when it sees fit, to look for news from friends. Only while there are any. */
class FriendsWatch : JobService() {
    override fun onStartJob(p: JobParameters): Boolean { (applicationContext as WateenApp).friends.look { jobFinished(p, false) }; return true }
    override fun onStopJob(p: JobParameters) = false

    companion object {
        private const val ID = 71
        fun set(c: Context, on: Boolean) {
            val jobs = c.getSystemService(JobScheduler::class.java) ?: return
            if (!on) return jobs.cancel(ID)
            if (jobs.getPendingJob(ID) == null) jobs.schedule(JobInfo.Builder(ID, ComponentName(c, FriendsWatch::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(15 * 60_000L).setPersisted(true).build())
        }
    }
}

// On the pages

/** "Asleep since 11:40 PM", while that is still news. */
@Composable
fun nowWords(n: FriendNow): String = n.since?.let { tr(if (n.asleep) "Asleep since %@" else "Awake since %@", timeText(Moment(it / 1000), isArabic)) } ?: tr(if (n.asleep) "Asleep now" else "Awake now")
@Composable
fun NowLine(n: FriendNow, size: Double, modifier: Modifier = Modifier) = Row(modifier.semantics(mergeDescendants = true) {}, Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
    Glyph(if (n.asleep) Icon.MOON_LINE else Icon.SUN, (size + 1).dp, if (n.asleep) Palette.sleep else Palette.text2, 1.9.dp); W(nowWords(n), size, if (n.asleep) FontWeight.Medium else FontWeight.Normal, if (n.asleep) Palette.sleep else Palette.text2, lines = 1, shrinkTo = 0.7)
}

/** What was off on the day shown. */
@Composable
fun AlertCard(all: List<FriendAlert>) {
    val w = LocalWords.current; val lines = all.mapNotNull { a -> Alerts.says(a, w)?.let { a to it } }.ifEmpty { return }
    Column(Modifier.padding(top = 18.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.spacedBy(10.dp)) {
        Caps(tr("Outside the usual"), 12.0)
        for ((a, line) in lines) Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp)) {
            Glyph(Icon.WARNING, 17.dp, if (a.big) Palette.alert else Palette.caution, 1.6.dp, Modifier.padding(top = 2.dp)); W(line, 15.0, modifier = Modifier.weight(1f))
        }
    }
}

/** A list of the kinds, one switch each. */
@Composable
private fun Kinds(on: (HealthAlert) -> Boolean, turn: (HealthAlert, Boolean) -> Unit) = HealthAlert.entries.forEachIndexed { i, a ->
    if (i > 0) Rule()
    SwitchRow(tr(Alerts.title(a)), Alerts.icon(a), on(a)) { turn(a, it) }
}

/** Alerts this friend gets about you. */
@Composable
fun SendAlerts(name: String, c: ShareChoice, set: (ShareChoice) -> Unit) {
    Head("Health alerts", if (c.alert) null else "Off until you turn it on")
    Column(Modifier.padding(top = 9.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 2.dp)) {
        SwitchRow(tr("Send alerts to %@", name), Icon.BELL, c.alert) { set(c.copy(alert = it)) }
        if (c.alert) { Rule(); Kinds({ it in c.alerts }) { a, yes -> set(c.alerting(a, yes)) }; Rule(); SwitchRow(tr("Small changes too"), null, c.small, false) { set(c.copy(small = it)) } }
    }
    W(tr("Wateen compares each night with your usual range. Alerts can arrive late, so never count on them in an emergency."), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 8.dp))
}

/** Alerts you get about this friend, once they turned them on for you. */
@Composable
fun GetAlerts(name: String, f: Friend, hush: (Set<HealthAlert>) -> Unit) {
    Head(tr("Alerts about %@", name), null)
    Column(Modifier.padding(top = 9.dp).fillMaxWidth().card(14.dp).padding(horizontal = 16.dp, vertical = 2.dp)) { Kinds({ it !in f.hushed }) { a, yes -> hush(if (yes) f.hushed - a else f.hushed + a) } }
    W(tr("Turn off the ones you don't want on this phone. %@ isn't told.", name), 13.0, color = Palette.text2, modifier = Modifier.padding(top = 8.dp))
}
