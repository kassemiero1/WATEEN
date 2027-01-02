"""Can R1 work without a WHOOP export? The long-term level is then the person's own average, and the weights are fixed. Also: how R1's gain depends on the rows. LAB=<workspace> python3 recovery_new_user.py"""
import numpy as np
from recovery import data, fit, sig, splits, FIRST, FROM
d = data(); y = d['y']; n = len(y); h = d['h']; S = (d['s'] - .19 * (d['c'] - 60) - 70) / 15; idx = np.arange(FIRST, n); late = np.arange(FROM, n)
sd = np.array([max(.15, h[max(0, i - 30):i].std(ddof=1)) if i > 2 else .15 for i in range(n)]); m = lambda W, i: h[max(0, i - W):i].mean()
def zz(W, a): return np.array([0 if i == 0 else (h[i] - (1 - a) * m(W, i) - a * m(999, i)) / sd[i] for i in range(n)])
def zr(k, c, fl): x = d[k]; return np.array([0 if i < 3 else (x[i] - x[max(0, i - 30):i].mean()) / max(fl, x[max(0, i - 30):i].std(ddof=1)) for i in range(n)])
e = lambda v, r: np.mean([abs(v[i] - y[i]) for i in r]); today = sig(.35 + .27 * zr('h', 0, .15) - .27 * zr('r', 0, 2) - .27 * zr('b', 0, .3) + .45 * S)
print('fixed weights, nothing learned (mornings 4-30, 14-30)'); print('  today                              %.2f %.2f' % (e(today, idx), e(today, late)))
for W, a in ((30, 0), (7, 0), (7, .5), (7, 1)): v = sig(.35 + .5 * zz(W, a) + .45 * S); print(f'  HRV + sleep, last {W} nights, {a} of it the long-term average   {e(v, idx):.2f} {e(v, late):.2f}')
def run(X, b0, tau):
    o = {}
    for s, sp in splits(n):
        p = {}
        for tr, te in sp:
            tr = [k for k in tr if k >= FIRST]; b = fit(X[tr], y[tr], b0, tau, 1.)
            for i in te: p[i] = sig(X[i] @ b)
        o[s] = np.mean([abs(p[i] - y[i]) for i in p])
    return o
print('weights learned, no fitted level: LOO BLOCK FWD')
for W, a in ((30, 0), (7, 0), (7, .3), (7, .5), (7, 1)): o = run(np.c_[np.ones(n), zz(W, a), S], np.array([.35, .38, .45]), np.array([1, .3, .3])); print(f'  last {W}, {a} long-term', *(round(v, 2) for v in o.values()))
