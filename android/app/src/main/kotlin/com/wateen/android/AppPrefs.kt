package com.wateen.android

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Saved choices: language, digits, appearance, test mode. */
class AppPrefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("wateen", Context.MODE_PRIVATE)

    /** "en" or "ar". First run follows the phone's language. */
    var language: String
        get() = p.getString(KEY_LANG, null) ?: if (Locale.getDefault().language == "ar") "ar" else "en"
        set(v) { p.edit().putString(KEY_LANG, v).apply() }

    /** Arabic-Indic digits (١٢٣), only when the app is in Arabic. */
    var arabicDigits: Boolean
        get() = p.getBoolean("app.digits.arabic", false)
        set(v) { p.edit().putBoolean("app.digits.arabic", v).apply() }

    /** "auto", "light" or "dark". */
    var appearance: String
        get() = p.getString("app.appearance", "auto") ?: "auto"
        set(v) { p.edit().putString("app.appearance", v).apply() }

    /** Guest safe mode level: 0 listen only (default), 1 band info, 2 history peek. */
    var testMode: Int
        get() = p.getInt("band.testMode", 0).coerceIn(0, 2)
        set(v) { p.edit().putInt("band.testMode", v).apply() }

    companion object {
        private const val KEY_LANG = "app.language"

        /** The activity's context in the chosen language (and direction). */
        fun localized(base: Context): Context {
            val lang = AppPrefs(base).language
            val locale = Locale.forLanguageTag(if (lang == "ar") "ar-SA" else "en")
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            config.setLayoutDirection(locale)
            return base.createConfigurationContext(config)
        }
    }
}

/** Shows numbers the way the person chose. Text is built with Western digits and converted last. */
object Digits {
    fun display(s: String, arabic: Boolean): String {
        if (!arabic) return s
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(if (c in '0'..'9') ('٠' + (c - '0')) else c)
        return sb.toString()
    }
}
