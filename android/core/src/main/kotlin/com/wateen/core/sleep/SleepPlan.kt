package com.wateen.core.sleep

import com.wateen.core.intake.CaffeineDose
import com.wateen.core.intake.CaffeineModel
import java.time.Instant
import java.time.ZoneId

// Ported from WateenCore/Sleep/SleepPlan.swift. Tonight's plan from the wake
// time, the sleep need and the caffeine model:
//   bedtime = wake - need - time to fall asleep; wind down = bedtime - 30 min;
//   last meal = bedtime - 3 h; coffee cut-off = latest time a 95 mg coffee
//   still leaves you under the sleep-safe level at bedtime.

class SleepPlan(
    nowMs: Long, wakeMinutes: Int, needHours: Double, latencyMinutes: Double = 15.0,
    caffeine: CaffeineModel, doses: List<CaffeineDose>, threshold: Double,
    coffeeMG: Double = 95.0, zone: ZoneId = ZoneId.systemDefault(),
) {
    val wakeMs: Long
    val bedtimeMs: Long
    val windDownMs: Long
    val lastMealMs: Long
    /** null = a coffee from now on would still be above the threshold at bedtime. */
    val coffeeCutoffMs: Long?
    val caffeineAtBedtime: Double

    init {
        val day = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate().atStartOfDay(zone)
        var wake = day.plusMinutes(wakeMinutes.toLong())
        if (wake.toInstant().toEpochMilli() <= nowMs + 3 * 3_600_000) wake = wake.plusDays(1)
        wakeMs = wake.toInstant().toEpochMilli()
        val bed = wakeMs - (needHours * 3_600_000 + latencyMinutes * 60_000).toLong()
        bedtimeMs = bed
        windDownMs = bed - 30 * 60_000
        lastMealMs = bed - 3 * 3_600_000
        caffeineAtBedtime = caffeine.amount(bed, doses)

        var cutoff: Long? = null
        var t = bed - 300_000
        while (t >= nowMs) {
            val all = doses + CaffeineDose(coffeeMG, t)
            val peak = listOf(0L, 1_800_000L, 3_600_000L, 5_400_000L).maxOf { caffeine.amount(bed + it, all) }
            if (peak <= threshold) { cutoff = t; break }
            t -= 300_000
        }
        coffeeCutoffMs = cutoff?.let { Math.floorDiv(it, 300_000L) * 300_000L }
    }
}
