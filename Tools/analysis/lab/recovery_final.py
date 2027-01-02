"""One locked recovery candidate against today's form, same mornings, same loops, same pull; on WHOOP's inputs and on the band's own readings (im/det_new.csv, the app's code).
R1: HRV and sleep only; usual HRV = half the last 7 nights, half a long-term level. LAB=<workspace> python3 recovery_final.py"""
import csv, datetime as D, numpy as np
import recovery as rc, os
from recovery import data, usual, share, fit, sig, splits, FIRST, FROM
LAB = os.environ['LAB']; d = data(); y = d['y']; n = len(y)
B = {k: d[k].copy() for k in d}; got = np.zeros(n, bool)
for r in csv.DictReader(open(f'{LAB}/im/det_new.csv')):
    k = {'HRV': 'h', 'Resting heart rate': 'r', 'Breathing rate': 'b', 'Sleep performance': 's', 'Sleep consistency': 'c'}.get(r['metric'])
    if not k: continue
    t = D.datetime.fromisoformat(r['time'] + '+00:00').timestamp(); i = int(abs(d['wake'] - t).argmin())
    if abs(d['wake'][i] - t) < 5400: v = float(r['wateen']); B[k][i] = np.log(v) if k == 'h' else v; got[i] |= k == 'h'
def spread(x, W, fl): return np.array([max(fl, x[max(0, i - W):i].std(ddof=1)) if i > 2 else fl for i in range(n)])
def design(d, form):
    S = (d['s'] - .19 * (d['c'] - 60) - 70) / 15; o = np.ones(n); z = lambda k, c, W, k0, f: (d[k] - c - usual(d[k] - c, 'win', W, k0)) / spread(d[k], 30, f); H = np.log(50)
    if form == 'today': return np.c_[o, z('h', H, 30, 0, .15), z('r', 65, 30, 0, 2), z('b', 18.2, 30, 0, .3), S], np.array([.35, .27, -.27, -.27, .45]), np.array([1, .3, .3, .3, .3])
    if form == 'R1': return np.c_[o, z('h', H, 7, 7, .15), S, share(n, 'win', 7, 7)], np.array([.35, .38, .45, 0]), np.array([1, .3, .3, 1.5])
    if form == 'R1 without anchor': return np.c_[o, z('h', H, 7, 0, .15), S], np.array([.35, .38, .45]), np.array([1, .3, .3])
    if form == 'HRV against one fixed level': return np.c_[o, (d['h'] - H) / .15, S], np.array([.35, .38, .45]), np.array([1, .3, .3])
    if form == 'R1 + resting, breathing': return np.c_[o, z('h', H, 7, 7, .15), z('r', 65, 7, 7, 2), z('b', 18.2, 7, 7, .3), S, share(n, 'win', 7, 7)], np.array([.35, .27, -.27, -.27, .45, 0]), np.array([1, .3, .3, .3, .3, 1.5])
    if form == 'half R1, half today': return None
def run(d, form, ok):
    if form.startswith('half'): a, b = run(d, 'R1', ok), run(d, 'today', ok); return {s: {i: (a[s][i] + b[s][i]) / 2 for i in a[s]} for s in a}
    X, b0, tau = design(d, form); lo = 0 if form in ('R1', 'HRV against one fixed level', 'R1 + resting, breathing') else FIRST; o = {}
    for s, sp in splits(n):
        p = {}
        for tr, te in sp:
            tr = [k for k in tr if k >= lo and ok[k]]; b = fit(X[tr], y[tr], b0, tau, 1.)
            for i in te:
                if ok[i]: p[i] = sig(X[i] @ b)
        o[s] = p
    return o
rng = np.random.default_rng(2)
def stat(p, f): return f(np.array([p[i] - y[i] for i in p]))
for nm, dd, ok in (("WHOOP's inputs", d, np.ones(n, bool)), ("the band's own readings", B, got)):
    T = run(dd, 'today', ok); print(f'\n{nm}: {len(T["LOO"])} mornings, {len(T["FWD"])} judged by earlier ones only'); print(f'{"":30}   LOO  BLOCK    FWD |  LOO: median  worst  within 5  colour  late half | gain over today LOO, FWD (95 %)')
    for f in ('today', 'R1', 'R1 without anchor', 'HRV against one fixed level', 'R1 + resting, breathing', 'half R1, half today'):
        o = run(dd, f, ok); a = lambda s: stat(o[s], lambda e: abs(e).mean()); e = np.array([abs(o['LOO'][i] - y[i]) for i in o['LOO']]); c = np.mean([np.digitize(round(o['LOO'][i]), [34, 67]) == np.digitize(y[i], [34, 67]) for i in o['LOO']]); G = []
        for s in ('LOO', 'FWD'): g = np.array([abs(T[s][i] - y[i]) - abs(o[s][i] - y[i]) for i in T[s]]); q = [g[(rng.integers(0, len(g), len(g) // 3 + 1)[:, None] + np.arange(3)).ravel() % len(g)][:len(g)].mean() for _ in range(4000)]; G.append('%+.2f (%+.2f to %+.2f)' % (g.mean(), *np.percentile(q, [2.5, 97.5])))
        print(f'{f:30}{a("LOO"):6.2f}{a("BLOCK"):7.2f}{a("FWD"):7.2f} |{np.median(e):13.1f}{e.max():7.0f}{100 * np.mean(e <= 5):8.0f} %{100 * c:6.0f} %{e[len(e) // 2:].mean():11.2f} | ' + ('' if f == 'today' else '  '.join(G)))
X, b0, tau = design(d, 'R1'); b = fit(X, y, b0, tau, 1.); print('\nR1 weights on all mornings: middle %.2f HRV %.2f sleep %.2f start %.2f' % tuple(b))
