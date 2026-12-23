package com.wateen.app.design

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import com.wateen.shared.band.Note
import java.util.Locale
import kotlinx.serialization.json.Json

/** The app's words in one language. Keys are the English text, as on the iPhone (tr() in WateenApp.swift). */
class Words(val arabic: Boolean, private val table: Map<String, String>, digits: Boolean = false) {
    /** Numbers show as ١٢٣. Only ever in Arabic, and only when chosen. */
    val arabicDigits = arabic && digits

    fun tr(key: String, vararg args: Any): String {
        val format = here(if (arabic) table[key] ?: key else english[key] ?: key, FROM_APPLE.containsMatchIn(key))
        if (args.isEmpty()) return format
        // Swift's %lld and %@ are Java's %d and %s.
        val text = format.let { f -> if (args.any { it is String }) f.replace("%lld", "%s").replace("\$lld", "\$s") else f }.replace("lld", "d").replace("%@", "%s").replace("\$@", "\$s").let { String.format(Locale.ROOT, it, *args) }
        return if (arabic) count(text) else text
    }

    /** A key with its own fillers, which may be words too. */
    fun tr(note: Note): String = tr(note.key, *note.args.map { if (it is Note) tr(it) else it }.toTypedArray())

    companion object {
        /** About Apple's own export, not this phone's Health Connect. In Arabic too: a title can come through here twice. */
        private val FROM_APPLE = Regex("import|export|history|استيراد|تصدير", RegexOption.IGNORE_CASE)

        /** The iPhone's sentences, said about this phone. */
        fun here(text: String, apple: Boolean = false): String = text.replace("آيفون", "جوال").replace(Regex("^iPhone"), "Phone").replace("iPhone", "phone").replace("'s Keychain", "'s secure storage").replace("in the Keychain", "in this phone's secure storage").replace("سلسلة المفاتيح", "خزنة الجوال الآمنة").let { if (apple) it else it.replace("Apple Health", "Health Connect") }

        fun load(context: Context, arabic: Boolean, digits: Boolean = false) = Words(arabic,
            if (arabic) context.assets.open("ar.json").use { Json.decodeFromString(it.reader().readText()) } else emptyMap(), digits)

        /** Keys that say more than their English. */
        private val english = mapOf("Light (appearance)" to "Light", "Caffeine (logged)" to "Caffeine")

        private val nouns = listOf(
            Triple("يوم", "يومين", "أيام"), Triple("ليلة", "ليلتين", "ليالي"), Triple("ساعة", "ساعتين", "ساعات"), Triple("دقيقة", "دقيقتين", "دقائق"),
            Triple("أسبوع", "أسبوعين", "أسابيع"), Triple("شهر", "شهرين", "أشهر"), Triple("تمرين", "تمرينين", "تمارين"), Triple("مرة", "مرتين", "مرات"),
        ).map { (one, two, few) -> Triple(one, two, few) to Regex("(?<![0-9.,])([0-9]+) ($one|$few)(?!\\p{L})") }

        /** Arabic counted nouns: 1 يوم, يومين, 3-10 أيام, 11 يوم. */
        fun count(text: String): String = nouns.fold(text) { t, (noun, rule) ->
            rule.replace(t) { m ->
                when (val n = m.groupValues[1].toLongOrNull() ?: 0) { 2L -> noun.second; in 3..10 -> "$n ${noun.third}"; else -> "$n ${noun.first}" }
            }
        }
    }
}

val LocalWords = staticCompositionLocalOf { Words(false, emptyMap()) }
val isArabic: Boolean @Composable @ReadOnlyComposable get() = LocalWords.current.arabic
@Composable @ReadOnlyComposable fun tr(key: String, vararg args: Any): String = LocalWords.current.tr(key, *args)
