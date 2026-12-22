package com.wateen.shared.band

import com.wateen.shared.time.Moment
import kotlinx.serialization.Serializable

/** The band's own flag for each second. */
enum class MotionState(val raw: Int) {
    WAKE(0), STILL(1), SLEEP(2), UP(3);
    companion object { fun of(raw: Int): MotionState? = entries.firstOrNull { it.raw == raw } }
}

/** One second of band data. */
@Serializable
data class BandRecord(
    val time: Moment,
    val bpm: Int?,
    /** Beat-to-beat intervals, ms. */
    val rr: List<Double> = emptyList(),
    val steps: Int? = null,
    /** 0 still, 1 walk, 2 run. */
    val activity: Int? = null,
    val skinTemp: Double? = null,
    val motion: MotionState? = null,
    /** Gravity-removed acceleration (g). */
    val accel: Double? = null,
)
