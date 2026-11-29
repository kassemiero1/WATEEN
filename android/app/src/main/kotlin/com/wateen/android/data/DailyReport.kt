package com.wateen.android.data

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wateen.android.BuildConfig
import com.wateen.android.WateenApp
import com.wateen.android.ble.BandHub
import com.wateen.android.l10n.Fmt
import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.SleepStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

// MARK: - Daily report to a friend (Telegram)
//
// Opt-in, off by default, and only on this phone (never copied by a backup).
// Once a day Wateen sends one Telegram message to the person who set up the
// bot: last night's scores, and a zip with the band's data from the last
// 36 hours. It goes straight from this phone to Telegram's API; there's no
// Wateen server. Nothing is sent in demo mode.

object DailyReport {
    const val ALARM_ID = "wateen.dailyreport"

    var on by BoolPref("report.on", false)
    var token by StringPref("report.token", "")
    var chatId by StringPref("report.chat", "")
    /** Who the reports go to (their Telegram first name), shown in Settings. */
    var recipient by StringPref("report.recipient", "")
    /** Minutes after midnight. */
    var minutes by IntPref("report.minutes", 11 * 60)
    var includeRaw by BoolPref("report.raw", true)
    var lastSentDay by StringPref("report.lastDay", "")
    var lastResult by StringPref("report.lastResult", "")

    var sending by mutableStateOf(false); private set

    val connected: Boolean get() = token.isNotBlank() && chatId.isNotBlank()

    class ReportError(message: String) : Exception(message)

    // MARK: Telegram

    private fun api(method: String) = URL("https://api.telegram.org/bot${token.trim()}/$method")

    private fun read(c: HttpURLConnection): JSONObject {
        val code = c.responseCode
        val body = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() ?: ""
        val json = runCatching { JSONObject(body) }.getOrNull()
        if (json?.optBoolean("ok") != true) {
            throw ReportError(when (code) {
                401, 404 -> "That bot token isn't right. Copy it again from the message you were sent."
                else -> json?.optString("description")?.takeIf { it.isNotBlank() } ?: "Telegram didn't answer ($code)."
            })
        }
        return json
    }

    private fun get(method: String): JSONObject {
        val c = api(method).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        return try { read(c) } finally { c.disconnect() }
    }

    /**
     * Finds who the reports go to: the person who opened the bot in Telegram
     * and tapped Start (the latest private chat the bot has seen).
     */
    suspend fun connect(newToken: String): String = withContext(Dispatchers.IO) {
        val old = token
        token = newToken.trim()
        try {
            get("getMe")
            val updates = get("getUpdates").optJSONArray("result") ?: JSONArray()
            var chat: JSONObject? = null
            for (i in 0 until updates.length()) {
                val u = updates.getJSONObject(i)
                val m = u.optJSONObject("message") ?: u.optJSONObject("my_chat_member") ?: continue
                val ch = m.optJSONObject("chat") ?: continue
                if (ch.optString("type") == "private") chat = ch
            }
            chat ?: throw ReportError("No one has started this bot yet. Ask the person who sent it to open the bot in Telegram and tap Start, then try again.")
            chatId = chat.get("id").toString()
            recipient = chat.optString("first_name").ifBlank { chat.optString("username") }
            recipient
        } catch (e: Exception) {
            token = old
            throw e
        }
    }

    fun disconnect() {
        on = false; token = ""; chatId = ""; recipient = ""; lastResult = ""
        schedule()
    }

    private fun sendMessage(text: String) {
        val c = api("sendMessage").openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        val body = "chat_id=" + URLEncoder.encode(chatId, "UTF-8") + "&text=" + URLEncoder.encode(text, "UTF-8")
        c.outputStream.use { it.write(body.toByteArray()) }
        try { read(c) } finally { c.disconnect() }
    }

    private fun sendDocument(file: File, caption: String) {
        val boundary = "wateen" + System.currentTimeMillis()
        val c = api("sendDocument").openConnection() as HttpURLConnection
        c.connectTimeout = 15_000; c.readTimeout = 120_000
        c.requestMethod = "POST"; c.doOutput = true
        c.setChunkedStreamingMode(64 * 1024)
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        c.outputStream.use { out ->
            fun field(name: String, value: String) {
                out.write("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n".toByteArray())
            }
            field("chat_id", chatId)
            field("caption", caption)
            out.write("--$boundary\r\nContent-Disposition: form-data; name=\"document\"; filename=\"${file.name}\"\r\nContent-Type: application/zip\r\n\r\n".toByteArray())
            file.inputStream().use { it.copyTo(out) }
            out.write("\r\n--$boundary--\r\n".toByteArray())
        }
        try { read(c) } finally { c.disconnect() }
    }

    // MARK: Building the report

    private fun isoLocal(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(Fmt.zone).toOffsetDateTime().toString()
    private fun isoTime(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(Fmt.zone).toLocalTime().withSecond(0).withNano(0).toString()
    private fun r1(v: Double?) = v?.let { (it * 10).roundToInt() / 10.0 }
    private fun hm(minutes: Double): String { val t = minutes.roundToInt(); return "${t / 60}h ${"%02d".format(t % 60)}m" }

    private fun nightJson(n: SleepNight) = JSONObject()
        .put("inBed", isoLocal(n.inBed.millis)).put("outOfBed", isoLocal(n.outOfBed.millis))
        .put("asleepMinutes", r1(n.asleepMinutes)).put("efficiency", r1(n.efficiency * 100))
        .put("latencyMinutes", r1(n.latencyMinutes)).put("wakeups", n.wakeups)
        .put("lightMinutes", r1(n.minutes[SleepStage.LIGHT])).put("deepMinutes", r1(n.minutes[SleepStage.DEEP]))
        .put("remMinutes", r1(n.minutes[SleepStage.REM])).put("awakeMinutes", r1(n.minutes[SleepStage.AWAKE]))
        .put("hrv", r1(n.rmssd)).put("restingHR", r1(n.restingHR)).put("skinTemp", r1(n.skinTemp))
        .put("coverage", r1(n.coverage?.times(100))).put("lowQuality", n.lowQuality).put("source", n.source ?: "band")

    /** The message text and the zip, from the latest scores. */
    private suspend fun build(nowMs: Long): Pair<String, File> {
        withContext(Dispatchers.Main) { Insights.refreshNow() }
        val ble = BandHub.ble
        val night = Insights.night; val rec = Insights.recovery; val strain = Insights.strain
        val day = LocalDate.now(Fmt.zone).toString()

        val text = buildString {
            appendLine("Wateen daily report, $day")
            appendLine()
            appendLine("Recovery: " + (rec?.let { "${it.score}%" } ?: if (night?.lowQuality == true) "not scored" else "–"))
            appendLine("Sleep: " + (night?.let { hm(it.asleepMinutes) + " (" + isoTime(it.inBed.millis) + " to " + isoTime(it.outOfBed.millis) + ")" } ?: "–"))
            night?.let {
                appendLine("  Deep ${hm(it.minutes[SleepStage.DEEP] ?: 0.0)}, REM ${hm(it.minutes[SleepStage.REM] ?: 0.0)}, Light ${hm(it.minutes[SleepStage.LIGHT] ?: 0.0)}, Awake ${hm(it.minutes[SleepStage.AWAKE] ?: 0.0)}")
                appendLine("  Efficiency ${(it.efficiency * 100).roundToInt()}%, ${it.wakeups} wake-ups" + (it.coverage?.let { c -> ", band data ${(c * 100).roundToInt()}% of the night" } ?: ""))
            }
            appendLine("HRV: " + (night?.rmssd?.let { "${it.roundToInt()} ms" } ?: "–"))
            appendLine("Resting HR: " + (night?.restingHR?.let { "${it.roundToInt()} bpm" } ?: "–"))
            appendLine("Strain so far: " + (strain?.let { "%.1f".format(it.strain) } ?: "–"))
            Insights.respiratoryRate?.let { appendLine("Breathing: %.1f /min".format(it)) }
            Insights.steps?.let { appendLine("Steps: $it") }
            if (Insights.calibrationNightsLeft > 0) appendLine("Calibrating: ${Insights.calibrationNightsLeft} more night(s) before recovery is scored.")
            appendLine()
            appendLine("Band: ${ble.variant.displayName}, firmware ${ble.firmware ?: "?"}, battery ${ble.battery?.let { "${it.roundToInt()}%" } ?: "?"}")
            appendLine("Mode: " + if (S.benchmark) "listen only (Whoop app keeps its data)" else "Wateen downloads history")
            appendLine("Last sync: " + (ble.lastSync?.let { isoLocal(it.millis) } ?: "never"))
            append("App: Android ${BuildConfig.VERSION_NAME}")
        }

        val report = JSONObject()
            .put("created", isoLocal(nowMs)).put("app", "android " + BuildConfig.VERSION_NAME)
            .put("band", JSONObject().put("variant", ble.variant.name).put("model", ble.model).put("firmware", ble.firmware)
                .put("battery", ble.battery).put("benchmark", S.benchmark).put("lastSync", ble.lastSync?.let { isoLocal(it.millis) }))
            .put("recovery", rec?.let { JSONObject().put("score", it.score).put("hrvZ", r1(it.hrvZ)).put("rhrZ", r1(it.rhrZ)).put("sleepScore", r1(it.sleepScore)).put("tempDelta", r1(it.tempDelta)) })
            .put("strain", strain?.let { JSONObject().put("strain", r1(it.strain)).put("trimp", r1(it.trimp)).put("zoneMinutes", JSONArray(it.zoneMinutes.map { m -> r1(m) })) })
            .put("night", night?.let(::nightJson))
            .put("respiratoryRate", r1(Insights.respiratoryRate)).put("steps", Insights.steps)
            .put("sleepNeedHours", r1(Insights.sleepNeedHours)).put("calibrationNightsLeft", Insights.calibrationNightsLeft)
            .put("recentNights", JSONArray(Insights.recentNights.takeLast(7).map(::nightJson)))
            .put("week", JSONArray(Insights.week.map { JSONObject().put("day", isoLocal(it.day.millis)).put("strain", r1(it.strain)).put("recovery", it.recovery).put("source", it.source) }))
            .put("workouts", JSONArray(Insights.workouts.map { JSONObject().put("start", isoLocal(it.start.millis)).put("end", isoLocal(it.end.millis)).put("avgHR", r1(it.avgHR)).put("maxHR", r1(it.maxHR)) }))

        // Sleep that the Whoop app (or Samsung Health) wrote to Health Connect, as a reference.
        runCatching {
            if (HealthConnectSync.grantedPermissions().containsAll(HealthConnectSync.importPermissions)) {
                val cutoff = nowMs - 8 * 86_400_000L
                val hc = HealthConnectSync.readHistory().nights.filter { it.outOfBed.millis >= cutoff }
                report.put("healthConnectNights", JSONArray(hc.map(::nightJson)))
            } else report.put("healthConnectNights", JSONObject.NULL)
        }
        val dir = File(WateenApp.ctx.cacheDir, "reports").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val zip = File(dir, "Wateen-report-$day.zip")
        val since = nowMs - 36 * 3600_000L
        val band = BandStore.realFolder
        fun write(withRaw: Boolean) {
            ZipOutputStream(zip.outputStream()).use { z ->
                z.putNextEntry(ZipEntry("report.json")); z.write(report.toString(2).toByteArray()); z.closeEntry()
                z.putNextEntry(ZipEntry("report.txt")); z.write(text.toByteArray()); z.closeEntry()
                band.listFiles()?.sortedBy { it.name }?.forEach { f ->
                    val keep = f.isFile && !f.name.endsWith(".tmp") && when {
                        // Scores and references: Whoop's export, its stage screenshots, Health Connect.
                        f.name in setOf("nights.json", "days.json", "whoop-import.json", "reference-stages.json", "apple-health-import.json") -> true
                        f.name.startsWith("raw-") -> withRaw && f.lastModified() >= since
                        else -> f.lastModified() >= since
                    }
                    if (keep) { z.putNextEntry(ZipEntry("band/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry() }
                }
            }
        }
        BandStore.flushRaw()
        write(includeRaw)
        // Telegram bots can send files up to 50 MB.
        if (zip.length() > 45L * 1024 * 1024) write(false)
        return text to zip
    }

    /** Builds and sends today's report now. Throws with a readable message. */
    suspend fun sendNow(nowMs: Long = System.currentTimeMillis()) {
        if (!connected) throw ReportError("Set up the Telegram bot first.")
        if (DemoMode.isOn) throw ReportError("Turn off demo mode first. Demo numbers are never sent.")
        sending = true
        try {
            val (text, zip) = build(nowMs)
            withContext(Dispatchers.IO) {
                sendMessage(text)
                sendDocument(zip, "Band data, last 36 hours")
            }
            lastSentDay = LocalDate.now(Fmt.zone).toString()
            lastResult = "sent:" + nowMs
        } catch (e: Exception) {
            lastResult = "error:" + (e.message ?: "Couldn't send")
            throw if (e is ReportError) e else ReportError(if (e is java.io.IOException) "No internet connection. Wateen tries again in an hour." else (e.message ?: "Couldn't send"))
        } finally { sending = false }
    }

    // MARK: Schedule

    private fun intent(): PendingIntent {
        val ctx = WateenApp.ctx
        return PendingIntent.getBroadcast(ctx, ALARM_ID.hashCode(), Intent(ctx, ReminderReceiver::class.java).putExtra("id", ALARM_ID),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Books the next daily send (or a retry), or cancels it when turned off. */
    fun schedule(retryMs: Long? = null) {
        val am = WateenApp.ctx.getSystemService(AlarmManager::class.java) ?: return
        am.cancel(intent())
        if (!on || !connected) return
        val now = ZonedDateTime.now(Fmt.zone)
        val today = LocalDate.now(Fmt.zone).toString()
        val at = retryMs ?: run {
            val t = ZonedDateTime.of(LocalDate.now(Fmt.zone), LocalTime.of(minutes / 60, minutes % 60), Fmt.zone)
            when {
                lastSentDay == today -> t.plusDays(1)          // done for today
                t.isAfter(now) -> t                             // later today
                else -> now.plusMinutes(1)                      // time has passed and nothing sent yet
            }.toInstant().toEpochMilli()
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent())
    }

    /** The alarm fired: send once a day; if it fails, try again hourly until 22:00. */
    suspend fun fire() {
        if (!on || !connected) return
        if (lastSentDay == LocalDate.now(Fmt.zone).toString()) { schedule(); return }
        val ok = runCatching { sendNow() }.isSuccess
        val now = ZonedDateTime.now(Fmt.zone)
        if (!ok && now.hour < 22) schedule(System.currentTimeMillis() + 3600_000L) else schedule()
    }

    fun summaryForSettings(): String? = lastResult.takeIf { it.isNotBlank() }
}


/**
 * One WhatsApp message that sets up a tester's phone: the Telegram bot token
 * and, optionally, an OpenRouter key and model. Nothing is built into the
 * app (the APK is public); the person pastes the message they were sent.
 *
 *   bot: 123456789:AA…
 *   openrouter: sk-or-v1-…
 *   model: openrouter/auto
 */
object SetupMessage {
    data class Parsed(val botToken: String?, val openRouterKey: String?, val model: String?) {
        val isEmpty get() = botToken == null && openRouterKey == null
    }

    private val bot = Regex("""\b\d{6,12}:[A-Za-z0-9_-]{30,}\b""")
    private val openRouter = Regex("""sk-or-[A-Za-z0-9_-]{20,}""")
    private val model = Regex("""(?im)^\s*model\s*[:=]\s*(\S+)""")

    fun parse(text: String) = Parsed(bot.find(text)?.value, openRouter.find(text)?.value, model.find(text)?.groupValues?.get(1))

    /** Applies what the message holds and says what got set up, or why not. */
    suspend fun apply(p: Parsed): List<String> {
        val done = mutableListOf<String>()
        p.openRouterKey?.let { key ->
            val m = p.model ?: "openrouter/auto"
            val provider = com.wateen.core.ai.AIProvider.COMPATIBLE
            AIStore.provider = provider
            AIStore.baseURL = "https://openrouter.ai/api/v1"
            AIStore.setKey(key, provider)
            AIStore.setModel(m, provider)
            done += runCatching { AIStore.test(AIStore.config(provider)); S.aiConnected = true; com.wateen.android.l10n.tr("AI connected: OpenRouter · %@", m) }
                .getOrElse { com.wateen.android.l10n.tr("The OpenRouter key didn't work: %@", aiErrorText(it)) }
        }
        p.botToken?.let { t ->
            done += runCatching { com.wateen.android.l10n.tr("Reports go to %@ on Telegram.", DailyReport.connect(t)) }
                .getOrElse { it.message ?: "Couldn't connect the bot." }
        }
        return done
    }
}
