package com.wateen.core

import com.wateen.core.ai.AIClient
import com.wateen.core.ai.AIConfig
import com.wateen.core.ai.AIMessage
import com.wateen.core.ai.AIProvider
import com.wateen.core.ai.MealEstimate
import com.wateen.core.analytics.Epoch
import com.wateen.core.analytics.SleepAnalyzer
import com.wateen.core.cycle.CycleModel
import com.wateen.core.demo.DemoData
import com.wateen.core.nutrition.FoodLibrary
import com.wateen.core.nutrition.OpenFoodFacts
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import org.json.JSONObject
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// CoreTests.swift and DemoDataTests.swift, ported.

class CoreParityTest {
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private val cal = WCalendar(riyadh)
    private fun d(m: Int, day: Int, h: Int = 12, min: Int = 0) = Date(ZonedDateTime.of(2026, m, day, h, min, 0, 0, riyadh).toEpochSecond().toDouble())

    private fun loadFoods() {
        if (FoodLibrary.all.isNotEmpty()) return
        val f = listOfNotNull(System.getenv("WATEEN_ROOT")?.let { "$it/Packages" }, "../../Packages", "../Packages", "Packages").map { File(it, "WateenCore/Sources/WateenCore/Nutrition/FoodLibraryData.swift") }
            .first { it.exists() }
        FoodLibrary.load(f.readText())
    }

    @Test fun foodLibrary() {
        loadFoods()
        val all = FoodLibrary.all
        assertTrue(all.size > 350)
        assertEquals(all.size, all.map { it.id }.toSet().size)
        assertTrue(all.all { it.arabicName != null && it.arabicServing != null && it.category != null })
        for (f in all.filter { it.kcal >= 60 }) assertEquals(1.0, (f.protein * 4 + f.carbs * 4 + f.fat * 9) / f.kcal, 0.3, "${f.name} ${f.serving}")
        assertEquals(80.0, all.first { it.name == "Red Bull" }.caffeine)
        assertNull(all.first { it.name == "Apple" }.caffeine)
        assertEquals(true, FoodLibrary.search("بيض").first().arabicName?.startsWith("بيض"))
        assertFalse(FoodLibrary.search("pizza").isEmpty())
        assertEquals(15, FoodLibrary.categories.size)
    }

    @Test fun arabicSearch() {
        loadFoods()
        val kabsa = FoodLibrary.all.first { it.name == "Chicken kabsa" }
        assertTrue(kabsa.matches("كبسة")); assertTrue(kabsa.matches("كبسه")); assertTrue(kabsa.matches("KABSA"))
        assertTrue(FoodLibrary.all.first { it.name == "Lamb mandi" }.matches("مندي"))
        assertFalse(kabsa.matches("shawarma"))
    }

    @Test fun openFoodFacts() {
        val json = """{"status":1,"product":{"product_name":"Fresh Milk","product_name_ar":"حليب طازج","brands":"Almarai, Al Marai",
         "serving_size":"200 ml","serving_quantity":200,
         "nutriments":{"energy-kcal_100g":62,"energy-kcal_serving":124,"proteins_serving":6.4,"carbohydrates_serving":9.6,"fat_serving":6.0}}}"""
        val item = OpenFoodFacts.parse(json, "6281007000000")!!
        assertEquals(124.0, item.kcal); assertEquals("حليب طازج", item.arabicName); assertEquals("Almarai", item.brand); assertEquals("200 ml", item.serving)
        assertNull(OpenFoodFacts.parse("""{"status":0}""", "1"))
        assertNull(OpenFoodFacts.productURL("12"))
    }

    @Test fun cycle() {
        val model = CycleModel(listOf(d(9, 1), d(9, 29), d(10, 27)), calendar = cal)
        assertEquals(28, model.averageLength)
        assertEquals(1, model.day(d(10, 27)))
        assertEquals(CycleModel.Phase.MENSTRUAL, model.phase(d(10, 28)))
        assertEquals(CycleModel.Phase.OVULATION, model.phase(d(11, 9)))
        assertEquals(CycleModel.Phase.LUTEAL, model.phase(d(11, 15)))
        assertEquals(24, cal.dayOfMonth(model.nextPeriod(d(11, 15))!!))
        assertNull(CycleModel(emptyList(), calendar = cal).day(d(11, 1)))
    }

    @Test fun anthropicRequestAndParse() {
        val r = AIClient(AIConfig(AIProvider.ANTHROPIC, "k", "claude-opus-5-5")).makeRequest("s", listOf(AIMessage(AIMessage.Role.USER, "hi")), 100)
        assertEquals("k", r.headers["x-api-key"]); assertEquals("2026-10-21", r.headers["anthropic-version"])
        val body = JSONObject(r.body)
        assertEquals("claude-opus-5-5", body.getString("model")); assertFalse(body.has("temperature"))
        assertEquals("Hello", AIClient.parseReply(AIProvider.ANTHROPIC, """{"content":[{"type":"thinking","thinking":""},{"type":"text","text":"Hello"}],"stop_reason":"end_turn"}"""))
        assertFailsWith<Exception> { AIClient.parseReply(AIProvider.ANTHROPIC, """{"content":[],"stop_reason":"refusal"}""") }
    }

    @Test fun openAIAndGemini() {
        assertEquals("Hi", AIClient.parseReply(AIProvider.OPENAI, """{"choices":[{"message":{"role":"assistant","content":"Hi"}}]}"""))
        assertEquals("Hey", AIClient.parseReply(AIProvider.GEMINI, """{"candidates":[{"content":{"parts":[{"text":"Hey"}]}}]}"""))
        val compat = AIClient(AIConfig(AIProvider.COMPATIBLE, "k", "m", "https://openrouter.ai/api/v1/"))
        assertEquals("https://openrouter.ai/api/v1/chat/completions", compat.makeRequest("", emptyList(), 1).url)
    }

    @Test fun mealEstimate() {
        val e = MealEstimate.parse("Sure! {\"name\":\"Chicken kabsa\",\"kcal\":650.4,\"protein\":38,\"carbs\":\"80 g\",\"fat\":19,\"note\":\"One plate\"}")!!
        assertEquals(650.0, e.kcal); assertEquals(80.0, e.carbs)
        assertNull(MealEstimate.parse("no json"))
    }

    @Test fun demoNightsLookReal() {
        val end = Date(ZonedDateTime.of(2026, 11, 28, 21, 0, 0, 0, riyadh).toEpochSecond().toDouble())
        val set = DemoData.make(end, days = 5, calendar = cal)
        assertEquals(5, set.whoop.days.size)
        assertEquals(5, set.screenshots.size)
        assertTrue(set.records.size > 5 * 20_000)
        val wakeDay = cal.startOfDay(end)
        val recs = set.records.filter { it.time >= wakeDay.addingTimeInterval(-6.0 * 3600) && it.time < wakeDay.addingTimeInterval(14.0 * 3600) }
        val n = SleepAnalyzer.analyze(Epoch.build(recs))
        assertNotNull(n)
        assertTrue(n.asleepMinutes > 280 && n.asleepMinutes < 560)
        assertNotNull(n.rmssd); assertNotNull(n.restingHR); assertFalse(n.lowQuality)
        val again = DemoData.make(end, days = 5, calendar = cal)
        assertEquals(set.whoop.days.map { it.recovery }, again.whoop.days.map { it.recovery })
        // Printed so the same values can be checked in the Swift tests.
        println("DEMO-GOLDEN recovery=" + set.whoop.days.map { it.recovery } + " records=" + set.records.size +
            " asleep=" + n.asleepMinutes + " rmssd=" + n.rmssd + " rhr=" + n.restingHR)
        assertTrue(abs(n.efficiency) <= 1)
    }
}

class StoreCodingTest {
    @org.junit.Test fun nightsAndImportsRoundTrip() {
        val cal = com.wateen.core.time.WCalendar(java.time.ZoneId.of("Asia/Riyadh"))
        val set = com.wateen.core.demo.DemoData.make(end = com.wateen.core.time.Date(1795975200.0), days = 3, calendar = cal)
        val s = com.wateen.core.store.WJson.encodeToString(com.wateen.core.importer.WhoopImport.serializer(), set.whoop)
        val back = com.wateen.core.store.WJson.decodeFromString(com.wateen.core.importer.WhoopImport.serializer(), s)
        kotlin.test.assertEquals(set.whoop, back)
        val n = set.whoop.nights
        val ns = com.wateen.core.store.WJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(com.wateen.core.analytics.SleepNight.serializer()), n)
        kotlin.test.assertEquals(n, com.wateen.core.store.WJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(com.wateen.core.analytics.SleepNight.serializer()), ns))
        val shots = set.screenshots
        val ss = com.wateen.core.store.WJson.encodeToString(kotlinx.serialization.builtins.ListSerializer(com.wateen.core.bakeoff.ReferenceStages.serializer()), shots)
        val sb = com.wateen.core.store.WJson.decodeFromString(kotlinx.serialization.builtins.ListSerializer(com.wateen.core.bakeoff.ReferenceStages.serializer()), ss)
        kotlin.test.assertEquals(shots.map { it.segments }, sb.map { it.segments })
    }
}
