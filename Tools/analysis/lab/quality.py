"""What is in the records: holes, and what the running step counter says about them. Averages only."""
import numpy as np
from load import sec, table
s = sec(); t = s['t'].astype(float); g = np.diff(t); span = t[-1] - t[0]
print('span h %.1f, seconds held %.3f' % (span / 3600, len(t) / span)); big = np.where(g > 600)[0]
st = s['steps'].astype(float); ok = st != 65535; i = np.where(ok)[0]; d = np.diff(st[i]); dt = np.diff(t[i])
print('holes over 10 min', len(big), 'hours %.1f' % (g[big].sum() / 3600))
k = np.where(dt > 600)[0]; w = np.where(d[k] < 0, d[k] + 65536, d[k])
print('counter falls', int((d < 0).sum()), 'of which in holes', int((d[k] < 0).sum())); rate = w / (dt[k] / 3600)
print('steps an hour inside holes: quartiles', np.percentile(rate, [0, 25, 50, 75, 100]).round(0), '| outside', round(d[(dt < 10) & (d > 0)].sum() / (dt[dt < 10].sum() / 3600)))
print('counter total in holes', int(w.sum()), 'largest', np.sort(w)[-5:].astype(int))
hr = s['hr'].astype(float); hr[hr == 0] = np.nan
for lo, hi in ((0, 200), (200, 600), (600, 1500), (1500, 9e9)):  # does steps an hour tell heart rate an hour?
    H = ((t + 10800) // 3600).astype(int); u = np.unique(H); pass
H = (t // 3600).astype(int); u, a, n = np.unique(H, return_index=True, return_counts=True); rows = []
for x, p, q in zip(u, a, n):
    if q < 3400: continue
    c = st[p:p + q]; c = c[c != 65535]
    if len(c) < 3000 or c[-1] < c[0]: continue
    h = hr[p:p + q]; rows.append((c[-1] - c[0], np.nanmean(h), np.nanpercentile(h, 90), np.mean(s['mot'][p:p + q] == 2)))
r = np.array(rows); print('full hours', len(r), '| correlation of steps an hour with average rate %.2f, with the 90th percentile %.2f' % (np.corrcoef(np.log1p(r[:, 0]), r[:, 1])[0, 1], np.corrcoef(np.log1p(r[:, 0]), r[:, 2])[0, 1]))
