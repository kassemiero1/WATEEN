package com.wateen.shared.health

import com.wateen.shared.band.MotionState
import com.wateen.shared.time.Moment
import kotlin.test.*

/** AsleepNowTests.swift checks the same nights. */
class AsleepNowTest {
    private val t0 = 1_798_840_000.0 - 1_798_840_000.0 % 30
    /** Minutes of calm (true) or moving (false), or no band (null), one after the other. */
    private fun run(vararg parts: Pair<Int, Boolean?>, bpm: Double = 55.0, movement: Boolean = true): List<Epoch> {
        var i = 0
        return parts.flatMap { (m, calm) -> (0 until m * 2).mapNotNull { val at = Moment(t0 + 30 * i++); if (calm == null) null else Epoch(at, if (calm) bpm else 85.0, movement = if (!movement) null else if (calm) 0.007 else 0.09, motion = if (!movement) null else if (calm) MotionState.SLEEP else MotionState.UP) } }
    }
    private fun at(minute: Double) = Moment(t0 + minute * 60)

    @Test fun fallsAsleepWakesAndSaysSinceWhen() {
        assertEquals(AsleepNow(false, null, at(59.5)), AsleepNow.of(run(60 to false), 55.0))
        assertEquals(false, AsleepNow.of(run(60 to false, 9 to true), 55.0)?.asleep)
        val asleep = AsleepNow.of(run(60 to false, 90 to true), 55.0)!!
        assertTrue(asleep.asleep); assertEquals(at(149.5), asleep.at); assertTrue(kotlin.math.abs(asleep.since!!.since(at(60.0))) <= 180)
        // Turning over for 4 minutes isn't waking; getting up is.
        assertEquals(asleep.since, AsleepNow.of(run(60 to false, 90 to true, 4 to false, 20 to true), 55.0)!!.since)
        val up = AsleepNow.of(run(60 to false, 90 to true, 30 to false), 55.0)!!
        assertFalse(up.asleep); assertTrue(kotlin.math.abs(up.since!!.since(at(150.0))) <= 60)
    }

    @Test fun lyingStillWithAFastHeartIsAwake() { assertEquals(false, AsleepNow.of(run(60 to true, bpm = 80.0), 55.0)?.asleep); assertEquals(true, AsleepNow.of(run(60 to true, bpm = 80.0), 62.0)?.asleep) }

    @Test fun saysNothingWithoutEnoughToGoOn() {
        assertNull(AsleepNow.of(emptyList(), null)); assertNull(AsleepNow.of(run(5 to false), null))
        // Heart rate alone can't tell, and a band taken off for half an hour starts over.
        assertNull(AsleepNow.of(run(120 to true, movement = false), 55.0)); assertNull(AsleepNow.of(run(120 to true, 30 to null, 3 to true), 55.0))
        assertNull(AsleepNow.of(run(120 to true, 30 to null, 60 to false), 55.0)!!.since)
    }
}
