package com.wateen.core.nutrition

import kotlin.math.max
import kotlin.math.roundToLong

// Ported from WateenCore/Nutrition/EnergyTarget.swift.
// Resting energy: Mifflin-St Jeor (men +5, women -161), times activity, then
// a goal adjustment. Protein by body weight, fat 27 % of calories, carbs the rest.

enum class BiologicalSex { MALE, FEMALE }

enum class ActivityLevel(val raw: String, val factor: Double, val title: String) {
    SEDENTARY("sedentary", 1.2, "Mostly sitting"),
    LIGHT("light", 1.375, "Light (1-3 workouts a week)"),
    MODERATE("moderate", 1.55, "Moderate (3-5 a week)"),
    ACTIVE("active", 1.725, "Active (6-7 a week)"),
    VERY_ACTIVE("veryActive", 1.9, "Very active (hard daily training)");

    companion object { fun of(raw: String?) = entries.firstOrNull { it.raw == raw } ?: MODERATE }
}

enum class WeightGoal(val raw: String, val multiplier: Double, val proteinPerKg: Double, val title: String, val detail: String) {
    LOSE("lose", 0.8, 2.0, "Lose weight", "About 20% under maintenance."),
    CUT("cut", 0.8, 2.2, "Cut", "About 20% under maintenance, high protein to keep muscle."),
    RECOMP("recomp", 0.95, 2.2, "Recomp", "Slightly under maintenance, high protein. Lose fat and build muscle slowly."),
    MAINTAIN("maintain", 1.0, 1.6, "Maintain", "Eat what you burn."),
    MUSCLE("muscle", 1.08, 2.0, "Gain muscle", "A small surplus (lean bulk) for muscle with little fat."),
    GAIN("gain", 1.15, 1.8, "Bulk", "A bigger surplus to gain size and strength faster.");

    companion object { fun of(raw: String?) = entries.firstOrNull { it.raw == raw } ?: MAINTAIN }
}

private fun Double.roundHalfUp(): Double = Math.round(this).toDouble()

class EnergyTarget(sex: BiologicalSex, age: Int, heightCm: Double, weightKg: Double, activity: ActivityLevel, goal: WeightGoal) {
    val restingKcal: Double
    val maintenanceKcal: Double
    val kcal: Double
    val proteinG: Double
    val carbsG: Double
    val fatG: Double

    init {
        val base = 10 * weightKg + 6.25 * heightCm - 5 * age
        val bmr = base + if (sex == BiologicalSex.MALE) 5 else -161
        restingKcal = bmr
        maintenanceKcal = bmr * activity.factor
        val floor = if (sex == BiologicalSex.MALE) 1500.0 else 1200.0
        val target = max(floor, maintenanceKcal * goal.multiplier)
        kcal = (target / 10).roundHalfUp() * 10
        proteinG = (weightKg * goal.proteinPerKg).roundHalfUp()
        fatG = (kcal * 0.27 / 9).roundHalfUp()
        carbsG = max(0.0, ((kcal - proteinG * 4 - fatG * 9) / 4).roundHalfUp())
    }
}
