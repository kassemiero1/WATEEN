"""Every metric's distance from WHOOP, before (#377) and after the current code.

  WATEEN_DATA=<folder> BK=<unzipped backup> WH=<unzipped WHOOP export> python3 scorecard.py [--days]

Prints numbers only; keep the output out of the repo if it has per-day values (--days).
"""
import sys
from wateen import *

def nights(M, N, S, C):
    out = []
    for i, n in enumerate(N):
        s = next((s for s in S if not s['nap'] and abs(s['off']-n['off']) < 3600), None)
        c = next((c for c in C if c['off'] and abs(c['off']-n['off']) < 3600), None)
        if n['src'] or not s or not c: continue
        out.append((day(n['off'])[5:], n, M.score(i), s, c))
    return out
def main():
    band = Band(); N = load_nights(band); days = load_days(); S, C, A = whoop(); t = tuning()
    own = (t['wHRV'], t['wRHR'], t['wSleep'], t['wBreathing']) if 'wHRV' in t else (.3, .3, .5, .3)
    keys = ['need min', 'sleep %', 'recovery', 'recovery (own weights)', 'asleep min', 'HRV ms', 'resting HR', 'breathing', 'skin temp']
    rows = {}
    for lab, split, find in (('before', 0, naps_377), ('after', 12, naps_in)):
        a = nights(Model(band, N, days, split=split, find=find), N, S, C)
        b = nights(Model(band, N, days, split=split, find=find, w=own), N, S, C)
        rows[lab] = a
        d = lambda f: [abs(x) for x in map(f, a) if x is not None]
        v = [d(lambda r: r[2]['need']-r[3]['need']), d(lambda r: r[2]['perf']-r[3]['perf']), d(lambda r: r[2]['rec']-r[4]['rec'] if r[2]['rec'] else None),
             [abs(r[2]['rec']-r[4]['rec']) for r in b if r[2]['rec']], d(lambda r: r[1]['asleep']-r[3]['asleep']), d(lambda r: r[1]['hrv']-r[4]['hrv']),
             d(lambda r: r[1]['rhr']-r[4]['rhr']), d(lambda r: r[1]['resp']-r[4]['resp']), d(lambda r: r[1]['temp']-r[4]['temp'])]
        rows[lab+' avg'] = [mean(x) for x in v]
    print('average distance from WHOOP, %d nights' % len(rows['after']))
    for k, x, y in zip(keys, rows['before avg'], rows['after avg']): print('  %-24s before %6.2f   after %6.2f' % (k, x, y))
    if '--days' in sys.argv:
        for x, y in zip(rows['before'], rows['after']):
            print(x[0], 'need %d -> %d (W %d)' % (x[2]['need'], y[2]['need'], y[3]['need']), 'sleep %d -> %d (W %d)' % (round(x[2]['perf']), round(y[2]['perf']), y[3]['perf']),
                  'recovery %s -> %s (W %d)' % (x[2]['rec'], y[2]['rec'], y[4]['rec']))
    keep = night_naps(S, 12); wrong = sum((i not in keep) != s['nap'] for i, s in enumerate(S))
    print('main sleep or nap, on WHOOP\'s own sleeps: %d of %d labels wrong' % (wrong, len(S)))
    hit = lambda p: any(a['on'] < p[-1]['t']+30 and a['off'] > p[0]['t'] for a in A)
    for lab, q in (('before', False), ('after', True)):
        P = [p for i, n in enumerate(N) for p in activities(band.cut(n['off'], N[i+1]['on'] if i+1 < len(N) else band.T[-1]), n['rhr'], quiet=q)]
        found = sum(any(a['on'] < p[-1]['t']+30 and a['off'] > p[0]['t'] for p in P) for a in A if len(band.cut(a['on'], a['off'])) > (a['off']-a['on'])/60)
        print('activities %-6s found %d, of WHOOP\'s with data %d, not in WHOOP %d' % (lab, len(P), found, sum(not hit(p) for p in P)))
        if '--days' in sys.argv: print('   not in WHOOP:', [f(p[0]['t'])+'-'+f(p[-1]['t']+30)[6:] for p in P if not hit(p)])
main()
