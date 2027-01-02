"""Need, debt, consistency and sleep score checked on WHOOP's own numbers, then other kinds of model for the sleep score. LAB=<workspace> python3 sleepparts.py"""
import numpy as np, itertools
from load import table
from scipy.optimize import least_squares
C = [c for c in table('physiological_cycles')]; N = [c for c in C if c['Asleep duration (min)'] == c['Asleep duration (min)']]; Z = table('sleeps'); naps = [z for z in Z if z['Nap'] == 'true']; g = lambda c, k: c[k]
base, debt = [], []
for p, c in zip(N, N[1:]):
    sl = [z['Asleep duration (min)'] for z in naps if p['Wake onset'] <= z['Sleep onset'] < c['Sleep onset']]; st = 12.4 * (p['Day Strain'] / 10) ** 2.68; base.append(c['Sleep need (min)'] - c['Sleep debt (min)'] - st + sum(sl)); short = max(0, p['Sleep need (min)'] - p['Asleep duration (min)']); share = p['Asleep duration (min)'] / p['Sleep need (min)']; debt.append(min(127, (.5 if share < .57 else 9 / 14) * short) - c['Sleep debt (min)'])
b = np.array(base); print('need: the base left over, middle %.0f, first 10 nights %.0f, last 12 %.0f; spread of the last 12 %.1f, largest step away %.0f' % (np.median(b), np.median(b[:10]), np.median(b[-12:]), b[-12:].std(), abs(b - np.median(b)).max())); w = [abs(np.median(b[max(0, i - 5):i]) - b[i]) for i in range(5, len(b))]; print('   need from the last 5 nights\' base: miss %.1f, last 12 %.1f' % (np.mean(w), np.mean(w[-12:]))); print('debt: miss %.1f, worst %.0f' % (abs(np.array(debt)).mean(), abs(np.array(debt)).max()))
# consistency, minute by minute
t0 = Z[0]['Sleep onset'] // 60 - 3000; M = np.zeros(int(Z[-1]['Wake onset'] // 60 - t0 + 3000), bool)
for z in Z: M[int(z['Sleep onset'] // 60 - t0):int(z['Wake onset'] // 60 - t0)] = True
def sri(c, days, fade, pw):
    e = int(c['Wake onset'] // 60 - t0); v, ws = 0, 0
    for k in range(1, days + 1):
        if (e - 1440 * (k + 1)) < Z[0]['Sleep onset'] // 60 - t0 - 700: break
        v += fade ** (k - 1) * np.mean(M[e - 1440:e] == M[e - 1440 * (k + 1):e - 1440 * k]); ws += fade ** (k - 1)
    return 100 * (v / ws) ** pw if ws else np.nan
n = [c for c in N if c['Sleep consistency %'] == c['Sleep consistency %']]; y = np.array([c['Sleep consistency %'] for c in n]); G = list(itertools.product((3, 4, 5, 6), (.5, .6, .7, .8, 1), (2, 2.5, 3, 3.5, 4))); E = np.array([[sri(c, *q) for c in n] for q in G]) - y; i0 = G.index((4, .7, 3)); print('consistency: today %.2f, best of %d %.2f %s, chosen without the night %.2f' % (abs(E[i0]).mean(), len(G), abs(E).mean(1).min(), G[abs(E).mean(1).argmin()], np.mean([abs(E[abs(np.delete(E, i, 1)).mean(1).argmin(), i]) for i in range(len(n))])))
# sleep score on WHOOP's own inputs
P = np.array([[min(1, c['Asleep duration (min)'] / c['Sleep need (min)']), c['Sleep consistency %'], c['Sleep efficiency %'], c['Sleep performance %']] for c in n]); r, c_, f, s = P.T; m = len(s); now = 71 / (1 + np.exp(-8.35 * (r - .449))) + .19 * c_ + .37 * f - 33.8; print('sleep score: nights', m, 'today %.2f (lean %+.2f, worst %.1f)' % (abs(np.round(now) - s).mean(), (now - s).mean(), abs(now - s).max()))
p0 = np.array([71, 8.35, .449, .19, .37, -33.8]); sd = np.array([8, 1.5, .05, .04, .1, 5]); F = lambda p, k: p[0] / (1 + np.exp(-p[1] * (r[k] - p[2]))) + p[3] * c_[k] + p[4] * f[k] + p[5]
def one(mode):
    o = []
    for i in range(m):
        k = np.arange(m) != i
        if mode == 'refit': q = p0 + sd * least_squares(lambda u: np.r_[F(p0 + sd * u, k) - s[k], u * 1.5], np.zeros(6), loss='soft_l1').x; o.append(F(q, i))
        if mode == 'left-over model':  # smooth free-form correction on top (Gaussian process)
            X = np.c_[r / .15, c_ / 18, f / 3]; K = lambda a, b: np.exp(-.5 * ((a[:, None] - b[None]) ** 2).sum(2)); o.append(now[i] + (K(X[[i]], X[k]) @ np.linalg.solve(K(X[k], X[k]) + 1. * np.eye(m - 1), (s - now)[k]))[0])
        if mode == 'product': B = lambda u, j: 100 * (r[j] ** u[0]) * (c_[j] / 100) ** u[1] * (f[j] / 100) ** u[2] * u[3]; u = least_squares(lambda u: B(u, k) - s[k], [1, .2, .3, 1], loss='soft_l1').x; o.append(B(u, i))
        if mode == 'straight pieces': A = np.c_[np.ones(m), r, np.maximum(r - .6, 0), np.maximum(r - .85, 0), c_, f]; A = np.c_[A[:, :1], (A[:, 1:] - A[:, 1:].mean(0)) / A[:, 1:].std(0)]; o.append(A[i] @ np.linalg.solve(A[k].T @ A[k] + np.diag([0] + [.3] * 5), A[k].T @ s[k]))
    return np.array(o)
for q in ('refit', 'left-over model', 'product', 'straight pieces'): v = one(q); print(f'   {q}: left out {abs(v - s).mean():.2f}, worst {abs(v - s).max():.1f}')
