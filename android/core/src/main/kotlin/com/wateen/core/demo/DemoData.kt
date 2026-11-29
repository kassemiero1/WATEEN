package com.wateen.core.demo

import com.wateen.core.analytics.Epoch
import com.wateen.core.analytics.SleepStage
import com.wateen.core.analytics.StrainScore
import com.wateen.core.bakeoff.ReferenceStages
import com.wateen.core.bakeoff.StageSegment
import com.wateen.core.band.BandRecord
import com.wateen.core.band.MotionState
import com.wateen.core.importer.WhoopDay
import com.wateen.core.importer.WhoopImport
import com.wateen.core.importer.WhoopWorkout
import com.wateen.core.time.Date
import com.wateen.core.time.WCalendar
import com.wateen.core.time.swiftRounded
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

// Demo/DemoData.swift: about three weeks of believable synthetic band data
// and a matching noisy "Whoop" export. Same seed and generator as the iPhone,
// so both apps show the same demo nights.

class DemoDataset(val records: List<BandRecord>, val whoop: WhoopImport, val screenshots: List<ReferenceStages>)

class SeededRandom(seed: Long) {
    private var state = seed + -0x61c8864680b583ebL
    fun next(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }
    fun unit(): Double = (next() ushr 11).toDouble() / (1L shl 53).toDouble()
    fun range(a: Double, b: Double) = a + (b - a) * unit()
    fun normal(): Double {
        val u = maxOf(1e-12, unit())
        val v = unit()
        return sqrt(-2 * ln(u)) * cos(2 * PI * v)
    }
}

object DemoData {
    const val step = 4.0

    private enum class Phase { AWAKE, IN_BED_AWAKE, LIGHT, DEEP, REM, WALK, WORKOUT }
    private class Workout(val start: Date, val end: Date, val peak: Double, val name: String)

    private fun r(x: Double) = x.swiftRounded()

    fun make(end: Date, days: Int = 21, seed: Long = 2026, age: Int = 30, female: Boolean = false,
             calendar: WCalendar = WCalendar.current): DemoDataset {
        val rng = SeededRandom(seed)
        val today = calendar.startOfDay(end)
        val first = calendar.addingDays(-days, today)
        val records = ArrayList<BandRecord>(days * 21_600)
        val whoopDays = mutableListOf<WhoopDay>()
        val workouts = mutableListOf<WhoopWorkout>()
        val shots = mutableListOf<ReferenceStages>()
        var latent = 0.0
        var stepsCounter = 0
        var beatClock = first.addingTimeInterval(18.0 * 3600)
        var rrPhase = 0.0
        var debt = 0.0

        for (d in 1..days) {
            val wakeDay = calendar.addingDays(d, first)
            val evening = wakeDay.addingTimeInterval(-6.0 * 3600)
            val dayEnd = minOf(end, wakeDay.addingTimeInterval(18.0 * 3600))
            if (evening >= end) break
            latent = 0.6 * latent + 0.8 * rng.normal()
            val rest = 54 - 2.5 * latent + rng.normal() * 0.8
            val rmssd = 58 * exp(0.16 * latent + 0.05 * rng.normal())
            val resp = 14.5 + 0.5 * rng.normal()
            val nightTemp = 34.3 + 0.25 * rng.normal() + (if (latent < -1.3) 0.5 else 0.0)
            val inBed = wakeDay.addingTimeInterval(-50.0 * 60 + rng.normal() * 35 * 60)
            val latency = maxOf(4.0, 12 + rng.normal() * 5)
            val onset = inBed.addingTimeInterval(latency * 60)
            val sleepHours = minOf(8.8, maxOf(5.2, 7.1 + 0.6 * rng.normal()))
            val wake = onset.addingTimeInterval(sleepHours * 3600)
            val outOfBed = wake.addingTimeInterval(rng.range(3.0, 12.0) * 60)

            var stages = mutableListOf<Phase>()
            val total = (sleepHours * 60).toInt()
            var m = 0
            var cycle = 0
            while (m < total) {
                val deep = maxOf(0, (38 - 11.0 * cycle + rng.normal() * 5).toInt())
                val rem = minOf(40, (8 + 8.0 * cycle + rng.normal() * 4).toInt())
                val light = maxOf(20, 90 - deep - rem + (rng.normal() * 8).toInt())
                val lead = light / 2
                repeat(lead) { stages += Phase.LIGHT }
                repeat(deep) { stages += Phase.DEEP }
                repeat(light - lead) { stages += Phase.LIGHT }
                repeat(maxOf(0, rem)) { stages += Phase.REM }
                if (rng.unit() < 0.7) repeat(rng.range(1.0, 5.0).toInt()) { stages += Phase.IN_BED_AWAKE }
                m = stages.size; cycle += 1
            }
            stages = stages.take(total).toMutableList()
            fun stageAt(t: Date): Phase? {
                if (t < onset || t >= wake) return null
                val i = (t.timeIntervalSince(onset) / 60).toInt()
                return stages.getOrNull(i)
            }

            val walks = mutableListOf<Pair<Date, Date>>()
            var t0 = outOfBed.addingTimeInterval(20.0 * 60)
            while (t0 < wakeDay.addingTimeInterval(17.0 * 3600)) {
                val len = rng.range(6.0, 18.0) * 60
                walks += t0 to t0.addingTimeInterval(len)
                t0 = t0.addingTimeInterval(len + rng.range(35.0, 80.0) * 60)
            }
            var workout: Workout? = null
            if (d % 7 != 0 && rng.unit() < 0.6) {
                val s = wakeDay.addingTimeInterval(17.0 * 3600 - 60 * 60 + rng.normal() * 20 * 60)
                val names = listOf("Running", "Functional Fitness", "Cycling", "Weightlifting")
                val e = s.addingTimeInterval(rng.range(35.0, 60.0) * 60)
                val peak = rng.range(140.0, 168.0)
                workout = Workout(s, e, peak, names[(rng.unit() * names.size).toInt() % names.size])
            }
            fun phase(t: Date): Phase {
                stageAt(t)?.let { return it }
                if (t >= inBed && t < outOfBed) return Phase.IN_BED_AWAKE
                workout?.let { w -> if (t >= w.start && t < w.end) return Phase.WORKOUT }
                if (walks.any { t >= it.first && t < it.second }) return Phase.WALK
                return Phase.AWAKE
            }

            var t = evening
            var lastHR = rest + 18
            while (t < dayEnd) {
                val p = phase(t)
                val hour = calendar.hour(t)
                var target: Double
                var hrv: Double
                var accel: Double
                var temp: Double
                var motion: MotionState
                var activity = 0
                when (p) {
                    Phase.DEEP -> { target = rest + 1; hrv = rmssd * 1.3; accel = 0.004; temp = nightTemp + 0.1; motion = MotionState.SLEEP }
                    Phase.LIGHT -> { target = rest + 4; hrv = rmssd; accel = 0.007; temp = nightTemp; motion = MotionState.SLEEP }
                    Phase.REM -> { target = rest + 8 + 3 * rng.normal(); hrv = rmssd * 0.8; accel = 0.006; temp = nightTemp - 0.1; motion = MotionState.SLEEP }
                    Phase.IN_BED_AWAKE -> { target = rest + 12; hrv = rmssd * 0.7; accel = 0.03 + 0.04 * rng.unit(); temp = nightTemp - 0.3; motion = MotionState.STILL }
                    Phase.AWAKE -> { target = rest + 18 + (if (hour in 13..14) 4 else 0); hrv = rmssd * 0.5; accel = 0.04 + 0.05 * rng.unit(); temp = 32.8; motion = MotionState.WAKE }
                    Phase.WALK -> { target = rest + 42; hrv = rmssd * 0.3; accel = 0.25; temp = 32.4; motion = MotionState.WAKE; activity = 1 }
                    Phase.WORKOUT -> {
                        val w = workout!!
                        val x = t.timeIntervalSince(w.start) / w.end.timeIntervalSince(w.start)
                        val ramp = minOf(1.0, x / 0.2) * minOf(1.0, (1 - x) / 0.1 + 0.6)
                        target = rest + 30 + (w.peak - rest - 30) * ramp + 4 * sin(x * 20)
                        hrv = 8.0; accel = 0.7; temp = 32.0; motion = MotionState.WAKE; activity = 2
                    }
                }
                lastHR += (target - lastHR) * (if (p == Phase.WORKOUT || p == Phase.WALK) 0.25 else 0.12) + rng.normal() * 0.6
                val hr = maxOf(38.0, lastHR)
                if (activity > 0) stepsCounter += if (activity == 2) 5 else rng.range(4.0, 6.0).toInt()

                val rr = ArrayList<Double>(8)
                val recEnd = t.addingTimeInterval(step)
                if (beatClock < t) beatClock = t
                while (beatClock < recEnd) {
                    val mean = 60000 / hr
                    rrPhase += 2 * PI * resp / 60 * mean / 1000
                    val v = mean + hrv * 0.5 * sin(rrPhase) + hrv * 0.45 * rng.normal()
                    val beat = maxOf(300.0, minOf(2000.0, v))
                    if (rr.size < 8) rr += beat
                    beatClock = beatClock.addingTimeInterval(beat / 1000)
                }
                val skin = temp + rng.normal() * 0.05
                val acc = maxOf(0.0, accel + rng.normal() * 0.002)
                records += BandRecord(t, r(hr).toInt(), rr, stepsCounter, activity, skin, motion, acc)
                t = recEnd
            }

            fun minutes(s: Phase) = stages.count { it == s }.toDouble()
            val light = minutes(Phase.LIGHT)
            val deepM = minutes(Phase.DEEP)
            val remM = minutes(Phase.REM)
            val awakeM = minutes(Phase.IN_BED_AWAKE) + latency + outOfBed.timeIntervalSince(wake) / 60
            val asleep = light + deepM + remM
            val inBedMin = outOfBed.timeIntervalSince(inBed) / 60
            val need = 8.0 * 60 + debt * 0.3
            debt = maxOf(0.0, minOf(180.0, debt + (8 * 60 - asleep)))
            val rec = 100 / (1 + exp(-(1.3 * latent + 0.35 + 0.3 * rng.normal())))
            val day = WhoopDay(onset)
            day.recovery = r(rec * 0.98)
            day.restingHR = r(rest + rng.normal())
            day.hrv = r(rmssd * (1 + 0.08 * rng.normal()))
            day.skinTemp = r((nightTemp + rng.normal() * 0.1) * 10) / 10
            day.spo2 = r((95.8 + 0.8 * rng.normal()) * 10) / 10
            day.sleepOnset = onset; day.wakeOnset = wake
            day.asleepMin = r(asleep * (1 + 0.04 * rng.normal()))
            day.inBedMin = r(inBedMin)
            day.lightMin = r(light * (1 + 0.1 * rng.normal()))
            day.deepMin = r(deepM * (1 + 0.12 * rng.normal()))
            day.remMin = r(remM * (1 + 0.12 * rng.normal()))
            day.awakeMin = r(awakeM * (1 + 0.1 * rng.normal()))
            day.sleepNeedMin = r(need)
            day.sleepDebtMin = r(debt)
            day.efficiency = r((asleep / inBedMin) * 100)
            day.sleepPerformance = minOf(100.0, r(asleep / need * 100))
            day.respiratoryRate = r((resp + 0.3 * rng.normal()) * 10) / 10

            val dayRecs = records.filter { it.time >= outOfBed && it.time < dayEnd }
            val dayEpochs = Epoch.build(dayRecs)
            val hrs = dayEpochs.mapNotNull { it.bpm }
            if (hrs.size > 60) {
                val s = StrainScore(dayEpochs, rest, age, female)
                day.strain = r((s.strain * 1.05 + 1.2 + 0.6 * rng.normal()) * 10) / 10
                var sum = 0.0; for (h in hrs) sum += h
                day.avgHR = r(sum / hrs.size)
                day.maxHR = hrs.maxOrNull()?.let(::r)
                day.kcal = r(1750 + s.trimp * 5.5 + 80 * rng.normal())
            }
            val w = workout
            if (w != null && w.end <= end) {
                val ep = Epoch.build(records.filter { it.time >= w.start && it.time < w.end })
                val s = StrainScore(ep, rest, age, female)
                val wh = ep.mapNotNull { it.bpm }
                val dur = w.end.timeIntervalSince(w.start) / 60
                val strain = r((s.strain * 0.95 + 1.0 + 0.5 * rng.normal()) * 10) / 10
                val kcal = r(dur * rng.range(8.0, 11.0))
                var sum = 0.0; for (h in wh) sum += h
                workouts += WhoopWorkout(w.start, w.end, w.name, strain, kcal, if (wh.isEmpty()) null else r(sum / wh.size),
                    wh.maxOrNull()?.let(::r), r(dur), s.zoneMinutes.map { maxOf(0.0, r(it + rng.normal())) })
            }
            whoopDays += day

            if (d > days - 5) {
                val segs = mutableListOf<StageSegment>()
                var i = 0
                while (i < stages.size) {
                    var j = i
                    while (j < stages.size && stages[j] == stages[i]) j += 1
                    val st = when (stages[i]) { Phase.DEEP -> SleepStage.DEEP; Phase.REM -> SleepStage.REM; Phase.LIGHT -> SleepStage.LIGHT; else -> SleepStage.AWAKE }
                    segs += StageSegment(st, onset.addingTimeInterval(i * 60.0), onset.addingTimeInterval(j * 60.0))
                    i = j
                }
                shots += ReferenceStages(wakeDay, segs, "screenshot", true)
            }
        }
        return DemoDataset(records, WhoopImport(whoopDays, workouts, 0, emptyList()), shots)
    }
}
