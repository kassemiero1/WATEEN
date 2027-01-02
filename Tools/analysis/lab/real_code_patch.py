"""Puts the two candidates behind switches in a separate COPY of the app code (ws/code), never in this repository. Run from the folder that holds ws."""
import sys
H='ws/code/wateen-android/shared/src/commonMain/kotlin/com/wateen/shared/health/'
def sub(f,*pairs):
    s=open(f).read()
    for a,b in pairs: assert s.count(a)==1,(f,a,s.count(a)); s=s.replace(a,b)
    open(f,'w').write(s)
open(H+'Lab.kt','w').write('''package com.wateen.shared.health

import com.wateen.shared.time.Moment
import kotlin.math.ln
import kotlin.math.pow

/** Research switches: everything off is the published app. */
object Lab { var holes = false; var tuner = false; var least = 0.0; var twoSpeed = false }

/** Hours without records, from the steps the band counted through them. The curves come from fully recorded hours; WHOOP's numbers weren't used. */
object HoleFill {
    data class Hole(val hours: Double, val steps: Double)
    private const val SHORTEST = 120.0

    /** Holes in [from, to). [records] may run past both ends, so a hole there has its steps too; it counts for its share. */
    fun holes(epochs: List<Epoch>, from: Moment, to: Moment): List<Hole> {
        val e = epochs.filter { it.bpm != null }; val out = mutableListOf<Hole>()
        fun add(a: Moment, b: Moment, steps: Double) {
            val whole = b.since(a); val part = minOf(b.t, to.t) - maxOf(a.t, from.t)
            if (part >= SHORTEST && whole > 0) out += Hole(part / 3600, steps * part / whole)
        }
        if (e.isEmpty()) return out
        if (e.first().start > from) add(from, e.first().start, e.first().steps.toDouble())
        for ((a, b) in e.zipWithNext()) add(a.start + Epoch.LENGTH, b.start, b.steps.toDouble())
        val last = e.last().start + Epoch.LENGTH; if (last < to) add(last, to, 0.0)
        return out
    }
    fun load(h: List<Hole>) = h.sumOf { it.hours * (L0 + L1 * (it.steps / it.hours).pow(LP)) }
    /** In minutes at the model's full effort. */
    fun effort(h: List<Hole>) = h.sumOf { it.hours * (C0 + C1 * (it.steps / it.hours).pow(CP)) } * 1.72
    const val LP = 0.8; const val L0 = 0.777; const val L1 = 0.0672
    const val CP = 1.2; const val C0 = 0.1527; const val C1 = 0.0005
}

/** HRV against half the last 7 nights and half a long-term level; recovery from that and sleep alone. */
object TwoSpeed {
    private val CENTRE = ln(50.0)
    /** z and the share of the long-term level. [fitted]: the level is in the import's fit; else it is the person's own average. */
    fun z(x: Double, before: List<Double>, fitted: Boolean): Pair<Double, Double> {
        val week = before.takeLast(7); val share = 7.0 / (7 + week.size)
        val sd = if (before.size > 2) maxOf(RecoveryScore.FLOOR_LN_RMSSD, Stats.sd(before.takeLast(30))!!) else RecoveryScore.FLOOR_LN_RMSSD
        val level = if (fitted || before.isEmpty()) CENTRE else Stats.mean(before)!!
        val m = Stats.mean(week) ?: level
        return (x - (1 - share) * m - share * level) / sd to share
    }
}
''')
sub(H+'PastDay.kt',("            val strain = if (measured) store.choice.strain(StrainScore.of(epochs, usual, person.age, person.female, zones), epochs",
"""            val holes = if (Lab.holes && measured) HoleFill.holes(Epoch.build(store.records(span.start - 43200.0, end + if (end < now) 86400.0 else 0.0)), span.start, end).takeIf { h -> h.sumOf { it.hours } * 3600 >= Lab.least * end.since(span.start) }.orEmpty() else emptyList()
            val counted = StrainScore.of(epochs, usual, person.age, person.female, zones).let { s -> if (holes.isEmpty()) s else (s.load + HoleFill.load(holes)).let { s.copy(strain = StrainScore.fromLoad(it), load = it) } }
            val strain = if (measured) store.choice.strain(counted, epochs"""),
("person.burnModel(usual, zones.maxHR)) else null","person.burnModel(usual, zones.maxHR)).let { b -> b.copy(activeKcal = b.activeKcal + person.burnModel(usual, zones.maxHR).perReserve * HoleFill.effort(holes)) } else null"))
sub(H+'Recovery.kt',("    val effortRestingHR: Double?, val skinTemp: Double?,\n)","    val effortRestingHR: Double?, val skinTemp: Double?, val allLn: List<Double> = emptyList(),\n)"),
("mapNotNull { it.skinTemp }),\n            )","mapNotNull { it.skinTemp }),\n                allLn = history.filter { !it.lowQuality }.mapNotNull { it.rmssd }.filter { it > 0 }.map { ln(it) },\n            )"),
("            val w = WhoopTuning.current.let","""            WhoopTuning.current.takeIf { Lab.twoSpeed }?.let { t ->
                val (hz, share) = TwoSpeed.z(ln(rmssd), baseline.allLn, t.two != null)
                val c = t.two ?: listOf(0.35, 0.5, 0.45, 0.0)
                val b = (c[1] * hz + c[2] * sleep) / CURVE_SLOPE; val m = c[0] + c[3] * share
                val s = curve(b, m).roundedInt().coerceIn(1, 99)
                return RecoveryScore(s, hz, rhrZ, breathingZ, sleep, performance, null, Weights(c[1] / CURVE_SLOPE, 0.0, c[2] / CURVE_SLOPE, 0.0), s, b, m)
            }
            val w = WhoopTuning.current.let"""))
sub(H+'WhoopTuning.kt',("    val fittedAt: Moment? = null,\n)","    val fittedAt: Moment? = null,\n    /** Two-speed recovery: middle, HRV, sleep, long-term level. */\n    val two: List<Double>? = null,\n)"),
("fitNeed(days, naps, sleepError(days, fitRecovery(days, fitStrain(strain, from))))","fitNeed(days, naps, sleepError(days, fitRecovery(days, fitStrain(strain, from)))).copy(two = fitTwo(days))\n"+'''
    /** Least squares on the score itself (misses of 5 points), pulled toward the standard weights. */
    fun fitTwo(days: List<WhoopDay>): List<Double>? {
        val d = days.sortedBy { it.cycleStart.t }; val seen = mutableListOf<Double>(); val x = mutableListOf<DoubleArray>(); val y = mutableListOf<Double>()
        for (i in d) {
            val h = i.hrv?.takeIf { it > 0 }?.let { ln(it) } ?: continue
            val (z, share) = TwoSpeed.z(h, seen, true); seen += h
            val r = i.recovery ?: continue
            x += doubleArrayOf(1.0, z, (WhoopTuning.forRecovery(i.sleepPerformance ?: continue, i.sleepConsistency) - 70) / 15, share); y += r
        }
        if (y.size < 8) return null
        val b0 = doubleArrayOf(0.35, 0.38, 0.45, 0.0); val loose = doubleArrayOf(1.0, 0.3, 0.3, 1.5); val b = b0.copyOf()
        repeat(30) {
            val a = Array(4) { i -> DoubleArray(4) { j -> if (i == j) 1 / (loose[i] * loose[i]) else 0.0 } }; val v = DoubleArray(4) { -(b[it] - b0[it]) / (loose[it] * loose[it]) }
            for (k in y.indices) {
                val p = 100 / (1 + exp(-(0..3).sumOf { x[k][it] * b[it] })); val w = p * (100 - p) / 100 / 5
                for (i in 0..3) { v[i] += x[k][i] * w * (y[k] - p) / 5; for (j in 0..3) a[i][j] += x[k][i] * x[k][j] * w * w }
            }
            val s = solve(a, v) ?: return null
            for (i in 0..3) b[i] += s[i].coerceIn(-1.0, 1.0)
        }
        return b.toList()
    }'''))
sub(H+'WhoopTuner.kt',("person.zones(baseline.effortRestingHR ?: rest, person.highestSeen)).load","person.zones(baseline.effortRestingHR ?: rest, person.highestSeen)).load + (if (Lab.tuner) HoleFill.load(HoleFill.holes(Epoch.build(store.records(from - 43200.0, to + 86400.0)), from, to)) else 0.0)"))
T='ws/code/wateen-android/shared/src/jvmTest/kotlin/com/wateen/shared/RealTrial.kt'
sub(T,("    @Test fun go() {",'    @Test fun go() { for (v in listOf("00", "01", "21", "31")) one(v) }\n    private fun one(v: String) {'),("dir.resolve(System.getenv(\"OUT\"))","dir.resolve(\"lab$v.csv\")"),("        val t0 = System.nanoTime(); val t = WhoopTuner.fit",'''        Lab.holes = v[0] != '0'; Lab.tuner = v[0] == '2'; Lab.least = if (v[0] == '3') 0.1 else 0.0; Lab.twoSpeed = v[1] == '1'
        val t0 = System.nanoTime(); val t = WhoopTuner.fit'''),
("        val ds = fresh.days.sortedBy { it.cycleStart.t }\n",'''        val ds = fresh.days.sortedBy { it.cycleStart.t }
        // Recovery with weights learned without the morning (LOO), without five in a row, and from earlier mornings only. Inputs stay.
        val keep = WhoopTuning.current; val scored = ds.filter { it.recovery != null }
        fun weights(use: (Int) -> Boolean, upTo: Int) = WhoopTuningFit.fit(scored.take(upTo).mapIndexed { i, x -> if (use(i)) x else x.copy(recovery = null) }, emptyList(), emptyList()).let { f -> keep.copy(wHRV = f.wHRV, wRHR = f.wRHR, wSleep = f.wSleep, wBreathing = f.wBreathing, recoveryMiddle = f.recoveryMiddle, two = f.two) }
        for (n in store.n.filter { !it.isImported }) { val k = scored.indexOfFirst { kotlin.math.abs((it.wakeOnset ?: it.cycleStart).since(n.outOfBed)) < 5400 }; if (k < 0) continue
            fun at(w: WhoopTuning): Int? { WhoopTuning.current = w; return PastDay.of(store, naps, p, cal.startOfDay(n.outOfBed), now, cal)?.own?.score }
            println("HELD$v,$k,${scored[k].recovery},${at(keep)},${at(weights({ it != k }, scored.size))},${at(weights({ it < k / 5 * 5 || it >= k / 5 * 5 + 5 }, scored.size))},${if (k >= 13) at(weights({ true }, k)) else null},${at(WhoopTuning.STANDARD.copy(sleepBaseHours = keep.sleepBaseHours))}") }
        WhoopTuning.current = keep
'''))
