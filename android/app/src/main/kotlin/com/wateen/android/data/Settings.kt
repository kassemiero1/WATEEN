package com.wateen.android.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

// MARK: Settings, the same keys and defaults as the iPhone app (AppSettings.swift)
// Each value is Compose state backed by SharedPreferences, so screens update
// the moment a setting changes, and the backup can read the same keys.

object Prefs {
    lateinit var sp: SharedPreferences
        private set
    private val all = mutableListOf<Pref<*>>()

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.applicationContext.getSharedPreferences("wateen", Context.MODE_PRIVATE)
        all.forEach { it.load() }
    }

    internal fun register(p: Pref<*>) { all += p; if (::sp.isInitialized) p.load() }

    /** Re-reads every value (after a restore or a test reset). */
    fun reload() = all.forEach { it.load() }
}

abstract class Pref<T>(val key: String, val default: T) : ReadWriteProperty<Any?, T> {
    internal val state: MutableState<T> = mutableStateOf(default)
    init { Prefs.register(this) }

    internal fun load() { state.value = read() }
    protected abstract fun read(): T
    protected abstract fun write(e: SharedPreferences.Editor, v: T)

    override fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value
    override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
        state.value = value
        Prefs.sp.edit().also { write(it, value) }.apply()
    }
}

class BoolPref(key: String, default: Boolean) : Pref<Boolean>(key, default) {
    override fun read() = if (Prefs.sp.contains(key)) Prefs.sp.getBoolean(key, default) else default
    override fun write(e: SharedPreferences.Editor, v: Boolean) { e.putBoolean(key, v) }
}

class IntPref(key: String, default: Int) : Pref<Int>(key, default) {
    override fun read() = if (Prefs.sp.contains(key)) Prefs.sp.getInt(key, default) else default
    override fun write(e: SharedPreferences.Editor, v: Int) { e.putInt(key, v) }
}

class DoublePref(key: String, default: Double) : Pref<Double>(key, default) {
    override fun read() = if (Prefs.sp.contains(key)) Double.fromBits(Prefs.sp.getLong(key, default.toRawBits())) else default
    override fun write(e: SharedPreferences.Editor, v: Double) { e.putLong(key, v.toRawBits()) }
}

class StringPref(key: String, default: String) : Pref<String>(key, default) {
    override fun read() = Prefs.sp.getString(key, default) ?: default
    override fun write(e: SharedPreferences.Editor, v: String) { e.putString(key, v) }
}

enum class Appearance(val raw: String, val title: String) {
    AUTOMATIC("automatic", "Automatic"), LIGHT("light", "Light (appearance)"), DARK("dark", "Dark");
    companion object { fun of(raw: String) = entries.firstOrNull { it.raw == raw } ?: AUTOMATIC }
}

enum class Sex(val raw: String) {
    UNSET("unset"), MAN("man"), WOMAN("woman");
    companion object { fun of(raw: String) = entries.firstOrNull { it.raw == raw } ?: UNSET }
}

enum class RamadanMode(val raw: String, val title: String) {
    AUTOMATIC("automatic", "Automatic"), ON("on", "On"), OFF("off", "Off");
    companion object { fun of(raw: String) = entries.firstOrNull { it.raw == raw } ?: AUTOMATIC }
}

enum class AlarmStrength(val raw: String, val title: String) {
    GENTLE("gentle", "Gentle"), STRONG("strong", "Strong");
    companion object { fun of(raw: String) = entries.firstOrNull { it.raw == raw } ?: STRONG }
    val pattern get() = if (this == GENTLE) com.wateen.core.band.HapticPattern.gentle else com.wateen.core.band.HapticPattern.strong
}

/** Every setting, by the iPhone app's SettingsKey names. */
object S {
    var language by StringPref("app.language", "system")
    var digits by StringPref("app.digits", "western")
    var appearanceRaw by StringPref("ui.appearance", "automatic")
    var onboarded by BoolPref("onboarding.done", false)
    var sexRaw by StringPref("profile.sex", "unset")
    var name by StringPref("profile.name", "")
    var birthYear by IntPref("profile.birthYear", 1995)
    var heightCm by DoublePref("profile.heightCm", 175.0)
    var weightKg by DoublePref("profile.weightKg", 75.0)
    var activityRaw by StringPref("profile.activity", "moderate")
    var weightGoalRaw by StringPref("profile.weightGoal", "maintain")
    var featureCycle by BoolPref("feature.cycle", false)
    var featureCaffeine by BoolPref("feature.caffeine", true)
    var featureHijri by BoolPref("feature.hijri", true)
    var hijriAdjustment by IntPref("hijri.adjustment", 0)
    var waterGoal by DoublePref("water.goalML", 2500.0)
    var caffeineHalfLife by DoublePref("caffeine.halfLifeHours", 5.0)
    var caffeineThreshold by DoublePref("caffeine.sleepThresholdMG", 50.0)
    var kcalGoal by DoublePref("nutrition.kcalGoal", 2300.0)
    var proteinGoal by DoublePref("nutrition.proteinGoal", 140.0)
    var carbsGoal by DoublePref("nutrition.carbsGoal", 260.0)
    var fatGoal by DoublePref("nutrition.fatGoal", 75.0)
    var alarmOn by BoolPref("alarm.on", false)
    var alarmMinutes by IntPref("alarm.minutesOfDay", 7 * 60)
    var alarmDays by IntPref("alarm.weekdayMask", 0)
    var alarmStrengthRaw by StringPref("alarm.strength", "strong")
    var phoneAlarmOn by BoolPref("alarm.phoneOn", false)
    var breathCheck by BoolPref("alarm.breathCheck", true)
    var pendingBreathCheck by BoolPref("alarm.pendingBreathCheck", false)
    var aiProvider by StringPref("ai.provider", "anthropic")
    var aiModel by StringPref("ai.model", "")
    var aiBaseURL by StringPref("ai.baseURL", "")
    var aiConnected by BoolPref("ai.connected", false)
    var cycleStarts by StringPref("cycle.starts", "")
    var periodLength by IntPref("cycle.periodLength", 5)
    var ramadanModeRaw by StringPref("ramadan.mode", "automatic")
    var suhoorEnd by IntPref("ramadan.suhoorEndMinutes", -1)
    var iftarTime by IntPref("ramadan.iftarMinutes", -1)
    var sleepNeed by DoublePref("sleep.needHours", 8.0)
    var usualWake by IntPref("sleep.usualWakeMinutes", 7 * 60)
    var windDownReminder by BoolPref("sleep.windDownReminder", false)
    var healthSync by BoolPref("health.sync", false)
    var recoveryReady by BoolPref("notify.recoveryReady", false)
    var bandTestMode by IntPref("band.testMode", 0)
    var benchmark by BoolPref("band.benchmark", true)

    var appearance: Appearance
        get() = Appearance.of(appearanceRaw)
        set(v) { appearanceRaw = v.raw }
    var sex: Sex
        get() = Sex.of(sexRaw)
        set(v) { sexRaw = v.raw }
    var ramadanMode: RamadanMode
        get() = RamadanMode.of(ramadanModeRaw)
        set(v) { ramadanModeRaw = v.raw }

    val age: Int get() = maxOf(14, java.time.LocalDate.now().year - birthYear)
}
