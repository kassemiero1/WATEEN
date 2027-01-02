package com.wateen.shared.health

import com.wateen.shared.band.MotionState
import com.wateen.shared.time.Moment
import kotlinx.serialization.Serializable

/**
 * Asleep or awake at [at], from the band's last minutes alone. Port of AsleepNow.swift. Shown to friends only: no score reads it, and the
 * night itself is still found by SleepAnalyzer once it is over. [since]: when that began; null when it was so from the first minute looked at.
 *
 * Asleep: the last 12 minutes mostly (80%) without movement and with the heart rate within 20 of the usual resting rate. Awake again: less than
 * half of the last 10. Chosen on 1-15 Dec 2026 against WHOOP's sleep times and then scored once on 16-30 Dec: right 95% of the time, all
 * 20 sleeps seen, sleep noticed 12 minutes in and waking 5 minutes after (the middle of each).
 */
@Serializable
data class AsleepNow(val asleep: Boolean, val since: Moment?, val at: Moment) {
    companion object {
        private const val IN = 24; private const val OUT = 20; private const val GAP = 40

        /** [resting]: the usual resting heart rate, when there is one. Null when the band wasn't worn for the last minutes, or sends heart rate only. */
        fun of(epochs: List<Epoch>, resting: Double?): AsleepNow? {
            val e = epochs.filter { it.bpm != null }.sortedBy { it.start.t }
            if (e.isEmpty()) return null
            val first = (e.first().start.t / 30).toLong(); val n = ((e.last().start.t / 30).toLong() - first + 1).toInt()
            if (n > 20_000) return null
            val worn = BooleanArray(n); val calm = BooleanArray(n); val limit = (resting ?: 62.0) + 20
            for (x in e) { val i = ((x.start.t / 30).toLong() - first).toInt(); worn[i] = true; calm[i] = (x.motion == null || x.motion == MotionState.STILL || x.motion == MotionState.SLEEP) && (x.movement ?: 1.0) < SleepAnalyzer.MOVEMENT_THRESHOLD && x.bpm!! <= limit }
            fun count(of: BooleanArray, i: Int, last: Int) = (maxOf(0, i - last + 1)..i).count { of[it] }
            var asleep = false; var since: Int? = null; var missing = 0
            for (i in 0 until n) {
                missing = if (worn[i]) 0 else missing + 1
                if (missing > GAP) { if (asleep) since = null; asleep = false; continue }
                if (asleep) { val w = count(worn, i, OUT); if (w >= 0.7 * OUT && count(calm, i, OUT) <= 0.5 * w) { asleep = false; since = i - OUT / 2 } }
                else { val w = count(worn, i, IN); if (w >= 0.7 * IN && count(calm, i, IN) >= 0.8 * w) { asleep = true; since = maxOf(0, i - IN + 1) } }
            }
            // Too little to say: the band was only just put on, or sends no movement.
            if (!asleep && count(worn, n - 1, OUT) < 0.7 * OUT || e.takeLast(OUT).none { it.movement != null }) return null
            fun moment(i: Int) = Moment((first + i) * 30.0)
            return AsleepNow(asleep, since?.let(::moment), moment(n - 1))
        }

        /** The middle resting heart rate of the last 14 nights, once there are 3. */
        fun resting(nights: List<SleepNight>): Double? = nights.mapNotNull { it.restingHR }.takeLast(14).takeIf { it.size >= 3 }?.let { Stats.percentile(it, 50.0) }
    }
}
