"""Sleep stages learned from nightly TOTALS only (WHOOP exports no timeline): each half-minute gets a chance of light, deep and REM, and the chances must add up to WHOOP's minutes.
Inside WHOOP's own sleep times, so edge errors don't mix in. Against today's two lines. LAB=<workspace> python3 stages.py"""
import os; os.environ['OMP_NUM_THREADS'] = '1'
import numpy as np, warnings; warnings.filterwarnings('ignore')
from concurrent.futures import ProcessPoolExecutor
from scipy.optimize import minimize
from scipy.ndimage import uniform_filter1d as uf
from load import sec, beats, table, LAB
def sm(v, k):
    ok = ~np.isnan(v); return uf(np.where(ok, v, 0.), k, mode='nearest') / np.maximum(uf(ok.astype(float), k, mode='nearest'), 1e-9)
def breathing(t, rr, g):
    """Per half-minute: breaths a minute and how regular they are, from the beat gaps of 2 minutes around it (peak of the spectrum and its share)."""
    f = np.arange(.15, .5, .01); R, Q = np.full(len(g), np.nan), np.full(len(g), np.nan)
    for i, c in enumerate(g):
        a, b = np.searchsorted(t, [c - 45, c + 75]); x = rr[a:b]
        if len(x) < 60: continue
        s = np.cumsum(x) / 1000; x = x - uf(x, 9); w = np.hanning(len(x)); P = abs(np.exp(-2j * np.pi * np.outer(f, s)) @ (x * w)) ** 2; k = P.argmax(); R[i] = f[k] * 60; Q[i] = P[max(0, k - 2):k + 3].sum() / P.sum()
    return R, Q
def build():
    p = f'{LAB}/lab/stages.npy'
    if os.path.exists(p): return np.load(p, allow_pickle=True)
    s, B = sec(), beats(); t = s['t'].astype(float); hr = s['hr'].astype(float); hr[hr == 0] = np.nan; out = []
    good = (B['rr'] > 300) & (B['rr'] < 2000); bt, br = B['t'][good].astype(float), B['rr'][good].astype(float)
    for r in table('sleeps'):
        a, b = r['Sleep onset'], r['Wake onset']; g = np.arange(a, b - 29, 30); n = len(g); i, j = np.searchsorted(t, [a, a + n * 30]); q = ((t[i:j] - a) // 30).astype(int); c = np.bincount(q, minlength=n)
        if (c > 15).mean() < .9: continue
        m = lambda v: np.array([np.nan if k == 0 else 0 for k in c]) + np.bincount(q, np.nan_to_num(v[i:j].astype(float)), n) / np.maximum(c, 1)
        h, mv, tmp = m(hr), m(s['acc']), m(s['temp']); u, v = np.searchsorted(bt, [a, a + n * 30]); x, xt = br[u:v], bt[u:v]; k = np.abs(np.diff(x, prepend=x[0])) < .2 * np.r_[x[0], x[:-1]]
        dd = np.diff(x, prepend=x[0]) ** 2 * k; qb = ((xt - a) // 30).astype(int); cb = np.bincount(qb, k, n); ln = .5 * np.log(np.maximum(1, np.bincount(qb, dd, n) / np.maximum(cb, 1))); ln[cb < 8] = np.nan
        R, Q = breathing(xt, x, g); md = np.nanmedian(h); sd = np.array([np.nanstd(h[max(0, e - 7):e + 8]) for e in range(n)]); bsd = np.array([np.nanstd(R[max(0, e - 7):e + 8]) for e in range(n)])
        aw = (mv > .03) & (h > md + 2); mi = np.arange(n) / 2
        F = np.c_[np.log(sd + .3), (sm(h, 11) - md) / 4, sm(ln, 11) - np.nanmedian(ln), np.log(sm(mv, 11) + .003), np.log(np.nan_to_num(bsd, nan=2) + .3), np.nan_to_num(sm(Q, 11) - np.nanmean(Q)) * 5, np.minimum(mi, 240) / 120, np.exp(-mi / 45), np.sin(2 * np.pi * mi / 95), np.cos(2 * np.pi * mi / 95)]
        ok = ~aw; out.append(dict(F=np.nan_to_num(F[ok]).astype(float), steady=(sd[ok] < 1.25).sum() / 2, asleep=ok.sum() / 2, w=np.array([r['Light sleep duration (min)'], r['Deep (SWS) duration (min)'], r['REM duration (min)']]), A=r['Asleep duration (min)'], nap=r['Nap'] == 'true', t=a))
    out = np.array(out, dtype=object); np.save(p, out, allow_pickle=True); return out
def softmax(Z): Z = Z - Z.max(1, keepdims=True); E = np.exp(Z); return E / E.sum(1, keepdims=True)
def train(D, cols, lam, mu, s):
    X = np.concatenate([x['F'][:, cols] for x in D]); X = np.c_[np.ones(len(X)), (X - mu) / s]; cut = np.cumsum([0] + [len(x['F']) for x in D])[:-1]; W = np.array([x['w'] for x in D]); p = X.shape[1]
    sc = np.array([x['A'] / (len(x['F']) / 2) for x in D]); wt = 1 / 12.
    def f(b):
        Z = np.c_[np.zeros(len(X)), X @ b.reshape(p, 2)]; P = softmax(Z); S = np.add.reduceat(P, cut) / 2 * sc[:, None]; e = (S - W) * wt; G = np.repeat(e * wt * sc[:, None] / 2, np.diff(np.r_[cut, len(X)]), axis=0)
        g = P * (G - (P * G).sum(1, keepdims=True)); r = lam * np.r_[np.zeros(2), np.ones(2 * p - 2)]
        return (e ** 2).sum() / 2 + (r * b * b).sum() / 2, (X.T @ g[:, 1:]).ravel() + r * b
    return minimize(f, np.zeros(2 * p), jac=True, method='L-BFGS-B', options=dict(maxiter=150)).x.reshape(p, 2)
SETS = {'heart only': [0, 1], 'heart, beats, movement': [0, 1, 2, 3], '+ breathing': [0, 1, 2, 3, 4, 5], '+ time of night': [0, 1, 2, 3, 4, 5, 6, 7], '+ 95 min rhythm': list(range(10)), 'heart + time': [0, 1, 6, 7]}
def job(a):
    nm, lam, mode, i = a; D = build(); tr = [k for k in range(len(D)) if (k != i if mode == 'LOO' else k < i)]; c = SETS[nm]; T = [D[k] for k in tr]; X = np.concatenate([x['F'][:, c] for x in T]); mu, s = X.mean(0), X.std(0) + 1e-9
    b = train(T, c, lam, mu, s); x = D[i]; P = softmax(np.c_[np.zeros(len(x['F'])), np.c_[np.ones(len(x['F'])), (x['F'][:, c] - mu) / s] @ b]); return P.sum(0) / 2 * x['A'] / x['asleep']
if __name__ == '__main__':
    D = build(); n = len(D); W = np.array([x['w'] for x in D]); nap = np.array([x['nap'] for x in D]); A = np.array([x['A'] for x in D]); st = np.array([x['steady'] for x in D]); FR = 16; print('sleeps', n, 'nights', (~nap).sum())
    def rep(t, P, k=0): e = np.abs(P - W[k:]); z = ~nap[k:]; print(f'{t:42}' + ' light %5.1f deep %5.1f REM %5.1f' % tuple(e.mean(0)) + '  | nights %5.1f %5.1f %5.1f  worst REM %3.0f' % (*e[z].mean(0), e[z, 2].max()))
    de = 31.5 + .673 * st; re = np.maximum(0, -28 + .319 * A); pub = np.c_[A - de - re, de, re]; rep('today\'s lines (made on these sleeps)', pub); rep('  same, later sleeps only', pub[FR:], FR)
    def lines(mode):
        o = []
        for i in range(0 if mode == 'LOO' else FR, n):
            k = np.array([j for j in range(n) if (j != i if mode == 'LOO' else j < i)]); a = np.polyval(np.polyfit(st[k], W[k, 1], 1), st[i]); b = max(0, np.polyval(np.polyfit(A[k], W[k, 2], 1), A[i])); o.append([A[i] - a - b, a, b])
        return np.array(o)
    LL, LF = lines('LOO'), lines('FWD'); rep('lines refitted, LOO', LL); rep('lines refitted, FWD', LF, FR)
    J = [(nm, l, m, i) for nm in SETS for l in (.3, 3.) for m in ('LOO', 'FWD') for i in range(0 if m == 'LOO' else FR, n)]
    with ProcessPoolExecutor(4) as ex: Z = dict(zip(J, ex.map(job, J, chunksize=4)))
    for nm in SETS:
        for l in (.3, 3.):
            a = np.array([Z[nm, l, 'LOO', i] for i in range(n)]); b = np.array([Z[nm, l, 'FWD', i] for i in range(FR, n)]); rep(f'{nm}, pull {l}, LOO', a); rep('  FWD', b, FR); rep('  half with the lines, LOO', (a + LL) / 2)
