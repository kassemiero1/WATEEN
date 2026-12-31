package com.wateen.app.band

import com.wateen.shared.band.BandRecord
import com.wateen.shared.band.Channel
import com.wateen.shared.time.Moment
import java.io.File
import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BandStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private val folder by lazy { File(temp.root, "band") }
    private val master = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    private fun store() = BandStore(folder) { master }
    private val start = Moment(1_790_000_000.0)
    private fun seconds(range: IntRange) = range.map { BandRecord(start + it.toDouble(), 60 + it % 10, listOf(1000.0)) }
    private fun read(s: BandStore) = s.records(start - 90_000.0, start + 90_000.0)
    private fun recordFile() = folder.listFiles()!!.single { it.name.startsWith("records") }

    @Test fun keepsWhatWasSavedAfterARestart() {
        assertTrue(store().save(seconds(0..9)))
        assertTrue(store().save(seconds(10..19)))
        assertEquals(seconds(0..19), read(store()))
    }

    @Test fun aNightOverMidnightIsWhole() {
        val night = (0 until 9 * 3600 step 30).map { BandRecord(start + it.toDouble(), 55) }
        assertTrue(store().save(night))
        assertEquals(night.size, read(store()).size)
        assertEquals(10, store().records(start, start + 270.0).size)
    }

    @Test fun nothingReadableIsOnDisk() {
        val s = store(); s.save(seconds(0..99)); s.logRaw("SERIAL-LIKE-TEXT".toByteArray(), Channel.EVENTS, start); s.flushRaw()
        for (f in folder.listFiles()!!) assertFalse(f.name, "SERIAL-LIKE-TEXT" in f.readBytes().toString(Charsets.ISO_8859_1))
        val plain = com.wateen.shared.band.RecordCodec.encode(seconds(0..0)).toString(Charsets.ISO_8859_1)
        assertFalse(plain in recordFile().readBytes().toString(Charsets.ISO_8859_1))
    }

    @Test fun aBlockCutShortLosesOnlyItself() {
        store().save(seconds(0..9)); store().save(seconds(10..19))
        recordFile().apply { writeBytes(readBytes().dropLast(7).toByteArray()) }
        assertTrue(store().save(seconds(20..29)))
        assertEquals(seconds(0..9) + seconds(20..29), read(store()))
    }

    @Test fun damageInTheMiddleLosesOnlyThatBlock() {
        store().save(seconds(0..9)); val first = recordFile().length().toInt(); store().save(seconds(10..19))
        recordFile().apply { writeBytes(readBytes().also { it[first / 2] = (it[first / 2] + 1).toByte() }) }
        assertEquals(seconds(10..19), read(store()))
    }

    @Test fun aKeyThatCantBeOpenedNeverReplacesTheOldOne() {
        store().save(seconds(0..9)); val key = File(folder, "key.bin").readBytes()
        val broken = BandStore(folder) { throw GeneralSecurityException("keystore") }
        assertFalse(broken.save(seconds(10..19)))
        assertTrue(broken.records(start, start + 60.0).isEmpty())
        assertTrue(key.contentEquals(File(folder, "key.bin").readBytes()))
        assertEquals(seconds(0..9), read(store()))
    }

    @Test fun aLostKeyIsNotQuietlyReplaced() {
        store().save(seconds(0..9)); File(folder, "key.bin").delete()
        assertFalse(store().save(seconds(10..19)))
    }

    @Test fun eraseThenSaveAgain() {
        val s = store(); s.save(seconds(0..9)); s.eraseAll()
        assertTrue(read(s).isEmpty()); assertTrue(s.save(seconds(0..4))); assertEquals(5, read(store()).size)
    }

    @Test fun theDaysBeforeTheFirstUpdateAreKeptOnceAndErasedWithTheRest() {
        val s = store(); val cal = com.wateen.shared.time.Cal(); val d = cal.startOfDay(start)
        val old = com.wateen.shared.health.DaySummary(d, 5.0, 60, steps = 100); s.save(old, cal)
        assertTrue(s.keepDaysBefore()); s.save(old.copy(steps = 9000), cal); assertTrue(s.keepDaysBefore())
        fun kept() = File(folder, "days-before-update.sealed").readBytes()
        val first = kept(); s.save(old.copy(steps = 9500), cal); s.keepDaysBefore(); assertTrue(first.contentEquals(kept()))
        s.keepDayMarks(listOf(com.wateen.shared.health.SavedDays.Mark(d, "a", start))); assertEquals(1, store().dayMarks().size)
        s.eraseAll(); assertTrue(s.dayMarks().isEmpty() && s.days().isEmpty())
        // Nothing from before comes back with the next save.
        s.save(old.copy(day = cal.startOfDay(d, 1)), cal); s.keepDaysBefore(); s.keepDayMarks(emptyList())
        assertEquals(1, store().days().size)
    }

    @Test fun aNightSavedWithTheAverageGetsTheMiddleSkinTemperatureOnce() {
        val s = store(); val cal = com.wateen.shared.time.Cal()
        val bed = cal.startOfDay(start) + 3600.0; val hours = 5 * 3600
        fun night(from: Moment, source: String? = null) = com.wateen.shared.health.SleepNight(from, from + hours.toDouble(), emptyList(), 300.0, 1.0, 0.0, 0, emptyMap(), 50.0, 55.0, 33.0, source)
        s.save((0 until hours step 10).map { BandRecord(bed + it.toDouble(), 55, skinTemp = if (it % 1200 < 300) 30.0 else 34.0) })
        // One with its records, one whose records are gone, one from WHOOP.
        val gone = night(cal.startOfDay(start, -3) + 3600.0); val whoop = night(cal.startOfDay(start, -5) + 3600.0, "whoop")
        listOf(whoop, gone, night(bed)).forEach { s.save(it, cal) }
        s.updateSkinTemps()
        val want = listOf(whoop, gone, night(bed).copy(skinTemp = 34.0, skinTempMean = 33.0))
        assertEquals(want, s.nights())
        s.updateSkinTemps(); store().updateSkinTemps()
        assertEquals(want, store().nights())
    }

    @Test fun aNightSavedWithTheMiddleHeartRateGetsTheCalmOneOnceAndStrainKeepsTheOld() {
        val s = store(); val cal = com.wateen.shared.time.Cal()
        val bed = cal.startOfDay(start) + 3600.0; val hours = 5 * 3600
        val asleep = List(hours / 30) { com.wateen.shared.health.SleepStage.LIGHT }
        fun night(from: Moment, source: String? = null) = com.wateen.shared.health.SleepNight(from, from + hours.toDouble(), asleep, 300.0, 1.0, 0.0, 0, emptyMap(), 50.0, 55.0, null, source)
        // Half the readings at 50, half at 56: the calmest nine tenths are 300 and 240 of them.
        s.save((0 until hours step 10).map { BandRecord(bed + it.toDouble(), if (it % 60 < 30) 50 else 56) })
        val gone = night(cal.startOfDay(start, -3) + 3600.0); val whoop = night(cal.startOfDay(start, -5) + 3600.0, "whoop")
        listOf(whoop, gone, night(bed)).forEach { s.save(it, cal) }
        s.updateSkinTemps()
        val moved = s.nights().last()
        assertEquals(52.667, moved.restingHR!!, 0.001); assertEquals(55.0, moved.effortRestHR!!, 0.0)
        val want = listOf(whoop, gone, night(bed).copy(restingHR = moved.restingHR, middleHR = 55.0))
        assertEquals(want, s.nights())
        s.updateSkinTemps(); store().updateSkinTemps()
        assertEquals(want, store().nights())
    }

    @Test fun aNightSavedBeforeGetsItsBloodOxygenFromItsRecords() {
        val s = store(); val cal = com.wateen.shared.time.Cal()
        val bed = cal.startOfDay(start) + 3600.0; val hours = 5 * 3600
        fun night(from: Moment, source: String? = null) = com.wateen.shared.health.SleepNight(from, from + hours.toDouble(), emptyList(), 300.0, 1.0, 0.0, 0, emptyMap(), 50.0, 55.0, 33.0, source)
        s.save((0 until hours step 10).map { BandRecord(bed + it.toDouble(), 55, oxygen = if (it % 1200 < 30) 96 else if (it % 1200 == 30) 160 else null) })
        val gone = night(cal.startOfDay(start, -3) + 3600.0); val whoop = night(cal.startOfDay(start, -5) + 3600.0, "whoop")
        listOf(whoop, gone, night(bed)).forEach { s.save(it, cal) }
        val want = listOf(whoop, gone, night(bed).copy(oxygen = 96.0))
        s.fillOxygen(1); assertEquals(want, s.nights())
        // The one without records is noted, so opening the app doesn't read it again.
        s.fillOxygen(1); store().fillOxygen(); assertEquals(want, store().nights())
        assertTrue(File(folder, "oxygen-tried.sealed").exists())
    }
}
