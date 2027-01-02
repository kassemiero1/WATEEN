package com.wateen.shared.friends

import kotlin.math.abs
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Port of FriendPack.swift: what one friend gets, and the rule that decides it. Worked out on this phone before
// anything is locked and sent, so what is switched off never leaves it. Both apps read each other's packs.

/** What can be shared, one switch each. [personal]: off until the person turns it on for that friend. */
@Serializable
enum class ShareItem(val raw: String, val personal: Boolean = false) {
    @SerialName("sleep") SLEEP("sleep"), @SerialName("recovery") RECOVERY("recovery"), @SerialName("strain") STRAIN("strain"), @SerialName("asleep") ASLEEP("asleep"),
    @SerialName("heart") HEART("heart"), @SerialName("stress") STRESS("stress"), @SerialName("steps") STEPS("steps"), @SerialName("age") AGE("age"),
    @SerialName("journal") JOURNAL("journal", true), @SerialName("food") FOOD("food", true), @SerialName("cycle") CYCLE("cycle", true),
    @SerialName("labs") LABS("labs", true), @SerialName("weight") WEIGHT("weight", true);

    companion object {
        val daily = listOf(SLEEP, RECOVERY, STRAIN, ASLEEP)
        val body = listOf(HEART, STRESS, STEPS, AGE)
        val private = entries.filter { it.personal }
    }
}

/** How many days back a friend sees, today included. */
@Serializable
enum class ShareSpan(val days: Int) { TODAY(1), WEEK(7), MONTH(30), ALL(730) }

/** What a friend can be alerted about, one switch each: what the Health Monitor calls outside your usual range. */
@Serializable
enum class HealthAlert(val raw: String) {
    @SerialName("restingHR") RESTING_HR("restingHR"), @SerialName("hrv") HRV("hrv"), @SerialName("breathing") BREATHING("breathing"),
    @SerialName("skinTemp") SKIN_TEMP("skinTemp"), @SerialName("oxygen") OXYGEN("oxygen"), @SerialName("recovery") RECOVERY("recovery");

    companion object {
        /** On when alerts are turned on. A low recovery is common, so it waits for its own switch. */
        val usual = entries.toSet() - RECOVERY
        fun of(raw: String) = entries.firstOrNull { it.raw == raw }
    }
}

/** What one friend may see. [alert]: whether they are alerted at all, off until turned on; [alerts]: about what; [small]: also when it is only a little outside the usual. */
@Serializable
data class ShareChoice(val on: Set<ShareItem> = ShareItem.entries.filter { !it.personal }.toSet(), val span: ShareSpan = ShareSpan.MONTH, val paused: Boolean = false,
    val alert: Boolean = false, val alerts: Set<HealthAlert> = HealthAlert.usual, val small: Boolean = false) {
    fun alerting(a: HealthAlert, yes: Boolean) = copy(alerts = if (yes) alerts + a else alerts - a)
    fun has(i: ShareItem) = i in on
    fun turn(i: ShareItem, yes: Boolean) = copy(on = if (yes) on + i else on - i)
}

/** [id]: the activity type's id. [name]: its English name, for a type the reader's app doesn't know. [at]: "HH:mm" where the friend was. */
@Serializable data class FriendActivity(val id: String, val name: String, val at: String, val minutes: Int, val strain: Double? = null)
@Serializable data class FriendAnswer(val title: String, val yes: Boolean)
@Serializable data class FriendLab(val id: String, val value: Double, val unit: String, val day: String)

/** Asleep or awake (see AsleepNow), in milliseconds since 1970. [at]: the band's newest minute when it was sent. */
@Serializable data class FriendNow(val asleep: Boolean, val since: Double? = null, val at: Double)
/** One thing off on [day]'s night. [kind]: a HealthAlert's word. [high]: over the usual, or under it. [big]: far outside it. [value], and the usual range where there is one. */
@Serializable data class FriendAlert(val kind: String, val day: String, val high: Boolean, val big: Boolean, val value: Double, val low: Double? = null, val top: Double? = null)

/** One day. [day] is "yyyy-MM-dd"; times are "HH:mm" where the friend was; sleep is in minutes. */
@Serializable
data class FriendDay(
    val day: String,
    val sleepScore: Int? = null, val asleep: Int? = null, val awake: Int? = null, val light: Int? = null, val deep: Int? = null, val rem: Int? = null, val bed: String? = null, val wake: String? = null,
    val recovery: Int? = null, val strain: Double? = null, val activities: List<FriendActivity>? = null,
    val hrv: Int? = null, val restingHR: Int? = null, val stress: Double? = null, val steps: Int? = null, val burned: Int? = null,
    val journal: List<FriendAnswer>? = null,
    val eaten: Int? = null, val protein: Int? = null, val carbs: Int? = null, val fat: Int? = null, val water: Int? = null, val caffeine: Int? = null,
    val cycleDay: Int? = null, val cyclePhase: String? = null, val weight: Double? = null,
) {
    internal val empty get() = this == FriendDay(day)

    /** Only what [c] allows. */
    internal fun allowed(c: ShareChoice): FriendDay {
        var d = FriendDay(day)
        if (c.has(ShareItem.SLEEP)) d = d.copy(sleepScore = sleepScore, asleep = asleep, awake = awake, light = light, deep = deep, rem = rem, bed = bed, wake = wake)
        if (c.has(ShareItem.RECOVERY)) d = d.copy(recovery = recovery)
        if (c.has(ShareItem.STRAIN)) d = d.copy(strain = strain, activities = activities)
        if (c.has(ShareItem.HEART)) d = d.copy(hrv = hrv, restingHR = restingHR)
        if (c.has(ShareItem.STRESS)) d = d.copy(stress = stress)
        if (c.has(ShareItem.STEPS)) d = d.copy(steps = steps, burned = burned)
        if (c.has(ShareItem.JOURNAL)) d = d.copy(journal = journal)
        if (c.has(ShareItem.FOOD)) d = d.copy(eaten = eaten, protein = protein, carbs = carbs, fat = fat, water = water, caffeine = caffeine)
        if (c.has(ShareItem.CYCLE)) d = d.copy(cycleDay = cycleDay, cyclePhase = cyclePhase)
        if (c.has(ShareItem.WEIGHT)) d = d.copy(weight = weight)
        return d
    }

    /** Numbers that can't be true and overlong text are left out: a pack comes from someone else's phone. */
    internal fun checked(): FriendDay {
        fun Int?.ok(r: IntRange) = this?.takeIf { it in r }
        fun Double?.ok(r: ClosedFloatingPointRange<Double>) = this?.takeIf { it in r }
        fun String?.clock() = this?.takeIf { minutes(it) != null }
        return copy(
            sleepScore = sleepScore.ok(0..100), asleep = asleep.ok(0..1440), awake = awake.ok(0..1440), light = light.ok(0..1440), deep = deep.ok(0..1440), rem = rem.ok(0..1440),
            bed = bed.clock(), wake = wake.clock(), recovery = recovery.ok(0..100), strain = strain.ok(0.0..21.0),
            activities = activities?.take(30)?.filter { minutes(it.at) != null && it.minutes in 0..1440 }?.map { it.copy(id = FriendText.clean(it.id), name = FriendText.clean(it.name), strain = it.strain.ok(0.0..21.0)) },
            hrv = hrv.ok(1..400), restingHR = restingHR.ok(20..220), stress = stress.ok(0.0..3.0), steps = steps.ok(0..200_000), burned = burned.ok(0..20_000),
            journal = journal?.take(80)?.map { it.copy(title = FriendText.clean(it.title, 80)) },
            eaten = eaten.ok(0..30_000), protein = protein.ok(0..3_000), carbs = carbs.ok(0..5_000), fat = fat.ok(0..3_000), water = water.ok(0..50_000), caffeine = caffeine.ok(0..5_000),
            cycleDay = cycleDay.ok(1..200), cyclePhase = cyclePhase?.let { FriendText.clean(it) }, weight = weight.ok(20.0..400.0),
        )
    }

    companion object {
        private fun String.digits(vararg at: Int) = at.all { this[it] in '0'..'9' }

        /** Minutes since midnight of "HH:mm". */
        fun minutes(s: String): Int? {
            if (s.length != 5 || s[2] != ':' || !s.digits(0, 1, 3, 4)) return null
            val h = s.substring(0, 2).toInt(); val m = s.substring(3).toInt()
            return if (h < 24 && m < 60) h * 60 + m else null
        }

        /** Days since 1 Jan 1970 of "yyyy-MM-dd", null if it isn't one. */
        fun number(s: String): Int? {
            if (s.length != 10 || s[4] != '-' || s[7] != '-' || !s.digits(0, 1, 2, 3, 5, 6, 8, 9)) return null
            val y = s.substring(0, 4).toInt(); val m = s.substring(5, 7).toInt(); val d = s.substring(8).toInt()
            if (y < 2000 || m !in 1..12 || d !in 1..31) return null
            val yy = if (m <= 2) y - 1 else y; val era = yy / 400; val yoe = yy - era * 400
            val doy = (153 * (m + if (m > 2) -3 else 9) + 2) / 5 + d - 1
            return era * 146_097 + yoe * 365 + yoe / 4 - yoe / 100 + doy - 719_468
        }
    }
}

object FriendText {
    /** One line, no hidden characters, not too long. Marks that turn the writing direction around could make a name look like another's. */
    fun clean(s: String, most: Int = 40): String {
        val out = StringBuilder(); var n = 0; var i = 0
        while (i < s.length && n < most) {
            val pair = s[i].isHighSurrogate() && i + 1 < s.length && s[i + 1].isLowSurrogate()
            val part = s.substring(i, if (pair) i + 2 else i + 1); val c = s[i]
            i += part.length
            val hidden = !pair && (c.isSurrogate() || c.category in kinds || c in '\u202A'..'\u202E' || c in '\u2066'..'\u2069')
            if (!hidden) { out.append(part); n++ }
        }
        return out.toString().trim { it.category == CharCategory.SPACE_SEPARATOR }
    }
    private val kinds = setOf(CharCategory.CONTROL, CharCategory.FORMAT, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR)
}

/**
 * Everything one friend gets in one send. It replaces the one before it. [sent]: when it was made, in milliseconds since 1970; an
 * older one never replaces a newer one. [items]: what is shared, so the reader can tell "not shared" from "nothing yet".
 */
@Serializable
data class FriendPack(val v: Int = 1, val sent: Double = 0.0, val name: String, val items: List<String> = emptyList(), val span: Int = 0, val paused: Boolean = false,
    val age: Double? = null, val labs: List<FriendLab>? = null, val days: List<FriendDay>,
    val now: FriendNow? = null, val alerts: List<FriendAlert>? = null) {
    fun shares(i: ShareItem) = i.raw in items
    /** They turned health alerts on for you, whether or not there was one yet. */
    val alerting get() = ALERTS in items

    /** Asleep or awake, while that is still news at [time]: an old answer must never look like now. */
    fun nowAt(time: Double) = now?.takeIf { time - it.at in -5 * 60_000.0..45 * 60_000.0 }

    /** What a friend with this choice gets. [today] is "yyyy-MM-dd". */
    fun allowed(c: ShareChoice, today: String, sent: Double): FriendPack {
        val p = FriendPack(name = FriendText.clean(name), sent = sent, paused = c.paused, days = emptyList())
        val last = FriendDay.number(today)
        if (c.paused || last == null) return p
        return p.copy(items = ShareItem.entries.filter(c::has).map { it.raw } + listOfNotNull(ALERTS.takeIf { c.alert }), span = c.span.days, age = age.takeIf { c.has(ShareItem.AGE) }, labs = labs.takeIf { c.has(ShareItem.LABS) }, now = this.now.takeIf { c.has(ShareItem.ASLEEP) },
            alerts = alerts?.filter { a -> c.alert && (a.big || c.small) && HealthAlert.of(a.kind) in c.alerts }?.ifEmpty { null },
            days = days.filter { d -> FriendDay.number(d.day)?.let { it > last - c.span.days && it <= last } == true }.map { it.allowed(c) }.filter { !it.empty })
    }

    /** A pack from someone else, with only what can be true. */
    fun checked() = copy(name = FriendText.clean(name), items = items.take(40), age = age?.takeIf { it in 10.0..120.0 },
        labs = labs?.take(300)?.filter { FriendDay.number(it.day) != null && abs(it.value) < 1e9 }?.map { it.copy(id = FriendText.clean(it.id), unit = FriendText.clean(it.unit, 20)) },
        now = this.now?.takeIf { it.at in 0.0..1e14 }?.let { n -> n.copy(since = n.since?.takeIf { it in 0.0..n.at }) },
        alerts = alerts?.take(20)?.filter { HealthAlert.of(it.kind) != null && FriendDay.number(it.day) != null && abs(it.value) < 1000 && abs(it.low ?: 0.0) < 1000 && abs(it.top ?: 0.0) < 1000 },
        days = days.filter { FriendDay.number(it.day) != null }.distinctBy { it.day }.map { it.checked() }.sortedBy { it.day }.takeLast(ShareSpan.ALL.days + 2))

    companion object { internal const val ALERTS = "alerts" }
}
