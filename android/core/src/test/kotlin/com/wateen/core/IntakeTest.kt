package com.wateen.core

import com.wateen.core.intake.CaffeineDose
import com.wateen.core.intake.CaffeineModel
import com.wateen.core.nutrition.ActivityLevel
import com.wateen.core.nutrition.BiologicalSex
import com.wateen.core.nutrition.EnergyTarget
import com.wateen.core.nutrition.WeightGoal
import com.wateen.core.ramadan.FastingDay
import com.wateen.core.sleep.SleepPlan
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class IntakeTest {
    private val riyadh = ZoneId.of("Asia/Riyadh")
    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(2026, 11, 29, h, m, 0, 0, riyadh).toInstant().toEpochMilli()

    @Test fun caffeineHalvesEveryHalfLife() {
        val m = CaffeineModel(5.0)
        val d = listOf(CaffeineDose(100.0, at(8)))
        assertEquals(100.0, m.amount(at(8), d), 1e-9)
        assertEquals(50.0, m.amount(at(13), d), 1e-6)
        assertEquals(0.0, m.amount(at(7), d), 1e-9)
        val below = m.timeBelow(50.0, at(8), d)!!
        assertTrue(abs(below - at(13)) < 2_000)
    }

    @Test fun energyTargetMatchesSwift() {
        // 30-year-old man, 175 cm, 75 kg, moderate, maintain: BMR 1698.75, x1.55 = 2633.06 -> 2630.
        val t = EnergyTarget(BiologicalSex.MALE, 30, 175.0, 75.0, ActivityLevel.MODERATE, WeightGoal.MAINTAIN)
        assertEquals(1698.75, t.restingKcal, 1e-9)
        assertEquals(2630.0, t.kcal)
        assertEquals(120.0, t.proteinG)
        assertEquals(79.0, t.fatG)
        assertEquals(360.0, t.carbsG)
    }

    @Test fun sleepPlanBedtime() {
        val p = SleepPlan(at(14), 7 * 60, 8.0, caffeine = CaffeineModel(5.0), doses = emptyList(), threshold = 50.0, zone = riyadh)
        assertEquals(at(22, 45), p.bedtimeMs)
        assertEquals(at(22, 15), p.windDownMs)
        assertNotNull(p.coffeeCutoffMs)
    }

    @Test fun fastingDay() {
        val f = FastingDay(at(12), 4 * 60 + 45, 17 * 60 + 15, riyadh)
        assertEquals(FastingDay.State.FASTING, f.state)
        assertEquals(at(17, 15), f.nextChangeMs)
        val e = FastingDay(at(20), 4 * 60 + 45, 17 * 60 + 15, riyadh)
        assertEquals(FastingDay.State.EATING, e.state)
    }
}
