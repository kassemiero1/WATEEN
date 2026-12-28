"""How Wateen came back after each stretch that never reached it. Needs DATA and ZONE_SECONDS, a backup with its connection logs, and raw.npy.
iOS writes "restored by iOS" just before "bluetooth state 5" when it restarts the app itself; an ordinary opening has only the second."""
import os, re, collections, numpy as np, datetime as D
S = os.environ['DATA'] + '/'; Z = int(os.environ['ZONE_SECONDS']); L = []
for f in ('connection-log-old.txt', 'connection-log.txt'):
    for l in open(S + 'bk/band/' + f, errors='replace'):
        m = re.match(r'(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d) \S+ (.*)', l)
        if m: L.append((D.datetime.strptime(m[1], '%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp() - Z, m[2]))
L.sort(key=lambda x: x[0]); t = np.array([a for a, _ in L]); T = np.load(S + 'trial/raw.npy')[:, 0]; d = np.diff(T)
starts = [i for i, (_, w) in enumerate(L) if w.startswith('bluetooth state 5')]
byios = lambda i: any('restored by iOS' in L[k][1] and t[i] - t[k] < 5 for k in range(max(0, i - 4), i))
n = collections.Counter(); h = collections.Counter()
for k in np.where(d > 600)[0]:
    a, b = T[k], T[k + 1]
    if a < t[0]: continue
    # The last line before the silence: was the app dead from about the gap's start until a new start?
    i = next((i for i in starts if t[i] > a + 60), None)
    quiet = t[i] - t[i - 1] if i else 0
    kind = 'no start: it was running' if i is None or t[i - 1] > a + .4 * (b - a) else 'came back by iOS' if byios(i) else 'came back by an ordinary opening'
    n[kind] += 1; h[kind] += (b - a) / 3600
print('all starts', len(starts), 'by iOS', sum(map(byios, starts)))
for k in n: print(f'{k:36}{n[k]:4} gaps {h[k]:6.1f} h')
