"""Day strain and calories on days with missing hours, using what the band DID measure there: its running step counter.

Load in a hole = expected load of a recorded stretch of the same length with the same steps an hour (nearest neighbours on recorded stretches of OTHER days).
Chosen on pretend holes laid over well-recorded days; then scored on the real incomplete days. LAB=<workspace> python3 gapfill.py"""
import os; os.environ['OMP_NUM_THREADS'] = '1'
import numpy as np, json, plistlib
from load import sec, table, LAB
E = 978307200
def profile():
    p = plistlib.load(open(f'{LAB}/bk/settings.plist', 'rb')); f = 208 - .7 * (2026 - int(p['profile.birthYear'])); return dict(max=max(f, min(float(p['hr.highestSeen']), f + 8)))
def epochs(s, step=30):
    """Half minutes: start, mean heart rate, steps (clean counter), movement, flag asleep share."""
    t = s['t'].astype(np.int64); q = t // step; u, i = np.unique(q, return_index=True); n = np.diff(np.r_[i, len(t)]); add = lambda v: np.add.reduceat(np.nan_to_num(v).astype(float), i)
    h = s['hr'].astype(float); ok = h > 0; c = add(ok); hr = np.where(c > 0, add(h) / np.maximum(c, 1), np.nan)
    a = s['acc'].astype(float); k = add(~np.isnan(a)); ac = np.where(k > 0, add(a) / np.maximum(k, 1), np.nan)
    d = stepjumps(s); return dict(t=u * step, hr=hr, steps=add(d), acc=ac, sleep=add(s['mot'] == 2) / n, n=n)
def stepjumps(s):
    st = s['steps'].astype(float); t = s['t'].astype(float); j = np.where(st != 65535)[0]; v = st[j]; d = np.r_[0, np.diff(v)]; dt = np.r_[1, np.diff(t[j])]
    d = np.where(d < -60000, d + 65536, d); d = np.where(d < 0, v, d); d = np.minimum(d, 4 * np.maximum(dt, 60)); out = np.zeros(len(st)); out[j] = d; return out
def usualrest(nights, t):
    v = [r for k, r in nights if k < t][-30:]; return np.mean(v) if len(v) >= 3 else np.mean([r for _, r in nights][:5])
def load(h, rest, mx): x = (h - rest) / (mx - rest); return np.where(x >= .31, np.exp(4 * (np.clip(x, 0, 1) - .5)), 0) / 2
def strain(L):
    K = (np.exp((5.42 - 3.39) / 5.46) - 1) / .027; slope = 5.46 * .027 / (1 + .027 * K); return np.where(L >= K, np.minimum(21, 3.39 + 5.46 * np.log1p(.027 * L)), 5.42 * (np.maximum(L, 0) / K) ** (slope * K / 5.42))
def build():
    s = sec(); e = epochs(s); mx = profile()['max']
    N = sorted((n['outOfBed'] + E, n['restingHR']) for n in json.load(open(f'{LAB}/bk/band/nights.json')) if n.get('restingHR') and not n.get('source')); days = []
    C = table('physiological_cycles')
    for c in C:
        a, b = c['Cycle start time'], c['Cycle end time']
        if not (c['Day Strain'] == c['Day Strain'] and b == b) or a < e['t'][0]: continue
        g = np.arange(int(a // 30), int(b // 30)); i, j = np.searchsorted(e['t'] // 30, [g[0], g[-1] + 1]); k = e['t'][i:j] // 30 - g[0]
        r = usualrest(N, a + 4e4); L, S, H = (np.full(len(g), np.nan) for _ in range(3)); S[k] = e['steps'][i:j]; H[k] = e['hr'][i:j]; L[k] = np.nan_to_num(load(e['hr'][i:j], r, mx))
        A = np.full(len(g), np.nan); A[k] = e['sleep'][i:j]; A = np.nan_to_num(A)
        days.append(dict(L=L, S=S, H=H, A=A, w=c['Day Strain'], kcal=c['Energy burned (cal)'], miss=np.isnan(L).mean(), rest=r, hrs=(b - a) / 3600))
    return days
def holes(L, least=4):
    m = np.r_[False, np.isnan(L), False].astype(int); a, b = np.where(np.diff(m) == 1)[0], np.where(np.diff(m) == -1)[0]; return [(x, y) for x, y in zip(a, b) if y - x >= least]
def pool(days, skip, n):
    """Recorded stretches of n half-minutes from other days: steps an hour, load an hour, flag asleep."""
    out = []
    for d in days:
        if d is skip: continue
        ok = ~np.isnan(d['L']); cs = lambda v: np.r_[0, np.cumsum(np.nan_to_num(v))]; l, s, k, a = cs(d['L']), cs(d['S']), cs(ok), cs(d['A']); i = np.arange(0, len(ok) - n + 1, max(4, n // 4))
        full = (k[i + n] - k[i]) >= .97 * n; i = i[full]; out.append(np.c_[s[i + n] - s[i], l[i + n] - l[i], (a[i + n] - a[i]) / n])
    return np.concatenate(out) * np.array([120 / n, 120 / n, 1])
cache = {}
def fill(days, d, a, b, steps, mode, k=25):
    n = b - a; size = int(np.clip(n, 10, 480)); size = [20, 60, 120, 240, 480][np.argmin(abs(np.log(np.array([20, 60, 120, 240, 480]) / size)))]
    key = (id(d), size)
    if key not in cache: cache[key] = pool(days, d, size)
    P = cache[key]
    if mode == 'steps': r = P[np.argsort(abs(np.sqrt(P[:, 0]) - np.sqrt(steps * 120 / n)), kind='stable')[:max(k, 1)], 1]
    elif mode == 'typical': r = P[P[:, 2] < .5, 1]
    return r.mean() * n / 120
def score(days, d, L, S, mode, k=25):
    tot = np.nansum(L)
    if mode != 'none':
        for a, b in holes(L): tot += fill(days, d, a, b, S(a, b), mode, k)
    return float(strain(tot))
def main():
    days = build(); full = [d for d in days if d['miss'] <= .1 and d['hrs'] < 30]; part = [d for d in days if d['miss'] > .1 and d['hrs'] < 30]; print('full days', len(full), 'incomplete', len(part))
    # Steps counted in a real hole land on the first half minute after it.
    real = lambda d: (lambda a, b: np.nansum(d['S'][b:b + 2]) if b < len(d['S']) else 0)
    rep = lambda nm, e: print(f'{nm:46} miss {np.mean(np.abs(e)):.2f}  lean {np.mean(e):+.2f}  worst {max(map(abs, e)):.1f}')
    rng = np.random.default_rng(3); shapes = [np.isnan(d['L']) for d in part]; M = [('none', 0), ('typical', 0)] + [('steps', k) for k in (10, 25, 60, 150)]; out = {m: [] for m in M}
    for d in full:
        for g in shapes:
            for off in (0, 300, 700, 1300, 2000):
                h = np.roll(np.resize(g, len(d['L'])), off); L = np.where(h, np.nan, d['L']); S = np.nan_to_num(d['S']); truth = float(strain(np.nansum(d['L'])))
                for m in M: out[m].append(score(days, d, L, lambda a, b: S[a:b].sum(), *m) - truth)
    print('pretend holes, against the same day whole'); [rep(str(m), v) for m, v in out.items()]
    print('real incomplete days, against WHOOP'); [rep(str(m), [score(days, d, d['L'], real(d), *m) - d['w'] for d in part]) for m in M]
    print('full days with their small holes, against WHOOP'); [rep(str(m), [score(days, d, d['L'], real(d), *m) - d['w'] for d in full]) for m in M]
    for d in part: print('   hours missing %.1f, steps in holes %d, WHOOP %.1f, as is %.1f, typical %.1f, steps %.1f' % (d['miss'] * d['hrs'], sum(real(d)(a, b) for a, b in holes(d['L'])), d['w'], *(score(days, d, d['L'], real(d), *m) for m in (('none', 0), ('typical', 0), ('steps', 25)))))
if __name__ == '__main__': main()
