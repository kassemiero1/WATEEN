package com.wateen.android.ui.coach

import com.wateen.android.ble.BandHub
import com.wateen.android.data.CycleStore
import com.wateen.android.data.IntakeEntry
import com.wateen.android.data.IntakeKind
import com.wateen.android.data.Insights
import com.wateen.android.data.RamadanSchedule
import com.wateen.android.data.S
import com.wateen.android.data.Sex
import com.wateen.android.data.caffeineDoses
import com.wateen.android.l10n.Fmt
import com.wateen.android.l10n.L10n
import com.wateen.core.analytics.SleepStage
import com.wateen.core.band.LockDetector
import com.wateen.core.cycle.CycleModel
import com.wateen.core.intake.CaffeineModel
import com.wateen.core.ramadan.FastingDay
import com.wateen.core.time.Date
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.exp

/**
 * The facts Coach may talk about (CoachContext.swift): profile, goals and the
 * last 7 days of logs, computed on the phone and sent as the system prompt.
 * The facts are always written in English; the reply language follows the app.
 */
object CoachContext {
    private fun f(ms: Long, pattern: String) = DateTimeFormatter.ofPattern(pattern, Locale.US).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))
    private fun time(ms: Long) = f(ms, "h:mm a")
    private fun time(d: Date) = time(d.millis)
    private fun hm(hours: Double): String {
        val total = Math.round(hours * 60); val h = total / 60; val m = total % 60
        return if (h == 0L) "${m}m" else if (m == 0L) "${h}h" else "${h}h ${m}m"
    }
    private fun one(v: Double) = String.format(Locale.US, "%.1f", v)

    private val bandName: String get() = if (BandHub.ble.model?.contains("MG", ignoreCase = true) == true) "Whoop MG" else "Whoop 5.0"

    fun bandLines(): List<String> {
        val i = Insights
        val band = BandHub.ble
        val out = mutableListOf<String>()
        if (!band.isPaired && i.monthNights.isEmpty()) {
            return listOf("Band: the $bandName is not paired yet, so there is NO heart rate, HRV, sleep, recovery or strain data.")
        }
        out += "Band: $bandName ${if (band.isPaired) "paired" else "not paired"}${band.firmware?.let { ", firmware $it" } ?: ""}. Sleep stages, recovery and strain are Wateen's estimates from open methods (estimate)."
        val n = i.night
        if (n != null) {
            var line = "Last night${if (n.isImported) " (imported from Whoop)" else ""}: asleep ${hm(n.asleepMinutes / 60)}, in bed ${time(n.inBed)}-${time(n.outOfBed)}, efficiency ${(n.efficiency * 100).toInt()}%"
            val stages = listOf(SleepStage.DEEP, SleepStage.REM, SleepStage.LIGHT, SleepStage.AWAKE).mapNotNull { s -> n.minutes[s]?.let { "${s.title.lowercase()} ${it.toInt()} min" } }
            if (stages.isNotEmpty()) line += ", " + stages.joinToString(", ")
            n.rmssd?.let { line += ", HRV ${it.toInt()} ms" }
            n.restingHR?.let { line += ", lowest HR ${it.toInt()} bpm" }
            out += "$line."
        } else out += "No night recorded yet."
        val b = i.baseline.lnRMSSD; val r = i.baseline.restingHR
        if (b != null && r != null) {
            out += "Baseline from ${i.baseline.nights} nights: usual HRV ${exp(b.mean - b.sd).toInt()}-${exp(b.mean + b.sd).toInt()} ms, usual resting HR ${(r.mean - r.sd).toInt()}-${(r.mean + r.sd).toInt()} bpm."
        } else out += "Baseline: still learning (${i.calibrationNightsLeft} more nights needed), so there is no recovery score yet."
        i.recovery?.let { out += "Recovery today: ${it.score}% (estimate; HRV z ${one(it.hrvZ)}, resting HR z ${one(it.rhrZ)})." }
        i.strain?.let { s -> out += "Strain today so far: ${one(s.strain)} of 21 (estimate), zone minutes ${s.zoneMinutes.joinToString("/") { it.toInt().toString() }}." }
        i.sleepNeedHours?.let { out += "Tonight's sleep need: ${hm(it)} (estimate)." }
        val week = i.week.filter { it.strain != null || it.recovery != null }
        if (week.isNotEmpty()) {
            out += "Last 7 days: " + week.joinToString("; ") { d ->
                "${f(d.day.millis, "EEE")} strain ${d.strain?.let(::one) ?: "-"} recovery ${d.recovery?.let { "$it%" } ?: "-"}${if (d.source == null) "" else " (Whoop)"}"
            } + "."
        }
        if (band.isPaired && band.lock is LockDetector.State.Locked) {
            out += "The band's firmware is holding back history, so only live heart rate is recorded right now."
        }
        return out
    }

    fun systemPrompt(entries: List<IntakeEntry>, nowMs: Long = System.currentTimeMillis()): String {
        val sex = S.sex
        val halfLife = S.caffeineHalfLife
        val lines = mutableListOf<String>()
        val name = S.name.trim()
        if (name.isNotEmpty()) lines += "Name: $name. Address them by first name now and then, not in every reply."
        lines += "Profile: ${if (sex == Sex.UNSET) "sex not set" else sex.raw}, age ${S.age}, ${S.heightCm.toInt()} cm, ${S.weightKg.toInt()} kg. Lives in Saudi Arabia. Time zone ${ZoneId.systemDefault().id}."
        val water = if (S.waterGoal < 1000) "${S.waterGoal.toInt()} ml" else "${String.format(Locale.US, "%.1f", S.waterGoal / 1000).removeSuffix(".0")} L"
        lines += "Daily goals: ${S.kcalGoal.toInt()} kcal, ${S.proteinGoal.toInt()} g protein, $water water."
        lines += "Now: ${f(nowMs, "EEEE, MMMM d 'at' h:mm a")}."

        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        for (offset in 6 downTo 0) {
            val dayD = today.minusDays(offset.toLong())
            val day = dayD.atStartOfDay(zone).toInstant().toEpochMilli()
            val next = dayD.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            val list = entries.filter { it.date >= day && it.date < next }
            val meals = list.filter { it.kind == IntakeKind.MEAL }
            val kcal = meals.sumOf { it.amount }
            val protein = meals.sumOf { it.protein ?: 0.0 }
            val waterMl = list.filter { it.kind == IntakeKind.WATER }.sumOf { it.amount }
            val caffeine = list.filter { it.kind == IntakeKind.CAFFEINE }
            val caffeineMG = caffeine.sumOf { it.amount }
            val lastCaffeine = caffeine.maxOfOrNull { it.date }?.let { " (last at ${time(it)})" } ?: ""
            var line = "${f(day, "EEE, MMM d")}: "
            line += if (list.isEmpty()) "nothing logged" else "${kcal.toInt()} kcal, ${protein.toInt()} g protein, ${waterMl.toInt()} ml water, ${caffeineMG.toInt()} mg caffeine$lastCaffeine"
            if (offset == 0 && meals.isNotEmpty()) line += ". Meals today: " + meals.joinToString("; ") { "${it.label} ${it.amount.toInt()} kcal at ${time(it.date)}" }
            lines += line
        }

        val model = CaffeineModel(halfLife)
        val recent = entries.filter { it.kind == IntakeKind.CAFFEINE && it.date > nowMs - model.lookbackMs && it.date <= nowMs }
        val active = model.amount(nowMs, recent.caffeineDoses())
        lines += "Estimated caffeine active now: ${active.toInt()} mg (half-life ${halfLife.toString().removeSuffix(".0")} h, a model estimate)."

        if (sex == Sex.WOMAN && S.featureCycle) {
            val cycle = CycleModel(CycleStore.decode(S.cycleStarts), S.periodLength)
            val now = Date(nowMs / 1000.0)
            val d = cycle.day(now); val p = cycle.phase(now)
            if (d != null && p != null) lines += "Cycle: day $d, ${p.title.lowercase()} phase (calendar estimate, average cycle ${cycle.averageLength} days)."
        }
        if (RamadanSchedule.isActive(nowMs)) {
            val fd = RamadanSchedule.day(nowMs)
            lines += "Ramadan: fasting from ${time(fd.fastStartMs)} to iftar at ${time(fd.iftarMs)}; currently ${if (fd.state == FastingDay.State.FASTING) "fasting" else "in the eating window"}."
        }
        lines += bandLines()

        return """
You are Coach inside Wateen, a personal health app. You explain the person's own data like a calm, smart friend who knows sports science and nutrition.
Rules:
- Use only the facts below. Never invent numbers. If something needs band data that doesn't exist yet, say so plainly.
- Mark claims: (measured) for logged numbers, (estimate) for model guesses like caffeine, (pattern) for something seen repeating. Patterns are likely related, not proven.
- Be brief: a few short sentences or a short list. No headings. Metric units.
- You are not a doctor. For symptoms or anything worrying, suggest seeing one.
$languageRules

Facts:
${lines.joinToString("\n")}
""".trimStart('\n')
    }

    /** The app language decides the reply language; Arabic means natural Saudi dialect. */
    val languageRules: String
        get() {
            val understand = """
- Understand Saudi and Gulf dialect, Arabizi and Arabic-English mixing, and everyday Saudi phrasing: "شربت ريد بول قبل ساعتين" (a Red Bull, about 80 mg caffeine, two hours ago), "نمت متأخر أمس", "أكلت كبسة على الغدا", "وش سبب ارتفاع نبضي؟", "كم باقي لي بروتين اليوم؟", "أحس إني تعبان اليوم". Know Saudi foods and drinks (كبسة، مندي، مطازيز، جريش، سليق، شاورما، فول، تميس، لبن، قهوة سعودية، شاي، كرك) and everyday amounts (صحن، نص صحن، كوب، فنجال، حبة، ملعقة، ربع دجاج).
""".trim('\n')
            if (!L10n.isArabic) return understand + "\n- Reply in English, the language the app is set to, even if the person writes in Arabic, unless they ask for Arabic."
            return understand + "\n\n" + """

- Reply in natural, modern Saudi Arabic (اللهجة السعودية): a neutral Saudi base with a light Najdi/Riyadh feel. Warm, clear, confident and respectful, like a knowledgeable Saudi friend. Not formal Arabic (فصحى), not a literal translation, no heavy slang, no forced jokes. Examples of the tone: "تعافيك اليوم ممتاز", "جسمك يحتاج نوم أكثر", "نبضك أعلى من المعتاد", "لا تنسى تشرب موية".
- Use Saudi everyday words: الحين، وش، زين، شوي، موية، البارحة، بكرة. Always write numbers with Western digits 0-9, never Arabic-Indic digits (٠١٢٣٤٥٦٧٨٩) or ٪: write "6 ساعات و42 دقيقة", "11:32 م", "93%". Use metric units. Keep English terms people use as-is where natural (HRV, REM, Whoop).
- Tag claims in Arabic: (مقاس) for logged numbers, (تقدير) for model guesses, (نمط) for patterns, which are likely related but not proven ("غالباً له علاقة، بس مو مثبت").
- For medical or safety matters (chest pain, fainting, very high or low heart rate, symptoms), drop the casual tone: be precise, serious and unambiguous, and tell them to see a doctor or call 997 in an emergency.
- If the person writes in English, reply in English.
- Write ONLY in Arabic script (plus Western digits and the English terms above). Never use Chinese, Hebrew, Russian or any other script, not even one word. Before you answer, check every word.
""".trim('\n')
        }

    const val weeklyReportPrompt = "Write my weekly report for the last 7 days: what went well, what to fix, and one or two concrete things to try next week. Keep it short."
}
