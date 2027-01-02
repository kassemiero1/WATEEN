"""Finding WHOOP's activities: today's rule, and a learned minute-by-minute chance joined into sessions by a two-state chain (Viterbi), each day judged by the other days; and by earlier days only.
LAB=<workspace> python3 activities.py"""
import os; os.environ['OMP_NUM_THREADS'] = '1'
import numpy as np, json, warnings; warnings.filterwarnings('ignore')
from concurrent.futures import ProcessPoolExecutor
from load import sec, table, LAB
from gapfill import stepjumps, profile, usualrest, E
def build():
    s = sec(); t = s['t'].astype(np.int64); q = t // 60; m0, m1 = q[0], q[-1]; n = m1 - m0 + 1; c = np.bincount(q - m0, minlength=n); f = lambda v: np.where(c > 20, np.bincount(q - m0, np.nan_to_num(v.astype(float)), n) / np.maximum(c, 1), np.nan)
    h = f(s['hr']); st = f(stepjumps(s)) * np.maximum(c, 1); ac = f(s['acc']); act = f(s['act']); mx = profile()['max']
    N = sorted((x['outOfBed'] + E, x['restingHR']) for x in json.load(open(f'{LAB}/bk/band/nights.json')) if x.get('restingHR') and not x.get('source')); C = table('physiological_cycles'); T = (np.arange(n) + m0) * 60; r = np.full(n, 65.); day = np.zeros(n, int); sl = np.zeros(n, bool)
    for k, c_ in enumerate(C): a = T >= c_['Cycle start time']; day[a] = k; r[a] = usualrest(N, c_['Cycle start time'] + 4e4)
    for x in table('sleeps'): sl |= (T >= x['Sleep onset']) & (T < x['Wake onset'])
    x = (h - r) / (mx - r); y = np.zeros(n, bool); W = []
    for w in table('workouts'):
        a, b = int(w['Workout start time'] // 60) - m0, int((w['Workout end time'] + 30) // 60) - m0
        if a >= 0 and np.isfinite(x[a:b]).mean() >= .8: y[a:b] = True; W.append((a, b, day[a]))
    return dict(x=x, st=st, ac=ac, act=act, y=y, W=W, day=day, sl=sl, T=T)
def feats(d):
    def mv(v, a, b):  # mean from a to b minutes around each one
        k = np.nan_to_num(v); o = np.isfinite(v).astype(float); c, e = np.r_[0, np.cumsum(k)], np.r_[0, np.cumsum(o)]; n = len(v); i = np.arange(n); p, q = np.clip(i + a, 0, n), np.clip(i + b + 1, 0, n); return (c[q] - c[p]) / np.maximum(e[q] - e[p], 1)
    F = [d['x']] + [mv(d['x'], *w) for w in ((-2, 2), (-7, 7), (0, 6), (0, 13), (-6, 0), (-13, 0), (-20, -5), (5, 20))] + [np.sqrt(mv(d['st'], *w)) for w in ((-1, 1), (-5, 5), (0, 10), (-10, 0))] + [np.log(mv(d['ac'], *w) + .01) for w in ((-2, 2), (-7, 7))] + [mv((d['x'] > .5).astype(float), *w) for w in ((0, 13), (-7, 7), (-13, 0))]
    return np.nan_to_num(np.array(F).T)
def viterbi(lp, stay):
    """lp: log odds of 'active' a minute; stay: cost of switching."""
    n = len(lp); a = np.zeros(n, bool); v0, v1 = 0., -1e9; b0, b1 = np.zeros(n, bool), np.zeros(n, bool)
    for i in range(n): u0, u1 = max(v0, v1 - stay), max(v1, v0 - stay); b0[i] = v1 - stay > v0; b1[i] = v0 - stay > v1; v0, v1 = u0, u1 + lp[i]
    s = v1 > v0
    for i in range(n - 1, -1, -1): a[i] = s; s = (s ^ b1[i]) if s else (s ^ b0[i])
    return a
def runs(a, least):
    e = np.diff(np.r_[0, a.astype(int), 0]); return [(p, q) for p, q in zip(np.where(e == 1)[0], np.where(e == -1)[0]) if q - p >= least]
def rule(x, lo, dip, join, least, load):
    """Like the app's: above lo of the range, dips allowed, near ones joined, long and hard enough."""
    hi = np.nan_to_num(x) >= lo; r = []
    for p, q in runs(hi, 1):
        if r and p - r[-1][1] <= dip: r[-1][1] = q
        else: r.append([p, q])
    o = []
    for p, q in r:
        if o and p - o[-1][1] <= join and q - p >= 3: o[-1][1] = q
        else: o.append([p, q])
    return [(p, q) for p, q in o if q - p >= least and np.nansum(np.where(x[p:q] >= .31, np.exp(4 * (x[p:q] - .5)), 0)) >= load]
def match(f, W): h = lambda a, b: min(a[1], b[1]) - max(a[0], b[0]) > .3 * min(a[1] - a[0], b[1] - b[0]); return sum(any(h(w, g) for g in f) for w in W), sum(not any(h(w, g) for w in W) for g in f)
def f1(hit, extra, n): return 2 * hit / (2 * hit + extra + n - hit) if hit else 0
RULES = [(lo, dip, join, least, load) for lo in (.4, .44, .48, .52, .56) for dip in (1, 3, 5) for join in (0, 4, 8) for least in (11, 13, 15) for load in (8, 12, 16, 20)]
def learned(a):
    k, mode, kind = a; d = build(); F = feats(d); use = ~d['sl'] & np.isfinite(d['x']) & (F[:, 2] > .2); tr = use & ((d['day'] != k) if mode == 'LOO' else (d['day'] < k))
    from sklearn.linear_model import LogisticRegression; from sklearn.ensemble import HistGradientBoostingClassifier; from sklearn.preprocessing import StandardScaler
    sc = StandardScaler().fit(F[tr]); m = LogisticRegression(C=.05, max_iter=500) if kind == 'line' else HistGradientBoostingClassifier(max_iter=60, max_leaf_nodes=8, min_samples_leaf=60, learning_rate=.1)
    m.fit(sc.transform(F[tr]), d['y'][tr]); te = d['day'] == k; p = np.zeros(te.sum()); u = use[te]
    if u.any(): p[u] = m.predict_proba(sc.transform(F[te][u]))[:, 1]
    return k, mode, kind, p
if __name__ == '__main__':
    d = build(); days = sorted(set(d['day'][np.isfinite(d['x'])])); W = d['W']; n = len(W); print('days', len(days), 'activities', n); cut = {k: np.where(d['day'] == k)[0] for k in days}; per = {k: [(a - cut[k][0], b - cut[k][0]) for a, b, g in W if g == k] for k in days}
    R = {r: {k: match(rule(np.where(d['sl'][cut[k]], np.nan, d['x'][cut[k]]), *r), per[k]) for k in days} for r in RULES}; tot = lambda r, ks: np.sum([R[r][k] for k in ks], 0); cnt = lambda ks: sum(len(per[k]) for k in ks)
    b = max(RULES, key=lambda r: f1(*tot(r, days), n)); print('best rule of', len(RULES), '(flattered)', b, 'found, extra', tot(b, days), 'F1 %.2f' % f1(*tot(b, days), n))
    for mode in ('LOO', 'FWD'):
        g = np.zeros(2, int); ks = days if mode == 'LOO' else days[10:]
        for k in ks: o = [j for j in days if (j != k if mode == 'LOO' else j < k)]; g += R[max(RULES, key=lambda r: f1(*tot(r, o), cnt(o)))][k]
        print(f'rule chosen without the day, {mode}: found {g[0]} of {cnt(ks)}, extra {g[1]}, F1 {f1(*g, cnt(ks)):.2f}')
    with ProcessPoolExecutor(4) as ex: P = {(k, m, q): p for k, m, q, p in ex.map(learned, [(k, m, q) for q in ('line', 'trees') for m in ('LOO', 'FWD') for k in (days if m == 'LOO' else days[10:])])}
    for q in ('line', 'trees'):
        for mode in ('LOO', 'FWD'):
            ks = days if mode == 'LOO' else days[10:]; G = [(c, s, l) for c in (.05, .1, .2, .3, .45) for s in (2, 5, 9) for l in (11, 13)]; lp = lambda p, c: np.log(np.clip(p, 1e-4, .9999) / (1 - np.clip(p, 1e-4, .9999))) - np.log(c / (1 - c))
            V = {g: {k: match(runs(viterbi(lp(P[k, mode, q], g[0]), g[1]), g[2]), per[k]) for k in ks} for g in G}; s_ = lambda g, o: f1(*np.sum([V[g][k] for k in o], 0), cnt(o)); z = np.zeros(2, int)
            for k in ks: o = [j for j in ks if (j != k if mode == 'LOO' else j < k)] or ks[:0]; z += V[max(G, key=lambda g: s_(g, o)) if o else G[20]][k]
            print(f'learned ({q}) + chain, {mode}: found {z[0]} of {cnt(ks)}, extra {z[1]}, F1 {f1(*z, cnt(ks)):.2f}')
