package com.wateen.shared.imports

import com.wateen.shared.time.Moment
import kotlinx.serialization.Serializable

// What a WHOOP export holds, as in WhoopExport.swift.

@Serializable
data class WhoopDay(
    val cycleStart: Moment,
    val recovery: Double? = null,
    val restingHR: Double? = null,
    val hrv: Double? = null,
    val skinTemp: Double? = null,
    val spo2: Double? = null,
    val strain: Double? = null,
    val kcal: Double? = null,
    val maxHR: Double? = null,
    val avgHR: Double? = null,
    val sleepOnset: Moment? = null,
    val wakeOnset: Moment? = null,
    val asleepMin: Double? = null,
    val inBedMin: Double? = null,
    val lightMin: Double? = null,
    val deepMin: Double? = null,
    val remMin: Double? = null,
    val awakeMin: Double? = null,
    val sleepNeedMin: Double? = null,
    val efficiency: Double? = null,
    val respiratoryRate: Double? = null,
    val sleepPerformance: Double? = null,
    val sleepDebtMin: Double? = null,
    val sleepConsistency: Double? = null,
)

@Serializable
data class WhoopNap(
    val onset: Moment,
    val wake: Moment? = null,
    val asleepMin: Double? = null,
    val inBedMin: Double? = null,
    val lightMin: Double? = null,
    val deepMin: Double? = null,
    val remMin: Double? = null,
    val awakeMin: Double? = null,
)

@Serializable
data class WhoopWorkout(
    val start: Moment,
    val end: Moment? = null,
    val name: String,
    val strain: Double? = null,
    val kcal: Double? = null,
    val avgHR: Double? = null,
    val maxHR: Double? = null,
    val durationMin: Double? = null,
    val zoneMinutes: List<Double>? = null,
)
