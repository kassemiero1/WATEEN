"""The gap rule as one short curve that could go in the app: load an hour = c * (steps an hour)^p, active calories the same way. Fitted on other days' recorded hours. With a range.
LAB=<workspace> python3 gapcurve.py"""
import numpy as np
from gapfill import build, holes, pool, strain, score
days = build(); full = [d for d in days if d['miss'] <= .1 and d['hrs'] < 30]; part = [d for d in days if d['miss'] > .1 and d['hrs'] < 30]; rng = np.random.default_rng(5)
for d in days:  # active calories up to one scale per person (fitted below)
    d['x'] = np.nan_to_num((d['H'] - d['rest']) / 1.); 
from gapfill import profile; mx = profile()['max']
for d in days: x = np.clip((d['H'] - d['rest']) / (mx - d['rest']), 0, 1); d['C'] = np.where(np.isnan(d['L']), np.nan, np.nan_to_num(x ** 2.5 * np.clip((x - .3) / .1, 0, 1)) / 2)
def curve(src, skip, key='L'):
    save = [d['L'] for d in src]
    for d in src: d['L'] = d[key]
    P = pool(src, skip, 120)
    for d, v in zip(src, save): d['L'] = v
    s, l = P[:, 0], P[:, 1]; best = None
    for p in np.arange(.3, 1.51, .1): u = np.maximum(s, 0) ** p; A = np.c_[np.ones(len(u)), u]; c = np.maximum(np.linalg.lstsq(A, l, rcond=None)[0], 0); e = np.sum((A @ c - l) ** 2); best = min(best or (9e99,), (e, p, *c))
    return best[1:]
f = lambda q, steps, hours: hours * (q[1] + q[2] * (steps / hours) ** q[0]); cached = {}
def est(d, L, S, src, key='L'):
    k = (id(d), id(src), key)
    if k not in cached: cached[k] = curve(src, d, key)
    return np.nansum(L) + sum(f(cached[k], S(a, b), (b - a) / 120) for a, b in holes(L))
real = lambda d: (lambda a, b: np.nansum(d['S'][b:b + 2]) if b < len(d['S']) else 0)
print('curve from full days, load: power %.2f, still %.3f an hour, rise %.4f' % curve(full, None)); print('   calories: power %.2f, still %.4f, rise %.5f' % curve(full, None, 'C')); e0, e1, H = [], [], []
for d in full:
    for g in [np.isnan(p['L']) for p in part]:
        for off in (0, 300, 700, 1300, 2000): h = np.roll(np.resize(g, len(d['L'])), off); L = np.where(h, np.nan, d['L']); S = np.nan_to_num(d['S']); t = strain(np.nansum(d['L'])); e0.append(strain(np.nansum(L)) - t); e1.append(strain(est(d, L, lambda a, b: S[a:b].sum(), full)) - t); H.append(np.isnan(L).sum() / 120)
e0, e1, H = map(np.array, (e0, e1, H)); print('pretend holes: as is %.2f, curve %.2f (lean %+.2f)' % (abs(e0).mean(), abs(e1).mean(), e1.mean())); [print('   %d-%d hours missing: as is %.2f, curve %.2f, 9 in 10 within %.1f' % (a, b, abs(e0[m]).mean(), abs(e1[m]).mean(), np.percentile(abs(e1[m]), 90))) for a, b in ((2, 5), (5, 8), (8, 12), (12, 20)) if (m := (H >= a) & (H < b)).any()]
def paired(t, D):
    a = np.array([strain(np.nansum(d['L'])) - d['w'] for d in D]); b = np.array([strain(est(d, d['L'], real(d), full)) - d['w'] for d in D]); g = abs(a) - abs(b); q = [rng.choice(g, len(g)).mean() for _ in range(5000)]; print(f'{t}: {len(D)} days, as is {abs(a).mean():.2f} (lean {a.mean():+.2f}, worst {abs(a).max():.1f}), curve {abs(b).mean():.2f} (lean {b.mean():+.2f}, worst {abs(b).max():.1f}); gain {g.mean():+.2f} (95 % {np.percentile(q, 2.5):+.2f} to {np.percentile(q, 97.5):+.2f}); better on {(g > .05).sum()}, worse on {(g < -.05).sum()}')
paired('real incomplete days', part); paired('  without the one with most missing', sorted(part, key=lambda d: d['miss'])[:-1]); paired('full days, small holes', full)
# calories: rest an hour and the scale from full days, then the holes
A = np.array([[d['hrs'], np.nansum(d['C'])] for d in full]); k = np.array([d['kcal'] for d in full]); r, s = np.linalg.lstsq(A, k, rcond=None)[0]; a = np.array([r * d['hrs'] + s * np.nansum(d['C']) - d['kcal'] for d in part]); b = np.array([r * d['hrs'] + s * est(d, d['C'], real(d), full, 'C') - d['kcal'] for d in part]); print('calories, incomplete days: as is %.0f (lean %+.0f, worst %.0f), curve %.0f (lean %+.0f, worst %.0f)' % (abs(a).mean(), a.mean(), abs(a).max(), abs(b).mean(), b.mean(), abs(b).max()))
# control: the same rule with the steps of holes shuffled between holes
allh = [(d, a, b, real(d)(a, b) / (b - a)) for d in part for a, b in holes(d['L'])]; rate = np.array([h[3] for h in allh]); z = []
for _ in range(300):
    q = rng.permutation(rate); T = {id(d): np.nansum(d['L']) for d in part}
    for (d, a, b, _r), v in zip(allh, q): T[id(d)] += f(cached[id(d), id(full), 'L'], v * (b - a), (b - a) / 120)
    z.append(np.mean([abs(strain(T[id(d)]) - d['w']) for d in part]))
print('control, steps shuffled between holes: %.2f, best 5 %% %.2f' % (np.mean(z), np.percentile(z, 5)))
