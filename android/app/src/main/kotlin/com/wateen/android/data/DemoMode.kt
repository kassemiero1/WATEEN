package com.wateen.android.data

import com.wateen.core.analytics.DaySummary
import com.wateen.core.analytics.Epoch
import com.wateen.core.analytics.RecoveryHistory
import com.wateen.core.analytics.SleepAnalyzer
import com.wateen.core.analytics.SleepNight
import com.wateen.core.analytics.StrainScore
import com.wateen.core.band.BandRecord
import com.wateen.core.demo.DemoData
import com.wateen.core.time.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Settings > Demo mode (DemoMode.swift): three weeks of made-up band data so
 * every screen can be reviewed. It lives in its own folder and its own
 * scoreboard picks; the real store, meals and logs are never touched, and
 * turning it off deletes it.
 */
object DemoMode {
    var isOn by BoolPref("demo.on", false)
        private set

    suspend fun turnOn(now: Date = Date.now()) {
        isOn = true
        withContext(Dispatchers.Default) { fill(now) }
        Insights.refresh()
    }

    /** Fills the demo folder (also used by the screen renders, without a coroutine). */
    fun fill(now: Date = Date.now()) {
        isOn = true
        val age = S.age
        val female = S.sex == Sex.WOMAN
        BandStore.eraseDemo()
        val set = DemoData.make(end = now, age = age, female = female, calendar = BandStore.calendar)
        BandStore.saveDemo(set.records)
        BandStore.saveImport(set.whoop)
        for (s in set.screenshots) BakeoffStore.save(s)
        seedHistory(set.records, age, female, S.sleepNeed, now)
        BakeoffStore.run()
    }

    fun turnOff() {
        isOn = false
        BandStore.eraseDemo()
        val e = Prefs.sp.edit()
        for (k in Prefs.sp.all.keys) if (k.startsWith("demo.bakeoff.")) e.remove(k)
        e.apply()
        Insights.refresh()
    }

    /** Nights and day summaries for the past days, as if the band had been worn. */
    private fun seedHistory(records: List<BandRecord>, age: Int, female: Boolean, need: Double, now: Date) {
        val cal = BandStore.calendar
        val today = cal.startOfDay(now)
        val byTime = records.sortedBy { it.time.t }
        val nights = mutableListOf<SleepNight>()
        for (i in (1..21).reversed()) {
            val day = cal.addingDays(-i, today)
            val from = day - 6 * 3600.0
            val to = day + 14 * 3600.0
            val window = byTime.filter { it.time >= from && it.time < to }
            val n = SleepAnalyzer.analyze(Epoch.build(window)) ?: continue
            BandStore.upsert(n); nights += n
            val dayRecs = byTime.filter { it.time >= n.outOfBed && it.time < day + 86400.0 }
            val s = StrainScore(Epoch.build(dayRecs), n.restingHR ?: 60.0, age, female)
            val rec = RecoveryHistory.scores(nights, need).lastOrNull { cal.isSameDay(it.night.outOfBed, day) }
            BandStore.upsert(DaySummary(day, s.strain, rec?.score?.score))
        }
    }
}
