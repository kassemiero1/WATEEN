"""Average heart rate (why 29/30?), and HRV with resting rate under one shared weighting, as WHOOP's help page describes (more weight to deep sleep and later sleep). LAB=<workspace> python3 heart.py"""
import numpy as np, warnings; warnings.filterwarnings('ignore')
from load import sec, beats, table
from scipy.ndimage import minimum_filter1d, uniform_filter1d as uf
s = sec(); t = s['t'].astype(float); h = s['hr'].astype(float); h[h == 0] = np.nan; B = beats()
W = []
for c in table('physiological_cycles'):
    a, b = c['Cycle start time'], c['Cycle end time']
    if b == b and c['Average HR (bpm)'] == c['Average HR (bpm)']: i, j = np.searchsorted(t, [a, b]); W += [('day', i, j, c['Average HR (bpm)'])] if (j - i) / (b - a) >= .9 else []
for w in table('workouts'):
    a, b = w['Workout start time'], w['Workout end time']; i, j = np.searchsorted(t, [a, b + 1]); W += [('act', i, j, w['Average HR (bpm)'])] if (j - i) / (b - a) >= .9 else []
kind = np.array([w[0] for w in W]); T = np.array([w[3] for w in W]); D, A = kind == 'day', kind == 'act'; f = np.nan_to_num(h, nan=np.nanmedian(h)); m = np.array([np.nanmean(h[i:j]) for _, i, j, _ in W])
def rep(n, v): e = v - T; print(f'{n:44} days {abs(e[D]).mean():.2f} ({e[D].mean():+.2f})  activities {abs(e[A]).mean():.2f} ({e[A].mean():+.2f})')
print('average heart rate; days', D.sum(), 'activities', A.sum()); rep('plain mean', m); rep('x 29/30 (today)', m * 29 / 30)
for w in (3, 5, 9, 15, 25, 41, 61): g = minimum_filter1d(f, w); rep(f'mean of the lowest within {w} s', np.array([g[i:j].mean() for _, i, j, _ in W]))
for w in (30, 60, 300):
    lo = lambda x, q: np.nanmean([np.nanpercentile(x[k:k + w], q) for k in range(0, len(x), w)])
    for q in (10, 20, 30): rep(f'mean of each {w} s, its {q}th percentile', np.array([lo(h[i:j], q) for _, i, j, _ in W]))
rep('one second in 30 counted as nothing', np.array([np.nansum(np.where(np.arange(j - i) % 30 == 0, 0, h[i:j])) / (j - i) for _, i, j, _ in W]))
for p in (-2, -3, -4): rep(f'power mean {p}', np.array([np.nanmean(h[i:j] ** p) ** (1 / p) for _, i, j, _ in W]))
ratio = T / m; print('WHOOP / plain mean: days %.4f sd %.4f, activities %.4f sd %.4f' % (ratio[D].mean(), ratio[D].std(), ratio[A].mean(), ratio[A].std())); q = m - T; print('gap against mean %.2f, spread %.2f, minutes %.2f (activities)' % tuple(np.corrcoef(q[A], v[A])[0, 1] for v in (m, np.array([np.nanstd(h[i:j]) for _, i, j, _ in W]), np.array([j - i for _, i, j, _ in W]))))
# --- HRV and resting rate
ok = (B['rr'] > 300) & (B['rr'] < 2000); bt, br = B['t'][ok].astype(float), B['rr'][ok].astype(float); N = []
for c in table('physiological_cycles'):
    a, b = c['Sleep onset'], c['Wake onset']
    if not a == a: continue
    i, j = np.searchsorted(t, [a, b])
    if (j - i) / (b - a) < .9: continue
    hh, ac = h[i:j], s['acc'][i:j]; L, H, S, P = [], [], [], []
    for g in np.arange(a, b - 299, 150):
        u, v = np.searchsorted(bt, [g, g + 300]); x = br[u:v]; p, q = np.searchsorted(t, [g, g + 300])
        if len(x) < 60 or q - p < 200: continue
        r = np.diff(x); k = np.abs(r) < .2 * x[:-1]
        if np.nanmean(s['acc'][p:q]) > .03: continue
        L.append(np.log(np.sqrt(np.mean(r[k] ** 2)))); H.append(np.nanmean(h[p:q])); S.append(np.nanstd(np.nanmean(h[p:p + (q - p) // 30 * 30].reshape(-1, 30), 1))); P.append((g - a) / (b - a))
    N.append((np.array(L), np.array(H), np.array(S), np.array(P), c['Heart rate variability (ms)'], c['Resting heart rate (bpm)']))
def est(al, be, x): L, H, S, P = x[:4]; w = np.exp(al * (S < 1.25) + be * P); w /= w.sum(); return np.exp(w @ L), w @ H
Y = np.array([x[4:] for x in N]); G = [(a, b) for a in (0, .5, 1, 2, 4) for b in (-1, 0, 1, 2, 4)]; E = {g: np.array([est(*g, x) for x in N]) - Y for g in G}
def both(e): return abs(e[:, 0]).mean() / 1.3 + abs(e[:, 1] - np.median(e[:, 1])).mean() / .5
print('\nnights', len(N)); [print(f'weight on steady {g[0]}, on late {g[1]}: HRV {abs(E[g][:, 0]).mean():.2f} ({E[g][:, 0].mean():+.2f})  resting {abs(E[g][:, 1]).mean():.2f} ({E[g][:, 1].mean():+.2f})') for g in sorted(G, key=lambda g: both(E[g]))[:6] + [(0, 0)]]
z = np.array([E[min(G, key=lambda g: both(np.delete(E[g], i, 0)))][i] for i in range(len(N))]); print('chosen without the night: HRV %.2f resting %.2f' % tuple(abs(z).mean(0)))
