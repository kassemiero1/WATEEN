"""Wateen against WHOOP, every metric, one line per night, day, nap or activity.

Usage: python3 -I scorecard.py <unzipped WHOOP export> <signals.csv> <scores.csv> <details.csv to write> [version]
`signals.csv` comes from BaselineTrial.kt, `scores.csv` from RealTrial.kt: the app's own code run on a backup.
`--test` first runs made-up numbers through the sums. Tolerances are ours, set on 28 December 2026 before 28-31 December was opened: change them and
every earlier share means something else. Prints averages only. The inputs and details.csv hold health data: keep them outside every repository."""
import csv, sys, math, statistics as st, datetime as D
# What we call close enough, per metric; WHOOP publishes none.
CLOSE = {'HRV': 3, 'Resting heart rate': 1, 'Breathing rate': .3, 'Skin temperature': .1, 'Time asleep': 15, 'Light sleep': 20, 'Deep sleep': 15, 'REM sleep': 15, 'Awake in bed': 10,
         'Sleep efficiency': 3, 'Sleep start (minutes late)': 10, 'Wake time (minutes late)': 10, 'Average heart rate, whole day': 1, 'Highest heart rate, whole day': 1, 'Average heart rate, activity': 2,
         'Highest heart rate, activity': 1, 'Nap minutes asleep': 10, 'Day strain': .5, 'Calories': 150, 'Sleep need': 15, 'Sleep performance': 3, 'Recovery': 5, 'Sleep debt': 10, 'Sleep consistency': 3, 'Activity strain': .5}
def near(m): return CLOSE[m.split(', band')[0]]
def summary(e, tolerance):
    """Average miss, average signed error, median, 90th percentile, worst, share within the tolerance."""
    a = sorted(map(abs, e)); n = len(a)
    q = lambda f: a[min(n - 1, math.ceil(f * n) - 1)]
    return st.mean(a), st.mean(e), st.median(a), q(.9), a[-1], sum(v <= tolerance + 1e-9 for v in a) / n
if sys.argv[1:2] == ['--test']:
    got = summary([1, -1, 2, -4, 0, 0, 0, 0, 0, 10], 2)
    assert [round(v, 6) for v in got] == [1.8, .8, .5, 4, 10, .8], got
    assert summary([-3], 3) == (3, -3, 3, 3, 3, 1)
    print('sums are right'); sys.exit()
WH, SIG, SCO, OUT = sys.argv[1:5]; VER = sys.argv[5] if len(sys.argv) > 5 else '?'
def rd(f): return list(csv.DictReader(open(f'{WH}/{f}')))
def num(x):
    try: v = float(x); return None if math.isnan(v) else v
    except (TypeError, ValueError): return None
def when(r, k):
    if not r.get(k): return None
    z = r['Cycle timezone'].replace('UTC', '') or '+00:00'; z = '+00:00' if z == 'Z' else z
    return D.datetime.fromisoformat(r[k].replace(' ', 'T') + z).timestamp()
cyc = [r for r in rd('physiological_cycles.csv')]; naps = [r for r in rd('sleeps.csv') if r['Nap'].lower() == 'true']; work = rd('workouts.csv')
for r in cyc: r['_wake'], r['_on'], r['_start'] = when(r, 'Wake onset'), when(r, 'Sleep onset'), when(r, 'Cycle start time')
rows = []  # metric, unit, time, whoop, wateen, worn, step of WHOOP's rounding
def add(m, unit, t, w, a, worn=None, step=1):
    if w is not None and a is not None: rows.append((m, unit, t, w, a, worn, step))
def night(t): return next((r for r in cyc if r['_wake'] and abs(r['_wake'] - t) < 5400), None)
found = []; missed = 0; own = []; cover = {}; sig = [l.strip().split(',') for l in open(SIG)]
for p in sig:
    if p[0] == 'N':
        t = float(p[1]); r = night(t); v = [num(x) for x in p[2:]]
        cov, on, off, asleep, li, de, re_, aw, eff, hrv, rhr, br, sk = v
        ok = cov is not None and cov >= .9
        for m, u, k, a, s in (('HRV', 'ms', 'Heart rate variability (ms)', hrv, 1), ('Resting heart rate', 'bpm', 'Resting heart rate (bpm)', rhr, 1), ('Breathing rate', '/min', 'Respiratory rate (rpm)', br, .1), ('Skin temperature', 'C', 'Skin temp (celsius)', sk, .1),
                ('Time asleep', 'min', 'Asleep duration (min)', asleep, 1), ('Light sleep', 'min', 'Light sleep duration (min)', li, 1), ('Deep sleep', 'min', 'Deep (SWS) duration (min)', de, 1), ('REM sleep', 'min', 'REM duration (min)', re_, 1), ('Awake in bed', 'min', 'Awake duration (min)', aw, 1), ('Sleep efficiency', '%', 'Sleep efficiency %', eff and eff * 100, 1)):
            add(m, u, t, num(r[k]), a, cov, s)
        add('Sleep start (minutes late)', 'min', t, 0, (on - r['_on']) / 60, cov, 1); add('Wake time (minutes late)', 'min', t, 0, (off - r['_wake']) / 60, cov, 1)
    if p[0] == 'MISSED': missed += 1
    if p[0] == 'H':
        t = float(p[1]); r = next(x for x in cyc if x['_start'] == t); cover[t] = float(p[2])
        if float(p[2]) >= .9: add('Average heart rate, whole day', 'bpm', t, num(r['Average HR (bpm)']), float(p[3]), float(p[2])); add('Highest heart rate, whole day', 'bpm', t, num(r['Max HR (bpm)']), float(p[4]), float(p[2]))
    if p[0] == 'WW' and num(p[5]) and num(p[5]) >= .9: add('Average heart rate, activity', 'bpm', float(p[1]), num(p[3]), num(p[6]), num(p[5])); add('Highest heart rate, activity', 'bpm', float(p[1]), num(p[4]), num(p[7]), num(p[5]))
    if p[0] == 'P': found.append((float(p[1]), float(p[2]), float(p[3])))
hit = lambda a, b, c, d: min(b, d) - max(a, c) > .3 * min(b - a, d - c)
wn = [(float(p[1]), float(p[2]), num(p[3])) for p in sig if p[0] == 'WP' and num(p[4]) and num(p[4]) >= .8]
got = [(w, next((f for f in found if hit(w[0], w[1], f[0], f[1])), None)) for w in wn]
for w, f in got:
    if f: add('Nap minutes asleep', 'min', w[0], w[2], f[2])
allnaps = [(when(r, 'Sleep onset'), when(r, 'Wake onset')) for r in naps]
extra = [f for f in found if not any(hit(f[0], f[1], a, b) for a, b in allnaps)]
act = [(when(r, 'Workout start time'), when(r, 'Workout end time'), num(r['Activity Strain']), num(r['Energy burned (cal)'])) for r in work]
aw_ = [a for a, p in zip(act, [p for p in sig if p[0] == 'WW']) if num(p[5]) and num(p[5]) >= .8]; det = []
for l in open(SCO):
    p = l.strip().split(',')
    if p[0] == 'W': det.append([num(x) for x in p[1:]]); continue
    if p[0] == 'C': continue
    t = float(p[0]); r = night(t)
    if not r: continue
    worn = cover.get(r['_start'], 0) >= .9
    part = '' if worn else ', band under 90 %'
    add('Day strain' + part, '0-21', t, num(r['Day Strain']), num(p[1]), step=.1); add('Calories' + part, 'kcal', t, num(r['Energy burned (cal)']), num(p[11]))
    for m, u, k, i in (('Sleep need', 'min', 'Sleep need (min)', 2), ('Sleep performance', '%', 'Sleep performance %', 3), ('Recovery', '%', 'Recovery score %', 4), ('Sleep debt', 'min', 'Sleep debt (min)', 8), ('Sleep consistency', '%', 'Sleep consistency %', 10)): add(m, u, t, num(r[k]), num(p[i]))
hits = [(a, next((d for d in det if hit(a[0], a[1], d[0], d[1])), None)) for a in aw_]
for a, d in hits:
    if d: add('Activity strain', '0-21', a[0], a[2], d[2], step=.1)
over = [d for d in det if not any(hit(d[0], d[1], a[0], a[1]) for a in act)]
with open(OUT, 'w') as f:
    o = csv.writer(f); o.writerow(['version', 'metric', 'unit', 'time', 'whoop', 'wateen', 'difference', 'difference %', 'band worn'])
    for m, u, t, w, a, c, s in rows: o.writerow([VER, m, u, D.datetime.fromtimestamp(t, D.timezone.utc).isoformat()[:16], w, round(a, 3), round(a - w, 3), round(100 * (a - w) / w, 1) if w else '', c and round(c, 3)])
def corr(x):
    a, b = [r[3] for r in x], [r[4] for r in x]
    return st.correlation(a, b) if len(x) >= 8 and len(set(a)) > 1 and len(set(b)) > 1 else None
print(f'version {VER}\n{"metric":32}{"n":>4}{"miss":>8}{"RMSE":>8}{"r":>6}{"95% range":>15}{"lean":>8}{"median":>8}{"9 in 10":>8}{"worst":>8}{"close":>7}{"  first 2/3 -> last 1/3":>24}  unit, what counts as close')
for m in dict.fromkeys(r[0] for r in rows):
    x = sorted((r for r in rows if r[0] == m), key=lambda r: r[2]); e = [r[4] - r[3] for r in x]; n = len(e); se = 1.96 * st.stdev(map(abs, e)) / math.sqrt(n) if n > 1 else 0
    miss, lean, mid, nine, worst, close = summary(e, near(m)); c = n * 2 // 3
    part = f'{summary(e[:c], 1)[0]:.2f} -> {summary(e[c:], 1)[0]:.2f}' if c and n > 5 else ''
    c_ = corr(x); print(f'{m:32}{n:4}{miss:8.2f}{math.sqrt(st.mean(v * v for v in e)):8.2f}{"" if c_ is None else f"{c_:.2f}":>6}{f"{max(0, miss - se):.2f}-{miss + se:.2f}":>15}{lean:+8.2f}{mid:8.2f}{nine:8.2f}{worst:8.2f}{100 * close:5.0f} %{part:>24}  {x[0][1]}, {near(m)}')
print(f'nights missed: {missed} | naps: {sum(1 for g in got if g[1])} of {len(wn)} found, {len(extra)} extra | activities: {sum(1 for h in hits if h[1])} of {len(aw_)} found, {len(over)} extra')
