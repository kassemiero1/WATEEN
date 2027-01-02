"""Independent reader for the lab: band records -> one row per second, and the WHOOP export -> tables. Written from the byte layout, not from the app's code.

  python3 load.py            reads $LAB/bk and $LAB/wh (made by parity/workspace.sh), writes $LAB/lab/sec.npz and beats.npz
Everything it writes is health data: keep $LAB outside the repository."""
import os, glob, csv, json, struct, datetime as D, numpy as np
from concurrent.futures import ProcessPoolExecutor
LAB = os.environ['LAB']; OUT = f'{LAB}/lab'; TZ = int(os.environ.get('ZONE_SECONDS', 10800))

def one(path):
    b = np.fromfile(path, np.uint8); raw = b.tobytes(); N = len(raw); off = []; i = 0
    while i < N:
        n = raw[i]
        if n < 16 or i + 1 + n > N: break
        off.append(i + 1); i += 1 + n
    left = N - i
    off = np.array(off); ln = b[off - 1].astype(int); k = b[off + 5].astype(int); good = 6 + 2 * k + 10 <= ln; off, ln, k = off[good], ln[good], k[good]
    u16 = lambda p: b[p].astype(np.uint32) | b[p + 1].astype(np.uint32) << 8
    t = u16(off) | u16(off + 2) << 16; o = off + 6 + 2 * k
    acc = np.ascontiguousarray(np.stack([b[o + 6 + j] for j in range(4)], 1)).view('<f4').ravel()
    temp = u16(o + 3).astype(np.uint16).view(np.int16).astype(np.float32); temp[temp == -32768] = np.nan
    ox = np.where(ln > 6 + 2 * k + 10, b[np.minimum(o + 10, N - 1)], 0)
    rr = np.zeros((len(off), 8), np.uint16)
    for j in range(8): m = k > j; rr[m, j] = u16(off[m] + 6 + 2 * j)
    return dict(t=t, hr=b[off + 4], steps=u16(o).astype(np.int32), act=b[o + 2], temp=temp / 100, mot=b[o + 5], acc=acc, ox=ox.astype(np.uint8), rr=rr), left, int((~good).sum())

def build():
    os.makedirs(OUT, exist_ok=True); f = sorted(glob.glob(f'{LAB}/bk/band/records-*.bin'))
    with ProcessPoolExecutor(4) as p: got = list(p.map(one, f))
    a = {k: np.concatenate([g[0][k] for g in got]) for k in got[0][0]}
    hist = a['mot'] != 255; order = np.lexsort((np.arange(len(hist)), hist, a['t'])); t = a['t'][order]; last = np.r_[t[1:] != t[:-1], True]; keep = order[last]
    print('rows', len(t), 'seconds', len(keep), 'bytes unread', sum(g[1] for g in got), 'bad rows', sum(g[2] for g in got), 'time goes back', int((np.diff(a['t'].astype(np.int64)) < 0).sum()))
    a = {k: v[keep] for k, v in a.items()}; rr = a.pop('rr'); np.savez(f'{OUT}/sec.npz', **a)
    i, j = np.nonzero(rr); np.savez(f'{OUT}/beats.npz', t=a['t'][i], rr=rr[i, j])

def sec(): return dict(np.load(f'{OUT}/sec.npz'))
def beats(): return dict(np.load(f'{OUT}/beats.npz'))
def table(name):
    r = []
    for x in csv.DictReader(open(f'{LAB}/wh/{name}.csv')):
        y = {}
        for k, v in x.items():
            if v in ('', None): y[k] = np.nan
            elif len(v) == 19 and v[4] == '-': y[k] = D.datetime.fromisoformat(v + '+00:00').timestamp() - TZ
            else:
                try: y[k] = float(v)
                except ValueError: y[k] = v
        r.append(y)
    return sorted(r, key=lambda y: (y['Cycle start time'], y.get('Sleep onset', 0) if y.get('Sleep onset', 0) == y.get('Sleep onset', 0) else 0))
if __name__ == '__main__':
    build()
    s = sec(); k = np.load(f'{LAB}/trial/raw.npy', mmap_mode='r'); print('the app\'s own table', k.shape, k.dtype); print(k[:2])
    print({n: round(float(np.mean(v)), 4) for n, v in dict(hr=s['hr'] > 0, temp=~np.isnan(s['temp']), acc=~np.isnan(s['acc']), ox=s['ox'] > 0).items()}, 'motion', np.unique(s['mot'], return_counts=True), 'act', np.unique(s['act'], return_counts=True))
