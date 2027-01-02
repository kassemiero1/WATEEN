"""Tries to break the two recovery findings: the start value, and sleep consistency as its own term. Form and pull are fixed here (nocons, lam 1), so nothing is chosen.
Controls: any slow made-up series as the extra column; a plain straight line in time; only the later mornings. LAB=<workspace> python3 recovery_check.py"""
import os; os.environ['OMP_NUM_THREADS'] = '1'
import numpy as np
from concurrent.futures import ProcessPoolExecutor
import recovery as rc
from recovery import data, usual, share, features, fit, sig, splits, SD, FIRST, FROM
d = data(); y = d['y']; n = len(y)
def run(A, lo=0, lam=1.):
    X, b0, tau = A; o = {}
    for s, sp in splits(n):
        p = {}
        for tr, te in sp:
            tr = [k for k in tr if k >= lo]; b = fit(X[tr], y[tr], b0, tau, lam)
            for i in te: p[i] = sig(X[i] @ b)
        o[s] = p
    return o
def add(A, v, tau=1.): return np.c_[A[0], v], np.r_[A[1], 0], np.r_[A[2], tau]
def phantom(form, W=30):
    """The window is always W nights; the ones before the export are unknown nights at one fitted level."""
    g = np.maximum(0, W - np.arange(n)) / W; X, b0, tau = features(d, form, 'win', W, 0); ref = dict(h=np.log(50), r=65., b=18.2); X = X.copy()
    for j, k in ((1, 'h'), (2, 'r'), (3, 'b')):
        x = d[k] - ref[k]; X[:, j] = [(x[i] - x[max(0, i - W):i].sum() / W) / SD[k] for i in range(n)]
    return add((X, b0, tau), g, 1.5)
def rolling(form):
    """Today's scaling: each signal over its own changing spread, as the app does."""
    X, b0, tau = features(d, form, 'win', 30); X = X.copy()
    for j, k, fl in ((1, 'h', .15), (2, 'r', 2.), (3, 'b', .3)):
        for i in range(n): p = d[k][max(0, i - 30):i]; X[i, j] = (d[k][i] - p.mean()) / max(fl, p.std(ddof=1)) if i > 2 else 0
    return X, np.array([.35, .27, -.27, -.27, .45] + [0] * (X.shape[1] - 5)), tau
miss = lambda p, m=lambda i: True: np.mean([abs(p[i] - y[i]) for i in p if m(i)])
def show(t, o): print(f'{t:44}' + ''.join(f'{miss(o[s]):8.2f}' for s in ('LOO', 'BLOCK', 'FWD')) + f'   early {miss(o["LOO"], lambda i: i < 16):.2f} late {miss(o["LOO"], lambda i: i >= 16):.2f} last ten, earlier only {miss(o["FWD"], lambda i: i >= n - 10):.2f}   lean late {np.mean([o["LOO"][i] - y[i] for i in range(16, n)]):+.1f}'); return o
def null(a):
    base, seed, lo = a; r = np.random.default_rng(seed); e = r.normal(size=n + 30)
    for i in range(1, n + 30): e[i] += .9 * e[i - 1]
    e = e[30:]; o = run(add(base, (e - e.mean()) / e.std()), lo); return [miss(o[s]) for s in ('LOO', 'BLOCK', 'FWD')]
if __name__ == '__main__':
    print('mornings', n, ' columns: LOO, BLOCK, FWD'); t = np.arange(n) / n - .5
    B = features(d, 'nocons', 'win', 30); base = show('fixed spread, no start', run(B, FIRST)); show('changing spread, as the app', run(rolling('nocons'), FIRST))
    show('straight line in time', run(add(B, t), FIRST)); show('fading 1/night', run(add(B, 1 / (1 + np.arange(n))), FIRST))
    for W in (14, 21, 30, 45): show(f'window always {W} nights, unknown ones one level', run(phantom('nocons', W)))
    for u in (('win', 30, 3), ('win', 30, 7), ('ew', 7, 7), ('ew', 15, 15)): show(f'start value {u}', run(features(d, 'nocons', *u)))
    print('with consistency as its own term'); C = (d['c'] - 50) / 15
    show('no start', run(features(d, 'nocons+cons', 'win', 30), FIRST)); S = features(d, 'nocons', 'win', 30, 7); got = show('start (win 30, 7)', run(features(d, 'nocons+cons', 'win', 30, 7))); show('always 30', run(phantom('nocons+cons')))
    for l in (1, 2, 3): show(f'  control: consistency of {l} nights later/earlier', run(add(S, np.roll(C, l), .3)))
    with ProcessPoolExecutor(4) as ex: N1 = np.array(list(ex.map(null, [(B, i, FIRST) for i in range(300)], chunksize=10))); N2 = np.array(list(ex.map(null, [(S, i, 0) for i in range(300)], chunksize=10)))
    a = run(features(d, 'nocons', 'win', 30, 7)); g1 = [miss(a[s]) for s in ('LOO', 'BLOCK', 'FWD')]; g2 = [miss(got[s]) for s in ('LOO', 'BLOCK', 'FWD')]
    print('made-up slow series do as well as the start value:', (N1 <= g1).mean(0).round(3), '| as consistency on top:', (N2 <= g2).mean(0).round(3))
    X, b0, tau = features(d, 'nocons+cons', 'win', 30, 7); print('weights now', fit(X, y, b0, tau, 1.).round(2), 'pulled toward', b0)
    # How much of the miss is rounding of WHOOP's own inputs and score?
    r = np.random.default_rng(0); b = fit(X, y, b0, tau, 1.); z = []
    for _ in range(300):
        e = {k: v.copy() for k, v in d.items()}; e['h'] = np.log(np.exp(d['h']) + r.uniform(-.5, .5, n)); e['r'] = d['r'] + r.uniform(-.5, .5, n); e['b'] = d['b'] + r.uniform(-.05, .05, n); e['s'] = d['s'] + r.uniform(-.5, .5, n); z.append(abs(np.round(sig(features(e, 'nocons+cons', 'win', 30, 7)[0] @ b)) - sig(X @ b))[FIRST:].mean())
    print('miss from rounding alone, if the formula were exact: %.2f points' % np.mean(z))
