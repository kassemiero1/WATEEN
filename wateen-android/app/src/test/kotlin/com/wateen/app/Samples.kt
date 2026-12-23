package com.wateen.app

import com.wateen.shared.health.*
import com.wateen.shared.time.Cal
import com.wateen.shared.time.Moment
import kotlin.math.cos
import kotlin.math.sin

/** Made-up days for the pictures. Nobody's real numbers. */
object Samples {
    val now = Moment(1_797_930_000.0)
    val cal = Cal()
    val day = cal.startOfDay(now)

    fun night(back: Int, bed: Double = 0.4, hours: Double = 7.0): SleepNight {
        val inBed = cal.startOfDay(day, -back) + bed * 3600
        val n = (hours * 120).toInt()
        val stages = (0 until n).map { i ->
            val c = i % 180
            when { i < 14 || i in n * 6 / 10..n * 6 / 10 + 9 || i in n / 3..n / 3 + 4 -> SleepStage.AWAKE; c < 60 -> SleepStage.LIGHT; c < 110 && i < n * 2 / 3 -> SleepStage.DEEP; c < 130 -> SleepStage.LIGHT; c > 150 - i / 20 -> SleepStage.REM; else -> SleepStage.LIGHT }
        }
        val asleep = stages.count { it != SleepStage.AWAKE } / 2.0
        return SleepNight(inBed, inBed + n * 30.0, stages, asleep, asleep / (n / 2.0), 7.0, 3, SleepStage.entries.associateWith { s -> stages.count { it == s } / 2.0 },
            44.0 + 6 * sin(back * 1.3), 56.0 + 2 * cos(back * 1.1), 34.6 + 0.2 * sin(back.toDouble()), coverage = 1.0, hrvCoverage = 1.0, respiratoryRate = 15.2 + 0.3 * cos(back.toDouble()))
    }
    val nights = (30 downTo 1).map { night(it, 0.3 + 0.9 * sin(it * 0.8), 7.0 + sin(it * 1.7)) } + night(0, 2.8, 4.0)

    val sleep: SleepDetail get() {
        val n = nights.last()
        val from = n.inBed - 3600.0; val to = n.outOfBed + 3600.0
        val heart = generateSequence(from) { it + 120.0 }.takeWhile { it < to }.toList().mapIndexed { i, t -> HeartPoint(t, (if (t < n.inBed || t > n.outOfBed) 78.0 else 58.0) + 6 * sin(i / 5.0) + (if (i % 37 < 2) 14 else 0)) }
        val stress = generateSequence(from) { it + StressMonitor.STEP }.takeWhile { it < to }.toList().mapIndexed { i, t -> StressPoint(t, if (i % 97 in 40..44) null else if (t < n.inBed) 1.6 else 0.6 + 0.5 * sin(i / 9.0) + (if (i % 61 == 0) 1.3 else 0.0), false) }
        val week = (6 downTo 0).map { back ->
            val m = nights[nights.size - 1 - back]
            val s = SleepScore(m, nights.filter { it.outOfBed < m.outOfBed }.takeLast(4), 7.9, cal = cal)
            SleepWeekDay(cal.startOfDay(day, -back), m, s.score, s.hours, 7.9 + 0.2 * back % 3, s.regularity, maxOf(0.0, 8 - m.asleepMinutes / 60), StressShares(4.0 + back, 40.0 + 6 * back, 300.0))
        }
        return SleepDetail(heart, stress, week)
    }
    val need = NightNeed(8.0, 0.12, 0.35, 0.0, 8.47)
}
