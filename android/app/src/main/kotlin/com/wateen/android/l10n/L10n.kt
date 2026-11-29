package com.wateen.android.l10n

import android.content.Context
import org.json.JSONObject
import java.util.Locale

// MARK: In-app language, the same text as the iPhone app
//
// The iPhone app's string catalog (Wateen/Resources/Localizable.xcstrings,
// English keys with reviewed Saudi Arabic values) is copied into the APK at
// build time, so both apps always show the same words. tr() looks a key up in
// the chosen language, formats it like Swift's String(format:) (%@ text, %lld
// whole numbers), fixes Arabic counted nouns and converts digits last.
// A few platform words are swapped for Android (iPhone -> phone, Apple Health
// -> Health Connect).

enum class AppLanguage(val raw: String) {
    SYSTEM("system"), ENGLISH("english"), ARABIC("arabic");

    val nativeName: String get() = if (this == ARABIC) "العربية" else "English"

    companion object {
        const val KEY = "app.language"
        val choices = listOf(ENGLISH, ARABIC)
        fun of(raw: String?) = entries.firstOrNull { it.raw == raw } ?: SYSTEM
        fun resolved(raw: String?): AppLanguage = when (of(raw)) {
            ENGLISH -> ENGLISH
            ARABIC -> ARABIC
            SYSTEM -> if (Locale.getDefault().language == "ar") ARABIC else ENGLISH
        }
    }
}

enum class AppDigits(val raw: String) {
    WESTERN("western"), ARABIC("arabic");

    /** The choice shown in its own digits. */
    val sample: String get() = if (this == ARABIC) "١٢٣" else "123"

    companion object {
        const val KEY = "app.digits"
        fun of(raw: String?) = entries.firstOrNull { it.raw == raw } ?: WESTERN
    }
}

object L10n {
    @Volatile var isArabic = false; private set
    @Volatile var arabicDigits = false; private set
    private var table: Map<String, String> = emptyMap()

    /** Loads the catalog once and reads the saved language and digits. */
    fun init(context: Context) {
        if (table.isEmpty()) {
            table = runCatching {
                val json = context.assets.open("Localizable.xcstrings").bufferedReader().use { it.readText() }
                val strings = JSONObject(json).getJSONObject("strings")
                buildMap {
                    for (key in strings.keys()) {
                        val ar = strings.optJSONObject(key)?.optJSONObject("localizations")?.optJSONObject("ar")
                            ?.optJSONObject("stringUnit")?.optString("value")
                        if (!ar.isNullOrEmpty()) put(key, ar)
                        // English values that differ from their key ("Light (appearance)" -> "Light").
                        val en = strings.optJSONObject(key)?.optJSONObject("localizations")?.optJSONObject("en")
                            ?.optJSONObject("stringUnit")?.optString("value")
                        if (!en.isNullOrEmpty() && en != key) english[key] = en
                    }
                }
            }.getOrDefault(emptyMap())
        }
        refresh(context)
    }

    fun refresh(context: Context) {
        val p = context.getSharedPreferences("wateen", Context.MODE_PRIVATE)
        isArabic = AppLanguage.resolved(p.getString(AppLanguage.KEY, null)) == AppLanguage.ARABIC
        arabicDigits = isArabic && AppDigits.of(p.getString(AppDigits.KEY, null)) == AppDigits.ARABIC
    }

    /** For tests and previews. */
    fun set(arabic: Boolean, arabicDigits: Boolean) { isArabic = arabic; this.arabicDigits = arabic && arabicDigits }

    private val english = HashMap<String, String>()

    fun lookup(key: String): String = if (isArabic) table[key] ?: AndroidStrings.arabic[key] ?: key else english[key] ?: key

    fun platform(s: String): String {
        if (isArabic) {
            return s.replace("هالآيفون", "هالجوال").replace("الآيفون", "الجوال").replace("آيفون", "جوال")
                .replace("Apple Health", "Health Connect").replace("iPhone", "الجوال").replace("iOS", "أندرويد")
        }
        return s.replace("this iPhone", "this phone").replace("the iPhone", "the phone").replace("iPhone's", "phone's")
            .replace("iPhone", "phone").replace("Apple Health", "Health Connect").replace("iOS", "Android")
    }
}

/** Swift-style format: %@ text, %lld / %d whole numbers, %% percent, positional %1$@. */
fun swiftFormat(format: String, args: Array<out Any?>): String {
    val out = StringBuilder()
    var i = 0
    var next = 0
    while (i < format.length) {
        val c = format[i]
        if (c != '%' || i + 1 >= format.length) { out.append(c); i++; continue }
        var j = i + 1
        if (format[j] == '%') { out.append('%'); i = j + 1; continue }
        var index: Int? = null
        val pos = Regex("^(\\d+)\\$").find(format.substring(j))
        if (pos != null) { index = pos.groupValues[1].toInt() - 1; j += pos.value.length }
        val spec = Regex("^(@|lld|ld|d|lu|u|f|\\.\\d+f)").find(format.substring(j))
        if (spec == null) { out.append(c); i++; continue }
        val arg = args.getOrNull(index ?: next++)
        out.append(
            when (val s = spec.value) {
                "@" -> arg?.toString() ?: ""
                "f" -> String.format(Locale.US, "%f", (arg as? Number)?.toDouble() ?: 0.0)
                else -> if (s.endsWith("f")) String.format(Locale.US, "%${s}", (arg as? Number)?.toDouble() ?: 0.0)
                else ((arg as? Number)?.toLong() ?: 0L).toString()
            },
        )
        i = j + spec.value.length
    }
    return out.toString()
}

/** Text in the app's language, built like the iPhone app's tr(). */
fun tr(key: String, vararg args: Any?): String {
    val format = L10n.lookup(key)
    val text = (if (args.isEmpty()) format else swiftFormat(format, args)).latinDigits()
    val counted = if (L10n.isArabic && args.isNotEmpty()) ArabicCount.fix(text) else text
    return L10n.platform(counted).displayDigits()
}

/** Arabic counted nouns: 1 يوم, يومين, 3–10 أيام, 11+ يوم. */
object ArabicCount {
    private val nouns = listOf(
        Triple("يوم", "يومين", "أيام"), Triple("ليلة", "ليلتين", "ليالي"), Triple("ساعة", "ساعتين", "ساعات"),
        Triple("دقيقة", "دقيقتين", "دقائق"), Triple("أسبوع", "أسبوعين", "أسابيع"), Triple("شهر", "شهرين", "أشهر"),
        Triple("تمرين", "تمرينين", "تمارين"), Triple("مرة", "مرتين", "مرات"),
    )

    fun fix(text: String): String {
        var out = text
        for ((one, two, few) in nouns) {
            val re = Regex("(?<![0-9.,])([0-9]+) ($one|$few)(?![\\p{L}])")
            out = re.replace(out) { m ->
                val n = m.groupValues[1].toIntOrNull() ?: 0
                when (n) {
                    2 -> two
                    in 3..10 -> "$n $few"
                    else -> "$n $one"
                }
            }
        }
        return out
    }
}

/** Arabic-Indic and Persian digits and separators turned into Western ones. */
fun String.latinDigits(): String {
    val sb = StringBuilder(length)
    for (ch in this) {
        when (ch) {
            in '٠'..'٩' -> sb.append('0' + (ch - '٠'))
            in '۰'..'۹' -> sb.append('0' + (ch - '۰'))
            '٫' -> sb.append('.')
            '٬' -> sb.append(',')
            '٪' -> sb.append('%')
            else -> sb.append(ch)
        }
    }
    return sb.toString()
}

/**
 * Western digits turned into Arabic-Indic, with ٫ ٬ ٪ between or after digits.
 * Digits that belong to Latin names stay: gpt-4o, SpO2, v1, "Whoop 5.0".
 */
fun String.arabicIndicDigits(): String {
    val chars = this
    fun isDigit(i: Int) = i in chars.indices && chars[i] in '0'..'9'
    fun isLatin(i: Int) = i in chars.indices && (chars[i] in 'a'..'z' || chars[i] in 'A'..'Z')
    val keep = BooleanArray(chars.length)
    var i = 0
    while (i < chars.length) {
        if (!isDigit(i)) { i++; continue }
        var j = i
        while (j < chars.length && (isDigit(j) || ((chars[j] == '.' || chars[j] == ',') && isDigit(j + 1)))) j++
        val before = chars.substring(maxOf(0, i - 6), i)
        if (isLatin(i - 1) || isLatin(j) || (i >= 1 && chars[i - 1] == '-' && isLatin(i - 2)) || before.endsWith("Whoop ")) {
            for (k in i until j) keep[k] = true
        }
        i = j
    }
    val sb = StringBuilder(length)
    for (k in chars.indices) {
        val c = chars[k]
        when {
            keep[k] -> sb.append(c)
            c in '0'..'9' -> sb.append('٠' + (c - '0'))
            c == '.' && isDigit(k - 1) && isDigit(k + 1) -> sb.append('٫')
            c == ',' && isDigit(k - 1) && isDigit(k + 1) -> sb.append('٬')
            c == '%' && isDigit(k - 1) -> sb.append('٪')
            else -> sb.append(c)
        }
    }
    return sb.toString()
}

/** The digits the person chose. Use on every number shown. */
fun String.displayDigits(): String = if (L10n.arabicDigits) latinDigits().arabicIndicDigits() else latinDigits()
