"""Recovery, second round: how the signals are scaled, fewer inputs, and pooling two published equations without fitting. Same held-out loops as recovery.py. LAB=<workspace> python3 recovery2.py"""
import os; os.environ['OMP_NUM_THREADS'] = '1'
import numpy as np, itertools
from concurrent.futures import ProcessPoolExecutor
from recovery import data, usual, share, fit, sig, splits, inner, FIRST, FROM
d = data(); y = d['y']; n = len(y); SL = (d['s'] - .19 * (d['c'] - 60) - 70) / 15
def spread(x, W, floor): return np.array([max(floor, x[max(0, i - W):i].std(ddof=1)) if i > 2 else floor for i in range(n)])
def feats(a):
    """inputs, usual window, spread window and floor (share of the usual floor), start value, bend above usual."""
    inp, W, V, fl, k0, bend = a; X, b0, tau = [np.ones(n)], [.35], [1.]
    for k, f, c, w in (('h', .15, np.log(50), .27), ('r', 2., 65, -.27), ('b', .3, 18.2, -.27)):
        if k not in inp: continue
        x = d[k] - c; z = (x - usual(x, 'win', W, k0)) / spread(x, V, f * fl); z = np.clip(z, -4, 4); X.append(z); b0.append(w * (1.4 if inp == 'h' else 1)); tau.append(.3)
        if k == 'h' and bend: X.append(np.maximum(z, 0)); b0.append(0); tau.append(.3)
    X.append(SL); b0.append(.45); tau.append(.3)
    if k0: X.append(share(n, 'win', W, k0)); b0.append(0); tau.append(1.5)
    return np.array(X).T, np.array(b0), np.array(tau)
ALL = [a for a in itertools.product(('hrb', 'hr', 'h'), (7, 14, 30), (14, 30), (1, .5, .25), (0, 7), (0, 1))]
def job(a):
    A = feats(a); X, b0, tau = A; lo = 0 if a[4] else FIRST; o = {'key': a}
    for s, sp in splits(n):
        p, q = {}, {}
        for tr, te in sp:
            tr = [k for k in tr if k >= lo]; b = fit(X[tr], y[tr], b0, tau, 1.); v = inner(A, y, tr, 1.)
            for i in te: p[i] = sig(X[i] @ b); q[i] = v
        o[s] = p; o[s + 'in'] = q
    return o
def published():
    """Two equations by other people, nothing fitted here: today's weights, and majcheradam/whoop-formulas (MIT), fitted there to another wearer."""
    X, b0, _ = feats(('hrb', 30, 30, 1, 0, 0)); A = X @ b0; h = d['h']; L = np.full(n, np.nan)
    for i in range(3, n):
        a, b = h[i] - np.median(h[max(0, i - 7):i]), h[i] - np.median(h[max(0, i - 30):i]); v = max(.05, h[max(0, i - 30):i].std(ddof=1)); p = (d['s'][i] - 75) / 10
        L[i] = .63 + 2.96 * a + 5.13 * a * a + 3.87 * b * b + .51 * b / v - 1.22 * max(b - a, 0) - .62 * np.log(v / .15) + .197 * p + .198 * min(p + 1, 0) - .006 * (d['c'][i] - 60)
    return A, L
if __name__ == '__main__':
    with ProcessPoolExecutor(4) as ex: R = list(ex.map(job, ALL, chunksize=8))
    M = lambda p: np.mean([abs(p[i] - y[i]) for i in p]); S = ('LOO', 'BLOCK', 'FWD')
    def line(t, rows): q = {s: {i: min(rows, key=lambda r: r[s + 'in'][i])[s][i] for i in rows[0][s]} for s in S}; print(f'{t:38}{len(rows):4}' + ''.join(f'{M(q[s]):7.2f} ({min(M(r[s]) for r in rows):.2f})' for s in S)); return q
    print('candidates', len(R)); print('chosen inside (best row, flattered): LOO BLOCK FWD')
    for j, nm in enumerate(('inputs', 'usual window', 'spread window', 'spread floor', 'start', 'bend')):
        for v in dict.fromkeys(a[j] for a in ALL): line(f'{nm} = {v}', [r for r in R if r['key'][j] == v])
    line('everything', R); line('today', [r for r in R if r['key'] == ('hrb', 30, 30, 1, 0, 0)])
    A, L = published(); k = np.arange(n) >= FIRST; f = np.arange(n) >= FROM; e = lambda v, m: np.mean(abs(sig(v) - y)[m])
    print('\nnothing fitted:          mornings 4-30, 14-30'); print('  today\'s standard weights %.2f %.2f' % (e(A, k), e(A, f))); print('  whoop-formulas           %.2f %.2f' % (e(L, k), e(L, f))); print('  the two averaged         %.2f %.2f' % (e((A + L) / 2, k), e((A + L) / 2, f)))
    T = y[k]; lg = np.log(np.clip(T, 1, 99) / (100 - np.clip(T, 1, 99)))
    def shift(v, mode):  # only the level is learned
        o = []; idx = np.where(k)[0]
        for i in (idx if mode == 'LOO' else np.where(f)[0]): tr = [j for j in idx if (j != i if mode == 'LOO' else j < i)]; G = np.arange(-1.5, 1.51, .05); c = G[np.argmin([np.sum((sig(v[tr] + g) - y[tr]) ** 2) + 3 * g * g for g in G])]; o.append(abs(sig(v[i] + c) - y[i]))
        return np.mean(o)
    for t, v in (("today's", A), ('whoop-formulas', L), ('averaged', (A + L) / 2)): print(f'  {t}, only its level learned: LOO {shift(v, "LOO"):.2f} FWD {shift(v, "FWD"):.2f}')
    r = np.corrcoef(sig(A)[k] - y[k], sig(L)[k] - y[k])[0, 1]; print('  correlation of the two equations\' misses %.2f' % r)
    res = (sig(A) - y)[k]; print('misses on neighbouring mornings, correlation %.2f' % np.corrcoef(res[1:], res[:-1])[0, 1]); g = [(np.sign(np.diff(y[k])) == np.sign(np.diff(sig(v)[k]))).mean() for v in (A, L, (A + L) / 2)]; print('direction of change right', np.round(g, 2)); band = lambda v: np.digitize(np.round(v), [34, 67]); print('colour right', [round(np.mean(band(sig(v)[k]) == band(y[k])), 2) for v in (A, L, (A + L) / 2)])
