import sys
H=sys.argv[1]
def sub(f,a,b,c=1):
    s=open(f'{H}/{f}').read(); assert s.count(a)==c,(f,a,s.count(a)); open(f'{H}/{f}','w').write(s.replace(a,b))
open(f'{H}/Trial31.kt','w').write('package com.wateen.shared.health\nobject Trial31 { var cons = false; var rest = false; var avg = false; var act = false; var bar = 0.45; var gap = 240.0; var dip = 4; var load = 16.0; var least = 12.0 }\n')
sub('Recovery.kt','            val performance = SleepScore(night, previous.filter { it.outOfBed <= night.inBed }, sleepNeedHours, naps, cal).score?.toDouble()\n','            val own = SleepScore(night, previous.filter { it.outOfBed <= night.inBed }, sleepNeedHours, naps, cal)\n            val performance = own.score?.toDouble()\n')
sub('Recovery.kt','val sleep = (performance - 70) / 15','val sleep = (performance - (if (Trial31.cons) 0.19 * ((own.regularity ?: 45.0) - 60) else 0.0) - 70) / 15')
sub('WhoopTuning.kt','Row(hz, rz, perf,','Row(hz, rz, if (Trial31.cons) perf - 0.19 * ((d[i].sleepConsistency ?: 45.0) - 60) else perf,')
sub('Sleep.kt','if (known.size >= 120) return Stats.percentile(known, 50.0)','if (known.size >= 120) return if (Trial31.rest) known.sorted().let { Stats.mean(it.take((it.size * 0.9).toInt())) } else Stats.percentile(known, 50.0)')
sub('Signals.kt','return if (b.isEmpty()) null else b.size / b.sumOf { 1 / it }','return if (b.isEmpty()) null else if (Trial31.avg) b.average() * 29 / 30 else b.size / b.sumOf { 1 / it }')
f='Strain.kt'
sub(f,'val threshold = restingHR + 0.5 * (maxHR - restingHR)','val threshold = restingHR + (if (Trial31.act) Trial31.bar else 0.5) * (maxHR - restingHR)')
sub(f,'if (dip > 6) break','if (dip > (if (Trial31.act) Trial31.dip else 6)) break')
sub(f,'<= JOIN_GAP)','<= (if (Trial31.act) Trial31.gap else JOIN_GAP))')
sub(f,'>= minMinutes * 60 && score(x).trimp >= MIN_TRIMP','>= (if (Trial31.act) Trial31.least else minMinutes) * 60 && (if (Trial31.act) score(x).load!! >= Trial31.load else score(x).trimp >= MIN_TRIMP)')
