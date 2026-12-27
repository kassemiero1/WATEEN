"""Wateen's calculations in Python, kept in step with the Swift (each part names its Swift source).
Standard library only. Data: a Wateen backup (BK) and a WHOOP export (WH) under WATEEN_DATA."""
import bisect, collections, csv, datetime as dt, glob, json, math, os, pickle, plistlib, statistics as stt
from lib import decode, pct, mean, sd, clean, rmssd
TZ = dt.timezone(dt.timedelta(hours=3)); REF = 978307200
D = os.environ.get('WATEEN_DATA', 'data').rstrip('/') + '/'
BK = D + os.environ.get('BK', 'bk21'); WH = D + os.environ.get('WH', 'wh20')
f = lambda t: dt.datetime.fromtimestamp(t, TZ).strftime('%m-%d %H:%M')
day = lambda t: dt.datetime.fromtimestamp(t, TZ).strftime('%Y-%m-%d')
def midnight(t):
    d = dt.datetime.fromtimestamp(t, TZ); return d.replace(hour=0, minute=0, second=0, microsecond=0).timestamp()

# ---- Epochs.swift
def epochs():
    p = D + 'epochs_%s.pkl' % os.path.basename(BK)
    if os.path.exists(p): return pickle.load(open(p, 'rb'))
    recs = {}
    for fn in sorted(glob.glob(BK + '/band/records-*.bin')):
        for r in decode(open(fn, 'rb').read()):
            k = r['t']
            if k in recs and recs[k]['motion'] is not None and r['motion'] is None: continue
            recs[k] = r
    R = [recs[k] for k in sorted(recs)]
    inc = collections.Counter(); last = lt = lc = None
    for r in R:
        s = r['steps']
        if s is None: continue
        if last is None: last, lt, lc = s, r['t'], r['t']; continue
        rise = s - last
        if rise < 0: rise = s + 65536 - last if last > 60000 and s < 5536 else s
        if rise > 0:
            gap = r['t'] - lt; since = min(gap, 7200) if gap > 60 else min(60, max(1, r['t'] - lc))
            inc[r['t'] // 30 * 30] += min(rise, int(4 * since)); lc = r['t']
        last, lt = s, r['t']
    g = collections.defaultdict(list)
    for r in R: g[r['t'] // 30 * 30].append(r)
    E = []
    for k in sorted(g):
        x = g[k]; hr = [r['bpm'] for r in x if r['bpm']]; ac = [r['acc'] for r in x if r['acc'] is not None]
        tm = [r['temp'] for r in x if r['temp'] is not None]; ms = [r['motion'] for r in x if r['motion'] is not None]
        E.append(dict(t=k, bpm=mean(hr), rr=[v for r in x for v in r['rr']], mv=mean(ac), steps=inc.get(k, 0), temp=mean(tm),
                      motion=collections.Counter(ms).most_common(1)[0][0] if ms else None, peak=max(hr) if hr else None, n=len(x)))
    pickle.dump(E, open(p, 'wb')); return E
class Band:
    def __init__(s): s.E = epochs(); s.T = [e['t'] for e in s.E]
    def cut(s, a, b): return s.E[bisect.bisect_left(s.T, a):bisect.bisect_left(s.T, b)]

# ---- Sleep.swift (SleepAnalyzer.analyze, lastWakeUp, respiratoryRate)
MT = 0.03
def still(x):
    if x['motion'] is not None: return x['motion'] in (1, 2)
    if x['mv'] is not None: return x['mv'] < MT
    return x['steps'] == 0
def last_wake(st, tail=40, aw=30):
    end = len(st)
    while end > 0:
        i = end; found = None
        while i > 0:
            if st[i-1] != 0: i -= 1; continue
            k = i
            while k > 0 and st[k-1] == 0: k -= 1
            if i - k >= aw: found = (k, i); break
            i = k
        if not found or found[0] <= 0 or end - found[1] >= tail: break
        end = found[0]
    return end
def first_sleep(e, i):
    """SleepAnalyzer.firstSleep: where the sleep just before i began (45+ min, 20 min gap at most)."""
    lo = max(0, i - 480)
    n = analyze(e[lo:i], .5) if i - lo >= 90 else None
    if not n or n['asleep'] < 45 or e[i]['t'] - n['off'] > 1200: return None
    if i - next((k for k in range(lo, i) if e[k]['t'] >= n['off']), i) > 40: return None
    return next(k for k in range(lo, i) if e[k]['t'] >= n['on'])
def analyze(e, min_h=3.0, join=True):
    if len(e) < int(min_h * 120): return None
    hrs = [x['bpm'] for x in e if x['bpm']]
    if not hrs: return None
    med = pct(hrs, 50); th = med + 2
    sleepy = lambda x: still(x) and (x['bpm'] or med) <= th
    bridges = lambda x: x['motion'] == 3 and x['mv'] is not None and x['mv'] < MT and (x['bpm'] or med) <= th
    best = None; rs = None; gap = 0; last = -1; br = False; after = 0
    def cand(b, s, l): return (s, l + 1) if b is None or l + 1 - s > b[1] - b[0] else b
    for i, x in enumerate(e):
        if i and x['t'] - e[i-1]['t'] > 1200 and rs is not None and last >= rs: best = cand(best, rs, last); rs = None; gap = 0; br = False
        if sleepy(x):
            if rs is None: rs = i
            gap = 0
            if br:
                after += 1
                if after >= 20: br = False; last = i
            else: last = i
        elif rs is not None and bridges(x):
            gap = 0
            if not br: br = True; after = 0
        elif rs is not None:
            gap += 1
            if gap > 40: best = cand(best, rs, last); rs = None; gap = 0; br = False
    if rs is not None and last >= rs: best = cand(best, rs, last)
    if best is None or (best[1] - best[0]) / 120 < min_h: return None
    lo = first_sleep(e, best[0]) if join and min_h >= 3 else None
    early = best[0] - lo if lo is not None else 0
    night = e[best[0]-early:best[1]]; n = len(night)
    own = pct([x['bpm'] for x in night[:early] if x['bpm']], 50) if early else None
    nm = pct([x['bpm'] for x in night if x['bpm']], 50) or med
    er = [rmssd(x['rr']) for x in night]; rmed = pct([v for v in er if v], 50)
    sh = []; sw = []; sl = []
    for i in range(n):
        lo = max(0, i-5); hi = min(n-1, i+5); w = [x['bpm'] for x in night[lo:hi+1] if x['bpm']]
        sh.append(mean(w) if w else nm); sw.append(sd(w) or 0)
        r = [math.log(v) for v in er[lo:hi+1] if v and v > 0]; sl.append(mean(r) if r else None)
    de = pct(sh, 40); dl = pct(sh, 30); vc = pct([v for v in sl if v is not None], 60); cc = pct(sh, 50)
    st = []
    for i, x in enumerate(night):
        hr = x['bpm'] or nm
        if not (still(x) or bridges(x)) or hr > ((own if i < early else None) or nm) + 10: st.append(0); continue
        if sl[i] is not None and vc is not None:
            if sl[i] >= vc and sh[i] < cc: st.append(2); continue
        elif sh[i] < (de if i/n < 0.6 else dl) and sw[i] < 6 and not (er[i] is not None and rmed and er[i] < 0.6*rmed): st.append(2); continue
        st.append(3 if hr > nm and sw[i] >= 1.5 and i > 120 else 1)
    for i in range(1, n-1):
        if st[i-1] == st[i+1] != st[i]: st[i] = st[i-1]
    end = last_wake(st); st = st[:end]; night = night[:end]
    on = next((i for i in range(len(st)) if i + 20 <= len(st) and all(st[i:i+20])), None)
    if on is not None and on > 10: st = st[on-10:]; night = night[on-10:]
    if not st: return None
    on = next((i for i in range(len(st)) if all(st[i:i+20])), 0)
    wl = []
    for w in range(0, len(night)-9, 10):
        ix = [j for j in range(w, w+10) if st[j] in (1, 2)]
        if len(ix) >= 8:
            v = rmssd([r for j in ix for r in night[j]['rr']])
            if v: wl.append(math.log(v))
    hb = [x['bpm'] for x, k in zip(night, st) if k and x['bpm']]
    return dict(on=night[0]['t'], off=night[-1]['t'] + 30, asleep=sum(1 for k in st if k)/2, fell=night[0]['t'] + 30*on,
                eff=sum(1 for k in st if k)/len(st), hrv=math.exp(mean(wl)) if len(wl) >= 3 else None, rhr=pct(hb, 50) if hb else None,
                temp=mean([x['temp'] for x in night if x['temp'] is not None]), resp=breathing([x for x, k in zip(night, st) if k]), st=st, night=night)
def breathing(a):
    rates = []
    for k in range(0, len(a) - 9, 10):
        rr = clean([v for x in a[k:k+10] for v in x['rr']])
        if len(rr) < 120: continue
        d = [rr[i] - sum(rr[i-2:i+3])/5 for i in range(2, len(rr)-2)]
        r = sum(1 for i in range(1, len(d)-1) if d[i] > d[i-1] and d[i] >= d[i+1] and d[i] > 3) / max(0.1, sum(rr)/60000)
        if 6 <= r <= 30: rates.append(r)
    return pct(rates, 50) - 0.5 if rates else None

# ---- SleepScore.swift (NapDetector, SleepDebt), NightNeed.swift
def nap_one(e, mn=45):
    r = analyze(e, 1/3)
    return r if r and r['asleep'] >= mn and r['off'] - r['on'] <= 4.5*3600 else None
def naps_377(e, depth=0):
    """Naps as release #377 found them (kept for before/after)."""
    if depth > 3 or len(e) < 40: return []
    n = nap_one(e, 20 if depth == 0 else 45)
    if not n: return []
    return naps_377([x for x in e if x['t'] < n['fell']-1800], depth+1) + [(n['fell'], n['off'])] + naps_377([x for x in e if x['t'] > n['off']+1800], depth+1)
def naps_in(e, depth=0):
    """NapDetector.all: only where the band sent movement, 45 minutes asleep. Each ends after its
    minutes asleep (Nap.asleepMinutes), which is what comes off the need."""
    if depth == 0: e = [x for x in e if x['motion'] is not None or x['mv'] is not None]
    if depth > 3 or len(e) < 40: return []
    n = nap_one(e)
    if not n: return []
    return naps_in([x for x in e if x['t'] < n['fell']-1800], depth+1) + [(n['fell'], n['fell'] + 60*n['asleep'])] + naps_in([x for x in e if x['t'] > n['off']+1800], depth+1)
strain_h = lambda s: 12.4 * (min(21, max(0, s))/10)**2.68 / 60
def carried(need, slept):
    """SleepDebt.carried, hours."""
    return min(127/60, max(0, need - slept) * (.5 if slept < .57*need else 9/14))

def load_nights(band=None, steady=True):
    """Saved nights; breathing worked out again the steady way from records (BandStore.migrateBreathingSteady)."""
    N = []
    for n in sorted(json.load(open(BK + '/band/nights.json')), key=lambda n: n['outOfBed']):
        on = n['inBed'] + REF; off = n['outOfBed'] + REF
        o = dict(on=on, off=off, asleep=n['asleepMinutes'], fell=on + 60*n['latencyMinutes'], eff=n['efficiency'], hrv=n.get('rmssd'),
                 rhr=n.get('restingHR'), temp=n.get('skinTemp'), resp=n.get('respiratoryRate'), src=n.get('source'))
        if steady and band and not o['src'] and o['resp']:
            E = {x['t']: x for x in band.cut(on, off)}
            v = breathing([E[int(on)//30*30 + 30*i] for i, k in enumerate(n['stages']) if k and int(on)//30*30 + 30*i in E])
            if v: o['resp'] = v
        N.append(o)
    return N
def load_days(): return {day(d['day'] + REF): d for d in json.load(open(BK + '/band/days.json'))}
def whoop():
    p = lambda s: dt.datetime.strptime(s, '%Y-%m-%d %H:%M:%S').replace(tzinfo=TZ).timestamp()
    g = lambda r, k: float(r[k]) if r.get(k) else None
    S = [dict(on=p(r['Sleep onset']), off=p(r['Wake onset']), nap=r['Nap'] == 'true', asleep=g(r, 'Asleep duration (min)'), need=g(r, 'Sleep need (min)'),
              debt=g(r, 'Sleep debt (min)'), perf=g(r, 'Sleep performance %'), cons=g(r, 'Sleep consistency %'), eff=g(r, 'Sleep efficiency %'),
              deep=g(r, 'Deep (SWS) duration (min)'), rem=g(r, 'REM duration (min)'), light=g(r, 'Light sleep duration (min)')) for r in csv.DictReader(open(WH + '/sleeps.csv'))]
    C = [dict(start=p(r['Cycle start time']), end=p(r['Cycle end time']) if r['Cycle end time'] else None, rec=g(r, 'Recovery score %'), rhr=g(r, 'Resting heart rate (bpm)'),
              hrv=g(r, 'Heart rate variability (ms)'), temp=g(r, 'Skin temp (celsius)'), resp=g(r, 'Respiratory rate (rpm)'), strain=g(r, 'Day Strain'),
              off=p(r['Wake onset']) if r['Wake onset'] else None, perf=g(r, 'Sleep performance %')) for r in csv.DictReader(open(WH + '/physiological_cycles.csv'))]
    A = [dict(on=p(r['Workout start time']), off=p(r['Workout end time']), name=r['Activity name'], strain=g(r, 'Activity Strain')) for r in csv.DictReader(open(WH + '/workouts.csv'))]
    return sorted(S, key=lambda s: s['on']), sorted(C, key=lambda c: c['start']), A
def tuning():
    p = plistlib.load(open(BK + '/settings.plist', 'rb')); c = p.get('calibration.v2')
    return json.loads(c) if c else {}

def night_naps(N, split):
    """Night indexes that count as a nap: of two sleeps under `split` hours apart, the shorter
    (MainSleep.split in Swift; 0 = off, as shipped in #377)."""
    keep = list(range(len(N)))
    if split:
        while True:
            close = [(a, b) for a, b in zip(keep, keep[1:]) if N[b]['on'] - N[a]['off'] < split*3600]
            if not close: break
            keep.remove(min((i for p in close for i in p), key=lambda i: N[i]['asleep']))
    return keep
class Model:
    """Need, sleep score and recovery for each saved night, as BandInsights/DayHistory work them out.
    share: carry that part of each shortfall, as before 27 Dec 2026 (0.8); None: `carried`."""
    def __init__(s, band, N, days, base=7.75, split=12, w=(0.30, 0.30, 0.50, 0.30), share=None, find=naps_in, middle=0.35):
        s.middle = middle
        s.b, s.N, s.days, s.base, s.split, s.w, s.share, s.find = band, N, days, base, split, w, share, find
        s.cache = {}
    def naps(s, a, b):
        if (a, b) not in s.cache: s.cache[(a, b)] = s.find(s.b.cut(a, b)) if a < b else []
        return s.cache[(a, b)]
    def strain(s, t): d = s.days.get(day(t)); return d.get('strain') if d else None
    def score(s, i):
        n = s.N[i]
        upto = [j for j in range(i+1) if j == i or (s.N[j]['off'] <= n['on'] and day(s.N[j]['off']) != day(n['off']))]
        kept = [upto[k] for k in night_naps([s.N[j] for j in upto], s.split)]
        dropped = [s.N[j] for j in upto if j not in kept]
        before = [s.N[j] for j in kept if j != i]
        def gap_naps(a, b):
            cuts = [d for d in dropped if d['on'] >= a - 1800 and d['off'] <= b]; out = []; x = a
            for d in cuts: out += s.naps(x, d['on']) + [(d['fell'], d['fell'] + 60*d['asleep'])]; x = d['off'] + 1800
            return out + s.naps(x, b)
        prev = before[-1] if before and n['on'] - before[-1]['off'] < 36*3600 else None
        st = s.strain(midnight(n['off']) - 43200); sp = strain_h(st) if st else 0
        debt = 0
        if prev:
            pw = before[-5]['off'] if len(before) > 4 else None
            for k in range(max(0, len(before)-4), len(before)):
                c = before[k]; a = (before[k-1]['off'] if k else c['on'] - 16*3600) + 1800
                sx = s.strain(pw or c['on'] - 12*3600)
                nd = max(1, s.base + (strain_h(sx) if sx else 0) + debt - sum(y-x for x, y in gap_naps(a, c['on']))/3600)
                debt = min(127/60, s.share*max(0, nd - c['asleep']/60)) if s.share else carried(nd, c['asleep']/60); pw = c['off']
        raw = round((s.base + sp + debt)*60)/60
        a = (prev['off'] if prev else n['on'] - 16*3600) + 1800
        nap = sum(y-x for x, y in gap_naps(a, n['on']))/60
        need = max(1, raw - nap/60)*60
        # consistency: every sleep and nap of the 5 days up to waking (SleepConsistency)
        past = [s.N[j] for j in range(i)]
        near = [c for c in before[-5:]]; nap_list = gap_naps(a, n['on'])
        for k, c in enumerate(near):
            x = before[len(before)-len(near)+k-1]['off'] if len(before)-len(near)+k else c['on'] - 16*3600
            nap_list += gap_naps(x + 1800, c['on'])
        reg = regularity([(p['fell'], p['off']) for p in past[-8:] + [n]] + nap_list, n['off'])
        q = min(1, n['asleep']/need)
        perf = min(100, max(0, 71/(1+math.exp(-8.35*(q-0.449))) + 0.19*(45 if reg is None else reg) + 0.37*n['eff']*100 - 33.8))
        rec = None; z = None
        P = past[-30:]
        if len(P) >= 3 and n['hrv']:
            zz = lambda v, x, fl: (v - mean(x))/max(sd(x), fl)
            z = dict(h=zz(math.log(n['hrv']), [math.log(p['hrv']) for p in P], 0.15), r=zz(n['rhr'], [p['rhr'] for p in P], 2),
                     b=zz(n['resp'], [p['resp'] for p in P if p['resp']], 0.3) if n['resp'] else 0)
            rec = recovery(z, round(perf), s.w, s.middle)
        return dict(need=need, debt=debt*60, strain=sp*60, nap=nap, reg=reg, perf=perf, rec=rec, z=z)
def recovery(z, perf, w=(0.30, 0.30, 0.50, 0.30), middle=0.35):
    x = w[0]*z['h'] - w[1]*z['r'] + w[2]*(perf-70)/15 - w[3]*z['b']
    return min(99, max(1, round(100/(1+math.exp(-(middle+0.9*x))))))
def regularity(sleeps, wake, days=4, fade=.7, power=3):
    """SleepConsistency in SleepScore.swift: the day up to `wake` against each of the 4 before it, minute by minute."""
    first = int(wake//60) - 1440*(days+1); m = [False]*1440*(days+1)
    for a, b in sleeps:
        for i in range(max(0, int(a//60) - first), min(len(m), int(b//60) - first)): m[i] = True
    now = m[-1440:]; top = under = 0
    for k in range(1, days+1):
        then = m[1440*(days-k):1440*(days-k+1)]
        if any(then): w = fade**(k-1); top += w*sum(x == y for x, y in zip(now, then))/1440; under += w
    return 100*(top/under)**power if under else None

# ---- EnergyBurn.swift: calories a minute from the median of three epochs' heart rate.
def rest_kcal(age, female, kg, cm):
    return 655.0955 + 9.5634*kg + 1.8496*cm - 4.6756*age if female else 66.473 + 13.7516*kg + 5.0033*cm - 6.755*age
def effort(x): return min(1, 1.72*min(1, max(0, (x-.3)/.1))*max(0, x)**2.5)
def kcal(e, seconds, rest, mx, age, female, kg, cm, scale=1):
    """`rest`: the usual resting HR. scale: BurnModel.calibrated's."""
    b = [x for x in e if x['bpm']]; vo2 = 44.5 - .30*age if female else 51.5 - .33*age; most = (vo2 - 3.5)*kg*5/1000; on = 0
    for i in range(len(b)):
        near = sorted(x['bpm'] for x in b[max(0, i-1):i+2] if abs(x['t'] - b[i]['t']) <= 60)
        on += effort((near[len(near)//2] - rest)/(mx - rest))*most*scale/2
    return on + rest_kcal(age, female, kg, cm)*seconds/86400

# ---- Workouts.swift (WorkoutDetector). Max HR from the backup's birth year (HeartZones.ageMax).
def _max_hr():
    try: y = plistlib.load(open(BK + '/settings.plist', 'rb')).get('profile.birthYear', 1995)
    except OSError: y = 1995
    return round(208 - 0.7*max(14, dt.date.today().year - y))
MAXHR = _max_hr()
def trimp(bt, rest, mx=MAXHR):
    t = 0
    for x in bt:
        if x['bpm']:
            r = max(0, min(1, (x['bpm']-rest)/(mx-rest)))
            if r >= .25: t += .5*r*.64*math.exp(1.92*r)
    return t
# Strain (Recovery.swift, WhoopTuning.swift), from 27 Dec 2026. rest = the usual resting HR: the mean of
# the 30 nights before.
def load(bt, rest, mx=MAXHR):
    return sum(.5*math.exp(4*(r - .5)) for x in bt if x['bpm'] for r in [min(1, (x['bpm']-rest)/(mx-rest))] if r >= .31)
def strain(l, start=3.39, rise=5.46, g=.027, l0=5.42):
    f = lambda v: start + rise*math.log(1 + g*v)
    if l <= 0: return 0
    return min(21, f(l)) if l >= l0 else f(l0)*(l/l0)**(l0*rise*g/(1 + g*l0)/f(l0))
def activities(e, rest, mx=MAXHR, quiet=True):
    th = rest + .5*(mx-rest); B = []; i = 0
    while i < len(e):
        if not (e[i]['bpm'] and e[i]['bpm'] >= th): i += 1; continue
        j = hi = i; dip = 0
        while j+1 < len(e):
            n = e[j+1]
            if n['t'] - e[j]['t'] > 180: break
            if (n['bpm'] or 0) >= th: hi = j+1; dip = 0
            else:
                dip += 1
                if dip > 6: break
            j += 1
        if B and e[i]['t'] - (e[B[-1][1]]['t']+30) <= 480: B[-1] = (B[-1][0], hi)
        else: B.append((i, hi))
        i = hi + 1
    counts = lambda p: bool(p) and p[-1]['t'] + 30 - p[0]['t'] >= 720 and trimp(p, rest, mx) >= 10
    out = [active(e[a:z+1], rest, mx, counts) if quiet else (e[a:z+1] if counts(e[a:z+1]) else None) for a, z in B]
    return [p for p in out if p]
def active(bt, rest, mx, counts):
    """Under 30 min: split at quiet stretches (4 min, HR < 40 % of reserve, < 15 steps/min), keep first to last part that counts."""
    if bt[-1]['t'] + 30 - bt[0]['t'] >= 1800 or len(bt) < 8: return bt if counts(bt) else None
    q = [False]*len(bt); lim = rest + .40*(mx-rest)
    for i in range(len(bt)-7):
        w = bt[i:i+8]; h = mean([x['bpm'] for x in w if x['bpm']])
        if h and h < lim and sum(x['steps'] for x in w)/4 < 15: q[i:i+8] = [True]*8
    parts = []; s = None
    for i, k in enumerate(q + [True]):
        if k and s is not None: parts.append((s, i)); s = None
        elif not k and s is None: s = i
    good = [p for p in parts if counts(bt[p[0]:p[1]])]
    return bt[good[0][0]:good[-1][1]] if good else None
