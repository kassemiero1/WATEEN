package com.wateen.android.data

import com.wateen.core.analytics.Epoch
import com.wateen.core.bakeoff.Bakeoff
import com.wateen.core.bakeoff.BakeoffChoice
import com.wateen.core.bakeoff.BakeoffMetric
import com.wateen.core.bakeoff.BakeoffNight
import com.wateen.core.bakeoff.BakeoffProfile
import com.wateen.core.bakeoff.Calibration
import com.wateen.core.bakeoff.MetricBoard
import com.wateen.core.bakeoff.ReferenceDay
import com.wateen.core.bakeoff.ReferenceStages
import com.wateen.core.store.WJson
import com.wateen.core.time.Date
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** Reference numbers (Whoop's), the versions in use, and the scoreboard run over every recorded night (BakeoffStore.swift). */
object BakeoffStore {
    private val sp get() = Prefs.sp
    /** Demo mode keeps its own picks, so it never changes the real ones. */
    private val prefix: String get() = if (DemoMode.isOn) "demo.bakeoff." else "bakeoff."
    private val shotsFile: File get() = File(BandStore.folder, "reference-stages.json")
    private val shotList = ListSerializer(ReferenceStages.serializer())

    // MARK: Versions in use

    fun manual(m: BakeoffMetric): String? = sp.getString(prefix + "manual." + m.raw, null)?.takeIf { it != "auto" }
    fun setManual(id: String?, m: BakeoffMetric) { sp.edit().putString(prefix + "manual." + m.raw, id ?: "auto").apply(); bump() }

    var choice: BakeoffChoice
        get() = BakeoffChoice.fromJson(sp.getString(prefix + "choice", null))
        set(v) { sp.edit().putString(prefix + "choice", v.toJson()).apply(); bump() }

    /** Changes whenever the picks change, for screens to redraw. */
    val stamp = androidx.compose.runtime.mutableIntStateOf(0)
    private fun bump() { stamp.intValue++ }

    // MARK: Lock-in

    val lockedOn: Date? get() = sp.getString(prefix + "lockedOn", null)?.toDoubleOrNull()?.let(::Date)
    private val locked: BakeoffChoice? get() = sp.getString(prefix + "locked", null)?.let { BakeoffChoice.fromJson(it) }

    fun lock(c: BakeoffChoice, on: Date = Date.now()) {
        sp.edit().putString(prefix + "locked", c.toJson()).putString(prefix + "lockedOn", on.t.toString()).apply(); bump()
    }

    fun unlock() { sp.edit().remove(prefix + "locked").remove(prefix + "lockedOn").apply(); bump() }

    /** Three days after the membership ends, which leaves time to import the final export. */
    val shouldAutoLock: Boolean get() {
        if (DemoMode.isOn || lockedOn != null || sp.getBoolean("bakeoff.autoLockDone", false)) return false
        val end = UnlockWindow.membershipEnd ?: return false
        return Date.now() >= end.addingTimeInterval(3 * 86_400.0)
    }

    // MARK: Screenshot stages

    fun screenshots(): List<ReferenceStages> = runCatching { WJson.decodeFromString(shotList, shotsFile.readText()) }.getOrDefault(emptyList())

    fun save(r: ReferenceStages) {
        val cal = BandStore.calendar
        val all = (screenshots().filter { !cal.isSameDay(it.wakeDay, r.wakeDay) } + r).sortedBy { it.wakeDay.t }
        shotsFile.writeText(WJson.encodeToString(shotList, all))
    }

    fun remove(day: Date) {
        val cal = BandStore.calendar
        shotsFile.writeText(WJson.encodeToString(shotList, screenshots().filter { !cal.isSameDay(it.wakeDay, day) }))
    }

    // MARK: References and replay

    fun references(): Map<Double, ReferenceDay> {
        val shots = screenshots().map { s ->
            ReferenceDay(s.wakeDay, linkedMapOf(BakeoffMetric.SLEEP_TIME to s.asleepMinutes), s, sources = mutableListOf("screenshot"))
        }
        val whoop = BandStore.savedImport()?.let { ReferenceDay.from(it) } ?: emptyList()
        // Screenshots first: the person checked them.
        return ReferenceDay.merge(listOf(shots, whoop))
    }

    /** Recorded nights in the store, from the earliest record to today. */
    fun recordedNights(days: Int = 60): List<BakeoffNight> {
        val cal = BandStore.calendar
        val today = cal.startOfDay(Date.now())
        val out = mutableListOf<BakeoffNight>()
        for (i in (0 until days).reversed()) {
            val day = cal.addingDays(-i, today)
            val window = Epoch.build(BandStore.records(day - 6 * 3600.0, day + 14 * 3600.0))
            if (window.size < 360) continue
            val dayEpochs = Epoch.build(BandStore.records(day, day + 86400.0))
            out += BakeoffNight(day, window, dayEpochs)
        }
        return out
    }

    /** Runs the whole bake-off and updates the versions in use. */
    fun run(): List<MetricBoard> {
        val profile = BakeoffProfile(S.age, S.sex == Sex.WOMAN, S.weightKg, S.heightCm)
        val boards = Bakeoff.run(recordedNights(), references(), profile, S.sleepNeed)
        val ids = mutableMapOf<BakeoffMetric, String>()
        val cal = mutableMapOf<BakeoffMetric, List<Double>>()
        val blend = mutableMapOf<BakeoffMetric, List<String>>()
        fun take(b: MetricBoard, id: String?) {
            if (id == null) ids.remove(b.metric) else ids[b.metric] = id
            cal.remove(b.metric); blend.remove(b.metric)
            if (id == null) return
            b.calibration[id]?.let { cal[b.metric] = it }
            val base = if (id.endsWith(Calibration.suffix)) id.dropLast(Calibration.suffix.length) else id
            b.blends[base]?.let { blend[b.metric] = it }
        }
        val frozen = locked
        if (frozen != null) {
            ids += frozen.ids; cal += frozen.cal; blend += frozen.blend
            for (b in boards) if (manual(b.metric) != null) take(b, b.inUse(manual(b.metric))?.id)
        } else {
            for (b in boards) take(b, b.inUse(manual(b.metric))?.id)
        }
        // Sleep time and stages come from one detector: stages lead when scored.
        if (frozen == null) {
            val st = boards.firstOrNull { it.metric == BakeoffMetric.STAGES }
            if (st != null && (st.winner != null || manual(BakeoffMetric.STAGES) != null)) {
                val id = st.inUse(manual(BakeoffMetric.STAGES))?.id
                if (id == null) ids.remove(BakeoffMetric.SLEEP_TIME) else ids[BakeoffMetric.SLEEP_TIME] = id
            }
        }
        val next = BakeoffChoice(ids, cal, blend)
        choice = next
        if (shouldAutoLock && boards.any { it.winner != null }) {
            lock(next)
            sp.edit().putBoolean("bakeoff.autoLockDone", true).apply()
        }
        return boards
    }
}

/** The WHOOP membership month (UnlockWindow.swift), for the auto lock-in and the Today card. */
object UnlockWindow {
    const val windowDays = 45.0
    const val membershipDays = 30
    private val sp get() = Prefs.sp
    private fun date(k: String): Date? = sp.getString(k, null)?.toDoubleOrNull()?.let(::Date)

    val firstUnlocked: Date? get() = date("band.unlockStart")
    val lastUnlocked: Date? get() = date("band.lastUnlocked")
    var membershipStart: Date?
        get() = date("whoop.membershipStart")
        set(v) { sp.edit().apply { if (v == null) remove("whoop.membershipStart") else putString("whoop.membershipStart", v.t.toString()) }.apply() }
    val membershipEnd: Date? get() = membershipStart?.let { BandStore.calendar.addingDays(membershipDays, it) }

    fun sawUnlocked(now: Date = Date.now()) {
        val last = lastUnlocked
        val e = sp.edit()
        if (firstUnlocked == null || last == null || now.timeIntervalSince(last) > 60 * 86400) e.putString("band.unlockStart", now.t.toString())
        e.putString("band.lastUnlocked", now.t.toString()).apply()
    }

    val windowEnd: Date? get() = firstUnlocked?.addingTimeInterval(windowDays * 86400)

    fun daysLeft(end: Date?, now: Date = Date.now()): Int? {
        end ?: return null
        val cal = BandStore.calendar
        return maxOf(0, cal.daysBetween(cal.startOfDay(now), cal.startOfDay(end)))
    }
}
