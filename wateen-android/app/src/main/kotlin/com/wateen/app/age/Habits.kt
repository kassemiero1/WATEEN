package com.wateen.app.age

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.wateen.app.design.*
import com.wateen.shared.age.HealthspanInput
import com.wateen.shared.age.HealthspanProfile
import com.wateen.shared.age.WateenAge
import com.wateen.shared.time.Moment
import com.wateen.shared.time.roundedInt

// The words and scale of each habit (HealthspanInput on the iPhone).

val HealthspanInput.title get() = when (this) {
    HealthspanInput.SLEEP_HOURS -> "Hours of sleep"
    HealthspanInput.SLEEP_REGULARITY -> "Sleep consistency"
    HealthspanInput.ZONE_LOW -> "Time in HR zones 1–3 (weekly)"
    HealthspanInput.ZONE_HIGH -> "Time in HR zones 4–5 (weekly)"
    HealthspanInput.STRENGTH -> "Strength activity time (weekly)"
    HealthspanInput.STEPS -> "Steps"
    HealthspanInput.VO2_MAX -> "VO₂ max"
    HealthspanInput.RESTING_HR -> "RHR"
    HealthspanInput.LEAN_MASS -> "Lean body mass"
}

/** The number and its unit, which the page draws smaller. */
@Composable
fun HealthspanInput.parts(v: Double): Pair<String, String> {
    fun clock(minutes: Double) = minutes.roundedInt().let { "%d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) }
    return when (this) {
        HealthspanInput.SLEEP_HOURS -> clock(v * 60) to "h"
        HealthspanInput.ZONE_LOW, HealthspanInput.ZONE_HIGH, HealthspanInput.STRENGTH -> clock(v) to "h"
        HealthspanInput.SLEEP_REGULARITY, HealthspanInput.LEAN_MASS -> tr("%@%%", grouped(v)) to ""
        HealthspanInput.STEPS -> grouped(v) to "steps"
        HealthspanInput.VO2_MAX -> grouped(v) to "ml/kg/min"
        HealthspanInput.RESTING_HR -> grouped(v) to "bpm"
    }
}
@Composable
fun HealthspanInput.format(v: Double): String = parts(v).let { (value, unit) -> if (unit.isEmpty()) value else value + " " + tr(unit) }

val HealthspanInput.why get() = when (this) {
    HealthspanInput.SLEEP_HOURS -> "Sleeping under 7 hours is linked to higher risk. 7 to 9 hours is the target."
    HealthspanInput.SLEEP_REGULARITY -> "Going to bed and waking at the same times is linked to longer life, even more than sleep length. The target is 70%."
    HealthspanInput.ZONE_LOW -> "Moderate activity, like brisk walking. 100 minutes a week is the target, a little less as you get older. More keeps helping up to about 600."
    HealthspanInput.ZONE_HIGH -> "Hard effort, where talking is difficult. 10 minutes a week is the target, and more keeps helping."
    HealthspanInput.STRENGTH -> "40 minutes a week is the target. Lifting, pilates, yoga and HIIT all count. More than 2 hours adds nothing."
    HealthspanInput.STEPS -> "8,000 a day is the target, or 5,600 for older adults. Going up to about 10,000 still helps a little."
    HealthspanInput.VO2_MAX -> "Fitness is one of the strongest signs of a long life. The target depends on your age and sex."
    HealthspanInput.RESTING_HR -> "A lower resting heart rate during sleep usually means a fitter heart. The target is 60 for men and 64 for women."
    HealthspanInput.LEAN_MASS -> "More muscle for your weight is linked to longer life. Enter it from a body-composition scale."
}

val HealthspanInput.source get() = when (this) {
    HealthspanInput.SLEEP_HOURS -> "Cappuccio et al., Sleep 2010"
    HealthspanInput.SLEEP_REGULARITY -> "Windred et al., Sleep 2024"
    HealthspanInput.ZONE_LOW, HealthspanInput.ZONE_HIGH -> "Lee et al., Circulation 2022"
    HealthspanInput.STRENGTH -> "Momma et al., Br J Sports Med 2022"
    HealthspanInput.STEPS -> "Paluch et al., Lancet Public Health 2022; Banach et al., Eur J Prev Cardiol 2023"
    HealthspanInput.VO2_MAX -> "Kodama et al., JAMA 2009"
    HealthspanInput.RESTING_HR -> "Jensen et al., Heart 2013"
    HealthspanInput.LEAN_MASS -> "Jayedi et al., Int J Obes 2022"
}

/** The stretch its scale covers. */
val HealthspanInput.scale: ClosedFloatingPointRange<Double> get() = when (this) {
    HealthspanInput.SLEEP_REGULARITY -> 40.0..100.0; HealthspanInput.SLEEP_HOURS -> 5.0..8.0; HealthspanInput.ZONE_LOW -> 0.0..180.0; HealthspanInput.ZONE_HIGH -> 0.0..60.0
    HealthspanInput.STRENGTH -> 0.0..120.0; HealthspanInput.STEPS -> 0.0..16_000.0; HealthspanInput.VO2_MAX -> 15.0..70.0; HealthspanInput.RESTING_HR -> 40.0..80.0; HealthspanInput.LEAN_MASS -> 50.0..95.0
}

/** How much each tenth of its scale adds (above 0) or takes off (below 0), against the most it can. */
fun HealthspanInput.shades(p: HealthspanProfile): List<Double> {
    val r = scale; val years = List(10) { WateenAge.years(this, r.start + (r.endInclusive - r.start) * (it + 0.5) / 10, p.sex, p.years) }
    val most = maxOf(0.01, years.max()); val least = minOf(-0.01, years.min())
    return years.map { if (it > 0) it / most else -it / least }
}

@Composable
fun HealthspanInput.end(v: Double): String = when (this) {
    HealthspanInput.SLEEP_REGULARITY, HealthspanInput.LEAN_MASS -> "${v.toInt()}%"
    HealthspanInput.SLEEP_HOURS -> tr("%@h", "${v.toInt()}")
    HealthspanInput.ZONE_LOW, HealthspanInput.ZONE_HIGH, HealthspanInput.STRENGTH -> tr("%@h", "${(v / 60).toInt()}")
    HealthspanInput.STEPS -> if (isArabic) grouped(v) else "${(v / 1000).toInt()}K"
    HealthspanInput.VO2_MAX -> "${v.toInt()}"
    HealthspanInput.RESTING_HR -> if (isArabic) "${v.toInt()}" else "${v.toInt()}bpm"
}
