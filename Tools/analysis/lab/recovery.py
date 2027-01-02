"""Recovery competition on WHOOP's own inputs. Every choice (form, usual, pull) is made inside the left-out loop.

  LAB=<workspace> python3 recovery.py
Validation: LOO = one morning out; BLOCK = five mornings in a row out; FWD = only earlier mornings (from the 11th). Prints averages only."""
import os; os.environ['OMP_NUM_THREADS'] = '1'
import numpy as np, itertools, sys
from concurrent.futures import ProcessPoolExecutor
from load import table
sig = lambda v: 100 / (1 + np.exp(-np.clip(v, -30, 30)))
def data():
    C = table('physiological_cycles'); f = lambda k: np.array([c[k] for c in C], float); ok = ~np.isnan(f('Recovery score %'))
    st = f('Day Strain'); prev = np.r_[np.nan, st[:-1]]
    d = dict(y=f('Recovery score %'), h=np.log(f('Heart rate variability (ms)')), r=f('Resting heart rate (bpm)'), b=f('Respiratory rate (rpm)'), s=f('Sleep performance %'), c=f('Sleep consistency %'),
             eff=f('Sleep efficiency %'), asleep=f('Asleep duration (min)'), need=f('Sleep need (min)'), debt=f('Sleep debt (min)'), temp=f('Skin temp (celsius)'), o2=f('Blood oxygen %'), deep=f('Deep (SWS) duration (min)'), rem=f('REM duration (min)'),
             wake=f('Wake onset'), on=f('Sleep onset'), prev=prev)
    d = {k: v[ok] for k, v in d.items()}; d['c'] = np.where(np.isnan(d['c']), 45, d['c']); return d
SD = dict(h=.15, r=2.5, b=.4)
def usual(x, kind, a, k0=0):
    """The usual before each morning. kind: win (last a), ew (half-life a), med (median of last a); k0 > 0 mixes in a start value worth k0 nights (its level is fitted by the 'start' column)."""
    out = np.full(len(x), np.nan)
    for i in range(len(x)):
        p = x[:i]
        if i == 0: out[i] = 0; continue
        if kind == 'ew': w = .5 ** (np.arange(i, 0, -1) / a); 
        else: w = np.r_[np.zeros(max(0, i - a)), np.ones(min(i, a))]
        m = np.median(p[-a:]) if kind == 'med' else (w @ p) / w.sum(); g = k0 / (k0 + w.sum()); out[i] = (1 - g) * m
    return out
def share(n, kind, a, k0):
    w = np.array([sum(.5 ** (j / a) for j in range(1, i + 1)) if kind == 'ew' else min(i, a) for i in range(n)]); return k0 / (k0 + w) if k0 else np.zeros(n)
def features(d, form, kind, a, k0=0):
    n = len(d['y']); g = share(n, kind, a, k0); X, b0, tau = [np.ones(n)], [.35], [1.]
    ref = dict(h=np.log(50), r=65., b=18.2)  # only a centre for the numbers: the 'start' column moves it
    for k, w in (('h', .27), ('r', -.27), ('b', -.27)):
        x = d[k] - ref[k]; z = (x - usual(x, kind, a, k0)) / SD[k]
        if k == 'b' and 'nobreath' in form: continue
        if k == 'b' and 'onesided' in form: z = np.maximum(z, 0)
        X.append(z); b0.append(w); tau.append(.3)
    if k0: X.append(g); b0.append(0); tau.append(1.5)
    S = d['s'] - (.19 * (d['c'] - 60) if 'nocons' in form else 0)
    if 'parts' in form:
        q = np.minimum(1, d['asleep'] / d['need']); X += [(q - .8) / .15]; b0 += [.45]; tau += [.3]
    else: X.append((S - 70) / 15); b0.append(.45); tau.append(.3)
    if 'cons' in form.split('+'): X.append((d['c'] - 50) / 15); b0.append(0); tau.append(.3)
    if 'strain' in form: X.append(np.nan_to_num(d['prev'] - 12.5) / 2); b0.append(0); tau.append(.2)
    if 'debt' in form: X.append((d['debt'] - 60) / 50); b0.append(0); tau.append(.2)
    if 'temp' in form: x = d['temp'] - 33.5; X.append((x - usual(x, kind, a, 1)) / .4); b0.append(0); tau.append(.2)
    if 'o2' in form: X.append((d['o2'] - 94.3) / 1.6); b0.append(0); tau.append(.2)
    if 'wake' in form: X.append(((d['wake'] + 10800) % 86400 / 3600 - 10) / 3); b0.append(0); tau.append(.2)
    if 'short' in form: x = d['h']; X.append((usual(x, 'win', 5) - usual(x, 'win', 30)) / .15); b0.append(0); tau.append(.3)
    if 'curve' in form: X.append(np.maximum(X[1], 0)); b0.append(0); tau.append(.3)
    return np.array(X).T, np.array(b0), np.array(tau)
def fit(X, y, b0, tau, lam, s=5.):
    """Least squares on the score itself, pulled toward the published weights. lam 0 would be free; inf is the published weights."""
    b = b0.copy(); P = np.diag(lam / tau ** 2)
    for _ in range(12):
        p = sig(X @ b); J = X * (p * (100 - p) / 100)[:, None] / s; H = J.T @ J + P; d = np.linalg.solve(H, J.T @ ((y - p) / s) - P @ (b - b0)); b = b + np.clip(d, -1, 1)
        if abs(d).max() < 1e-4: break
    return b
FORMS = ['whole', 'nocons', 'nocons+nobreath', 'nocons+onesided', 'nocons+cons', 'parts', 'parts+cons', 'nocons+strain', 'nocons+debt', 'nocons+short', 'nocons+curve', 'nocons+temp', 'nocons+o2', 'nocons+wake']
USUAL = [('win', 30, 0), ('win', 14, 0), ('win', 7, 0), ('ew', 7, 0), ('ew', 15, 0), ('med', 30, 0), ('med', 7, 0), ('win', 30, 3), ('win', 30, 7), ('win', 30, 15), ('win', 30, 30), ('ew', 7, 3), ('ew', 7, 7), ('ew', 15, 7), ('ew', 15, 15)]
LAM = [.3, 1., 4.]
FIRST, FROM = 3, 13
def inner(A, y, cols, lam):
    X, b0, tau = A; r = []
    for j in cols: tr = [k for k in cols if k != j]; r.append(abs(sig(X[j] @ fit(X[tr], y[tr], b0, tau, lam)) - y[j]))
    return np.mean(r)
def splits(n):
    yield 'LOO', [([j for j in range(n) if j != i], [i]) for i in range(FIRST, n)]
    yield 'BLOCK', [([j for j in range(n) if j not in range(s, s + 5)], list(range(s, min(n, s + 5)))) for s in range(FIRST, n, 5)]
    yield 'FWD', [(list(range(i)), [i]) for i in range(FROM, n)]
def job(a):
    form, us, lam, shuffle = a; d = data(); n = len(d['y']); A = features(d, form, *us); y = d['y']; X, b0, tau = A
    lo = 0 if us[2] else FIRST  # without a start value the first mornings have no usual
    out = dict(key=(form, us, lam))
    for name, sp in splits(n):
        p = {}; inn = {}
        for tr, te in sp:
            tr = [k for k in tr if k >= lo]; b = fit(X[tr], y[tr], b0, tau, lam)
            for i in te: p[i] = sig(X[i] @ b); inn[i] = inner(A, y, tr, lam)
        out[name] = p; out[name + 'in'] = inn
    return out
def main():
    d = data(); y = d['y']; n = len(y)
    jobs = [(f, u, l, None) for f in FORMS for u in USUAL for l in LAM]
    with ProcessPoolExecutor(4) as ex: R = list(ex.map(job, jobs, chunksize=6))
    print('mornings', n, 'candidates', len(R)); miss = lambda p: np.mean([abs(p[i] - y[i]) for i in p])
    pub = features(d, 'nocons', 'win', 30); P = sig(pub[0] @ pub[1])
    med = {'LOO': {i: np.median(np.delete(y, i)) for i in range(FIRST, n)}, 'FWD': {i: np.median(y[:i]) for i in range(FROM, n)}}
    print('published weights as they are: LOO rows %.2f, FWD rows %.2f | floor (middle of the others) %.2f, %.2f' % (np.mean(abs(P - y)[FIRST:]), np.mean(abs(P - y)[FROM:]), miss(med['LOO']), miss(med['FWD'])))
    def nested(rows, s): return {i: min(rows, key=lambda r: r[s + 'in'][i])[s][i] for i in rows[0][s]}
    def line(t, rows):
        q = {s: nested(rows, s) for s in ('LOO', 'BLOCK', 'FWD')}; best = {s: min(miss(r[s]) for r in rows) for s in q}; w = max(abs(q['LOO'][i] - y[i]) for i in q['LOO'])
        print(f'{t:34}{len(rows):5}' + ''.join(f'{miss(q[s]):8.2f} ({best[s]:.2f})' for s in q) + f'{w:8.0f}'); return q
    print('\nheld-out choice (best row, flattered)'); print(f'{"family":34}{"n":>5}{"LOO":>15}{"BLOCK":>15}{"FWD":>15}{"worst":>8}'); Q = {}
    for f in FORMS:
        Q[f] = line(f + ' | no start', [r for r in R if r['key'][0] == f and not r['key'][1][2]]); Q[f + 's'] = line(f + ' | start value', [r for r in R if r['key'][0] == f and r['key'][1][2]])
    print(); Q['all'] = line('everything, chosen inside', R); cur = line('today: nocons win30', [r for r in R if r['key'][:2] == ('nocons', ('win', 30, 0))])
    top = {}
    for s in ('LOO', 'BLOCK', 'FWD'):  # average of the ten best inside
        top[s] = {i: np.mean([r[s][i] for r in sorted(R, key=lambda r: r[s + 'in'][i])[:10]]) for i in R[0][s]}
    print('average of the ten best inside', {s: round(miss(top[s]), 2) for s in top})
    al = {s: {i: np.mean([r[s][i] for r in R]) for i in R[0][s]} for s in top}; print('average of all', {s: round(miss(al[s]), 2) for s in al})
    rng = np.random.default_rng(1)
    for nm, q in [('nocons start', Q['noconss']), ('nocons+cons', Q['nocons+cons']), ('nocons+cons start', Q['nocons+conss']), ('ten best', top), ('all averaged', al)]:
        for s in ('LOO', 'FWD'):
            g = np.array([abs(cur[s][i] - y[i]) - abs(q[s][i] - y[i]) for i in cur[s]]); B = [np.mean(g[(rng.integers(0, len(g), len(g) // 3 + 1)[:, None] + np.arange(3)).ravel() % len(g)][:len(g)]) for _ in range(4000)]
            print(f'  gain of {nm} over today, {s}: {g.mean():+.2f}  95 % {np.percentile(B, 2.5):+.2f} to {np.percentile(B, 97.5):+.2f}')
    print('by usual, form nocons, lam 1 (LOO BLOCK FWD)'); [print('  ', r['key'][1], *(round(miss(r[s]), 2) for s in ('LOO', 'BLOCK', 'FWD'))) for r in R if r['key'][0] == 'nocons' and r['key'][2] == 1]
if __name__ == '__main__': main()
