"""Is the free-form correction to the sleep score real? Earlier-only, range of the gain, shuffled copies. LAB=<workspace> python3 sleepscore_check.py"""
import numpy as np
from load import table
n = [c for c in table('physiological_cycles') if c['Sleep consistency %'] == c['Sleep consistency %']]; r, c, f, s = np.array([[min(1, x['Asleep duration (min)'] / x['Sleep need (min)']), x['Sleep consistency %'], x['Sleep efficiency %'], x['Sleep performance %']] for x in n]).T; m = len(s)
now = 71 / (1 + np.exp(-8.35 * (r - .449))) + .19 * c + .37 * f - 33.8; X = np.c_[r / .15, c / 18, f / 3]; K = np.exp(-.5 * ((X[:, None] - X[None]) ** 2).sum(2)); g = np.random.default_rng(4)
def pred(e, tr, i): return K[i, tr] @ np.linalg.solve(K[np.ix_(tr, tr)] + np.eye(len(tr)), e[tr])
def loo(e): return np.array([pred(e, np.delete(np.arange(m), i), i) for i in range(m)])
e = s - now; L = loo(e); a = abs(e); b = abs(e - L); d = a - b; q = [g.choice(d, m).mean() for _ in range(5000)]; print('left out %.2f -> %.2f, gain %+.2f (95 %% %+.2f to %+.2f)' % (a.mean(), b.mean(), d.mean(), *np.percentile(q, [2.5, 97.5])))
lv = np.array([np.median(np.delete(e, i)) for i in range(m)]); print('only a level correction: %.2f' % abs(e - lv).mean()); fw = [(a[i], abs(e[i] - pred(e, np.arange(i), i))) for i in range(12, m)]; print('earlier only %.2f -> %.2f' % tuple(np.mean(fw, 0)))
z = [abs(v - loo(v)).mean() for v in (g.permutation(e) for _ in range(500))]; print('shuffled copies do as well: %.3f' % np.mean(np.array(z) <= b.mean())); i = a.argmax(); print('largest miss: share %.2f consistency %.0f; without it %.2f -> %.2f' % (r[i], c[i], np.delete(a, i).mean(), np.delete(b, i).mean()))
for lo, hi in ((0, .6), (.6, .8), (.8, .95), (.95, 1.01)): k = (r >= lo) & (r < hi); print('  share %.2f-%.2f: %d nights, lean of today %+.1f' % (lo, hi, k.sum(), -e[k].mean()))
