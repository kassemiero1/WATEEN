package com.wateen.shared

import com.wateen.shared.band.BandRecord
import com.wateen.shared.band.MotionState
import com.wateen.shared.cycle.CycleModel
import com.wateen.shared.health.*
import com.wateen.shared.imports.WhoopDay
import com.wateen.shared.imports.WhoopNap
import com.wateen.shared.imports.WhoopWorkout
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import java.io.File
import kotlin.test.Test
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Runs the made-up days through the Kotlin core and writes every number to
 * kotlin.json. AndroidParityTests.swift does the same steps under the same
 * names; parity/compare.py checks them. Runs only from parity/run.sh.
 */
class ParityTest {
    @Serializable class E(val t: Double, val bpm: Double?, val rr: List<Double>, val movement: Double?, val steps: Int, val temp: Double?, val motion: Int?, val peak: Double?)
    @Serializable class R(val t: Double, val bpm: Int?, val rr: List<Double>, val steps: Int?, val temp: Double?, val motion: Int?, val accel: Double?)
    @Serializable class P(val trimp: Double, val whoop: Double)
    @Serializable class Input(val restingHR: Double, val age: Int, val weightKg: Double, val heightCm: Double, val days: Int, val t0: Double,
        val epochs: List<E>, val records: List<R>, val whoop: List<WhoopDay>, val whoopNaps: List<WhoopNap>, val strain: List<P>)

    private val out = LinkedHashMap<String, Double?>()
    private fun put(k: String, v: Double?) { check(k !in out) { "twice: $k" }; out[k] = v }
    private fun put(k: String, v: Int?) = put(k, v?.toDouble())
    private fun put(k: String, v: Boolean) = put(k, if (v) 1 else 0)
    private fun put(k: String, v: Moment?) = put(k, v?.t)

    private fun putNight(k: String, n: SleepNight) {
        put("$k.inBed", n.inBed); put("$k.outOfBed", n.outOfBed); put("$k.asleep", n.asleepMinutes)
        put("$k.efficiency", n.efficiency); put("$k.latency", n.latencyMinutes); put("$k.wakeups", n.wakeups)
        put("$k.rmssd", n.rmssd); put("$k.rhr", n.restingHR); put("$k.temp", n.skinTemp); put("$k.breathing", n.respiratoryRate)
        put("$k.coverage", n.coverage); put("$k.hrvCoverage", n.hrvCoverage); put("$k.liveOnly", n.liveOnly == true); put("$k.lowQuality", n.lowQuality)
        n.stages.forEachIndexed { i, s -> put("$k.stage.$i", s.raw) }
        for (s in SleepStage.entries) put("$k.minutes.${s.raw}", n.minutes[s])
    }

    @Test fun writeResults() {
        val dir = System.getenv("WATEEN_PARITY_DIR") ?: return
        val x = Json { ignoreUnknownKeys = true }.decodeFromString<Input>(File(dir, "input.json").readText())
        val epochs = x.epochs.map { Epoch(Moment(it.t), it.bpm, it.rr, it.movement, it.steps, it.temp, it.motion?.let(MotionState::of), it.peak) }
        val cal = Cal()

        // Seconds into 30-second blocks.
        Epoch.build(x.records.map { BandRecord(Moment(it.t), it.bpm, it.rr, it.steps, null, it.temp, it.motion?.let(MotionState::of), it.accel) })
            .forEachIndexed { i, e ->
                put("build.$i.start", e.start); put("build.$i.bpm", e.bpm); put("build.$i.rr", e.rr.sum()); put("build.$i.movement", e.movement)
                put("build.$i.steps", e.steps); put("build.$i.temp", e.skinTemp); put("build.$i.motion", e.motion?.raw); put("build.$i.peak", e.peakBPM)
            }

        // Nights and naps, day by day.
        val nights = mutableListOf<SleepNight>()
        val naps = mutableListOf<Nap>()
        for (d in 0 until x.days) {
            val from = Moment(x.t0 + d * 86400 + 12 * 3600)
            val day = epochs.filter { it.start >= from && it.start < from + 86400.0 }
            val n = SleepAnalyzer.analyze(day)
            put("day$d.hasNight", n != null)
            if (n != null) {
                putNight("day$d.night", n); nights += n
                put("day$d.again.rhr", SleepAnalyzer.restingHR(n, day)); put("day$d.again.breathing", SleepAnalyzer.respiratoryRate(n, day))
            }
            val rest = day.filter { n == null || it.start < n.inBed - 1800.0 || it.start > n.outOfBed + 1800.0 }
            val all = NapDetector.all(rest)
            put("day$d.naps", all.size); put("day$d.napsFinished", NapDetector.finished(rest).size)
            all.forEachIndexed { i, p -> put("day$d.nap$i.start", p.start); put("day$d.nap$i.end", p.end) }
            naps += all
            Wear.gaps(day, from, from + 86400.0).forEachIndexed { i, g -> put("day$d.gap$i.start", g.start); put("day$d.gap$i.end", g.end) }
            put("day$d.worn", Wear.wornMinutes(day, from, from + 86400.0))
        }
        val split = MainSleep.split(nights + nights.first().let { it.copy(inBed = it.inBed + 30000.0, outOfBed = it.outOfBed + 30000.0, asleepMinutes = 60.0) })
        put("split.mains", split.mains.size); put("split.naps", split.naps.size)

        // Strain, activities, stress and calories for each tracking day.
        val zones = HeartZones(x.restingHR, HeartZones.maxHR(x.age, null, 189.0))
        zones.lowerBounds.forEachIndexed { i, z -> put("zones.$i", z) }
        val strainOf = HashMap<Double, Double>()
        for (d in 0 until x.days) {
            val now = Moment(x.t0 + x.days * 86400 + 12 * 3600)
            val s = TrackingDay.span(Moment(x.t0 + (d + 1) * 86400 + 6 * 3600), nights, cal, now) ?: continue
            put("day$d.span.label", s.label); put("day$d.span.start", s.start); put("day$d.span.end", s.end)
            val end = s.until(now)
            val day = epochs.filter { it.start >= s.start && it.start < end }
            for (female in listOf(false, true)) {
                val st = StrainScore.of(day, x.restingHR, x.age, female, zones)
                put("day$d.strain.$female", st.strain); put("day$d.trimp.$female", st.trimp)
                st.zoneMinutes.forEachIndexed { i, m -> put("day$d.zone$i.$female", m) }
                if (!female) strainOf[s.label.t] = st.strain
                val burn = EnergyBurn.of(day, end.since(s.start), BurnModel.of(x.restingHR, zones.maxHR, x.age, female, x.weightKg, x.heightCm))
                put("day$d.kcal.active.$female", burn.activeKcal); put("day$d.kcal.resting.$female", burn.restingKcal)
            }
            WorkoutDetector.detect(day, x.restingHR, x.age, false, zones = zones).forEachIndexed { i, w ->
                val k = "day$d.workout$i"
                put("$k.start", w.start); put("$k.end", w.end); put("$k.avg", w.avgHR); put("$k.max", w.maxHR); put("$k.strain", w.strain); put("$k.spm", w.stepsPerMinute)
            }
            StressMonitor.day(day, x.restingHR, 3.7).let { t ->
                put("day$d.stress.points", t.points.size); put("day$d.stress.average", t.average); put("day$d.stress.high", t.highMinutes)
                put("day$d.stress.medium", t.mediumMinutes); put("day$d.stress.low", t.lowMinutes)
                t.points.forEachIndexed { i, p -> put("day$d.stress.$i", p.value); put("day$d.moving.$i", p.active) }
            }
        }

        // Need, sleep score and recovery, with the standard tuning and a fitted one.
        val fitted = WhoopTuningFit.fit(x.whoop, x.whoopNaps, x.strain.map { WhoopTuningFit.StrainPoint(it.trimp, it.whoop) })
        put("fit.strainK", fitted.strainK); put("fit.strainC", fitted.strainC); put("fit.hrv", fitted.wHRV); put("fit.rhr", fitted.wRHR)
        put("fit.sleep", fitted.wSleep); put("fit.breathing", fitted.wBreathing); put("fit.base", fitted.sleepBaseHours)
        put("fit.points", fitted.strainPoints + 100 * fitted.recoveryPoints + 10000 * fitted.sleepPoints + 1000000 * fitted.needPoints)
        put("fit.err", (fitted.strainErr + fitted.recoveryErr + fitted.sleepErr).sum())
        for ((name, tuning) in listOf("standard" to WhoopTuning.STANDARD, "fitted" to fitted)) {
            WhoopTuning.current = tuning
            for ((i, n) in nights.withIndex()) {
                val before = nights.subList(0, i)
                val need = SleepNeed.hours(7.75, 11.3, before, naps, cal) { strainOf[it.t] }
                put("$name.$i.need", need); put("$name.$i.debt", SleepDebt.hours(before, 7.75, naps, cal) { strainOf[it.t] })
                val s = SleepScore(n, before, need, naps, cal)
                put("$name.$i.sleep", s.score); put("$name.$i.hours", s.hours); put("$name.$i.regularity", s.regularity)
                val r = RecoveryScore.of(n, Baseline(before), need, before, naps, cal) ?: continue
                put("$name.$i.recovery", r.score); put("$name.$i.hrvZ", r.hrvZ); put("$name.$i.rhrZ", r.rhrZ); put("$name.$i.breathingZ", r.breathingZ)
                put("$name.$i.tempDelta", r.tempDelta); put("$name.$i.breathingPoints", r.breathingPoints)
                r.drivers.forEachIndexed { j, v -> put("$name.$i.driver$j", v.points) }
            }
            for (t in listOf(0, 3, 20, 90, 300, 5000)) put("$name.strainOf.$t", StrainScore.fromTrimp(t.toDouble()))
            for (z in 0..4) { put("$name.projected.$z", StrainPlanner.projected(20.0, 35.0, z, false)); put("$name.toReach.$z", StrainPlanner.minutesToReach(12.0, 20.0, z, true)) }
        }
        WhoopTuning.current = WhoopTuning.STANDARD
        RecoveryHistory.scores(nights, cal) { 8.0 }.forEachIndexed { i, s -> put("history.$i", s.score.score) }

        // Cycle, calories against WHOOP's.
        val cycle = CycleModel(listOf(0, 27, 57, 84).map { Moment(x.t0 + (it - 80) * 86400.0) }, cal = cal)
        put("cycle.length", cycle.averageLength)
        for (d in -90..40 step 3) { val m = Moment(x.t0 + d * 86400.0 + 5000); put("cycle.$d.day", cycle.day(m)); put("cycle.$d.phase", cycle.phase(m)?.ordinal); put("cycle.$d.next", cycle.nextPeriod(m)) }
        val burn = BurnModel.of(x.restingHR, null, x.age, false, x.weightKg, x.heightCm)
            .calibrated(listOf(120.0 to 400.0, 135.0 to 610.0, 150.0 to 600.0).map { (hr, k) -> WhoopWorkout(Moment(x.t0), name = "Run", kcal = k, avgHR = hr, durationMin = 50.0) })
        put("burn.scale", burn.scale); put("burn.kcal", burn.kcal(140.0, 45.0))

        File(dir, "kotlin.json").writeText(Json.encodeToString(out as Map<String, Double?>))
    }
}
