package com.wateen.core.nutrition

import org.json.JSONObject
import java.text.Normalizer
import com.wateen.core.time.swiftRounded

// Nutrition/Food.swift + OpenFoodFacts.swift. The library table itself is
// the iPhone's FoodLibraryData.swift, read at runtime.

data class FoodItem(
    val name: String,
    val arabicName: String? = null,
    val serving: String,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val barcode: String? = null,
    val brand: String? = null,
    val arabicServing: String? = null,
    val caffeine: Double? = null,
    val category: String? = null,
) {
    val id: String get() = barcode ?: "$name|$serving"

    fun matches(query: String): Boolean {
        val q = fold(query)
        if (q.isEmpty()) return true
        return listOf(name, arabicName ?: "", brand ?: "").any { fold(it).contains(q) }
    }

    companion object {
        private val map = mapOf('أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ى' to 'ي', 'ة' to 'ه', 'ؤ' to 'و', 'ئ' to 'ي')

        /** Lowercase, strip diacritics and tashkeel, unify alef/ya/ta marbuta forms. */
        fun fold(s: String): String {
            // Map Arabic letters first (NFD would split أ into ا + hamza).
            val mapped = s.map { map[it] ?: it }.joinToString("")
            val nfd = Normalizer.normalize(mapped.lowercase(), Normalizer.Form.NFD)
            val sb = StringBuilder()
            for (ch in nfd) {
                val c = ch.code
                if (Character.getType(ch) == Character.NON_SPACING_MARK.toInt() && c !in 0x0600..0x06FF) continue
                if (c in 0x064B..0x0652 || c == 0x0640) continue
                sb.append(ch)
            }
            return Normalizer.normalize(sb, Normalizer.Form.NFC).trim()
        }
    }
}

object FoodLibrary {
    var categories: List<String> = emptyList(); private set
    var all: List<FoodItem> = emptyList(); private set

    /** Loads the iPhone's FoodLibraryData.swift source text. */
    fun load(swiftSource: String) {
        val cats = Regex("categories[^=]*=\\s*\\[(.*?)]", RegexOption.DOT_MATCHES_ALL).find(swiftSource)?.groupValues?.get(1)
            ?.let { Regex("\"((?:[^\"\\\\]|\\\\.)*)\"").findAll(it).map { m -> m.groupValues[1] }.toList() } ?: emptyList()
        categories = cats
        val table = Regex("\"\"\"\\s*\\n(.*?)\\n\\s*\"\"\"", RegexOption.DOT_MATCHES_ALL).find(swiftSource)?.groupValues?.get(1) ?: ""
        all = table.split("\n").mapNotNull { raw ->
            val line = raw.trim()
            val f = line.split("|")
            if (f.size != 11) return@mapNotNull null
            val c = f[0].toIntOrNull() ?: return@mapNotNull null
            if (c !in cats.indices) return@mapNotNull null
            val kcal = f[5].toDoubleOrNull() ?: return@mapNotNull null
            val p = f[6].toDoubleOrNull() ?: return@mapNotNull null
            val carbs = f[7].toDoubleOrNull() ?: return@mapNotNull null
            val fat = f[8].toDoubleOrNull() ?: return@mapNotNull null
            FoodItem(f[1], f[2], f[3], kcal, p, carbs, fat, brand = f[10].ifEmpty { null }, arabicServing = f[4],
                caffeine = f[9].toDoubleOrNull(), category = cats[c])
        }
    }

    fun search(query: String): List<FoodItem> {
        val q = FoodItem.fold(query)
        val hits = all.filter { it.matches(query) }
        if (q.isEmpty()) return hits
        fun starts(f: FoodItem) = listOf(f.name, f.arabicName ?: "").any { FoodItem.fold(it).startsWith(q) }
        return hits.filter(::starts) + hits.filter { !starts(it) }
    }
}

object OpenFoodFacts {
    fun productURL(barcode: String): String? {
        val digits = barcode.filter { it.isDigit() }
        if (digits.length !in 6..14) return null
        return "https://world.openfoodfacts.org/api/v2/product/$digits.json?fields=product_name,product_name_ar,product_name_en,brands,serving_size,serving_quantity,nutriments"
    }

    fun parse(data: String, barcode: String): FoodItem? {
        val root = runCatching { JSONObject(data) }.getOrNull() ?: return null
        val status = root.opt("status")
        if (!(status == 1 || status == "success")) return null
        val p = root.optJSONObject("product") ?: return null
        val n = p.optJSONObject("nutriments") ?: JSONObject()
        fun num(key: String): Double? = when (val v = n.opt(key)) { is Number -> v.toDouble(); is String -> v.toDoubleOrNull(); else -> null }
        val servingQty = when (val v = p.opt("serving_quantity")) { is Number -> v.toDouble(); is String -> v.toDoubleOrNull(); else -> null }
        val hasServing = num("energy-kcal_serving") != null
        val suffix = if (hasServing) "_serving" else "_100g"
        val kcal = num("energy-kcal$suffix") ?: num("energy$suffix")?.let { it / 4.184 } ?: return null
        fun str(k: String) = p.optString(k).takeIf { p.has(k) && !p.isNull(k) && it.isNotEmpty() }
        val en = str("product_name_en")
        val generic = str("product_name")
        val ar = str("product_name_ar")
        val brand = str("brands")?.split(",")?.firstOrNull()?.trim()
        val serving = if (hasServing) (str("serving_size") ?: servingQty?.let { "${it.toInt()} g" } ?: "1 serving") else "100 g"
        return FoodItem(en ?: generic ?: ar ?: "Product $barcode", ar, serving, kcal.swiftRounded(), num("proteins$suffix") ?: 0.0,
            num("carbohydrates$suffix") ?: 0.0, num("fat$suffix") ?: 0.0, barcode = barcode, brand = brand)
    }
}
