"""Saved days before and after SavedDays brings them up to date, against WHOOP. Needs DATA (see README) and OUT, FinishTrial.kt's file."""
import csv, os, statistics as st, datetime as D
Z = int(os.environ['ZONE_SECONDS']); S = os.environ['DATA'] + '/'
P = lambda q: D.datetime.strptime(q, '%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp() - Z
lab = lambda t: D.datetime.fromtimestamp(t + Z, D.timezone.utc).strftime('%m-%d')
C = sorted(csv.DictReader(open(S + 'wh/physiological_cycles.csv')), key=lambda c: c['Cycle start time'])
cover = {lab(float(l.split(',')[1]) + 43200): float(l.split(',')[2]) for l in open(S + 'trial/baseline.csv') if l.startswith('H,')}
W = {}
for a, b in zip(C, C[1:]):
    if a['Day Strain'] and a['Wake onset']: W[a['Wake onset'][5:10]] = (float(a['Day Strain']), float(a['Recovery score %'] or 'nan'), float(a['Energy burned (cal)']), P(b['Cycle start time']) - P(a['Cycle start time']))
G = {}
for l in csv.DictReader(open(S + 'trial/' + os.environ['OUT'])): G.setdefault(lab(float(l['when'])), {})[l['which']] = l
f = lambda x: None if x in ('null', '') else float(x)
for nm, ok in (('band 90 %+', lambda k: cover.get(k, 0) >= .9 and W[k][3] < 30 * 3600), ('  to 18 Dec', lambda k: cover.get(k, 0) >= .9 and W[k][3] < 30 * 3600 and k <= '12-18'), ('  19 Dec on', lambda k: cover.get(k, 0) >= .9 and W[k][3] < 30 * 3600 and k > '12-18'), ('band under 90 %', lambda k: cover.get(k, 0) < .9)):
    K = [k for k in G if k in W and ok(k) and {"before", "after"} <= set(G[k])]
    for m, i, j in (('strain', 'strain', 0), ('calories', 'kcal', 2)):
        e = {w: [f(G[k][w][i]) - W[k][j] for k in K] for w in ('before', 'after')}
        print(f'{nm:16}{m:9} n {len(K):2} ' + ' | '.join(f'{w} miss {st.mean(map(abs, v)):.2f} lean {st.mean(v):+.2f} worst {max(map(abs, v)):.1f}' for w, v in e.items()))
    if K: print(f'{nm:16}steps    ' + ' | '.join(f'{w} {st.mean(f(G[k][w]["steps"]) for k in K):.0f}' for w in ('before', 'after')))
a = [k for k in G if {"before", "after"} <= set(G[k])]; print('recoveries changed', sum(G[k]['before']['recovery'] != 'null' and G[k]['before']['recovery'] != G[k]['after']['recovery'] for k in a), 'filled in', sum(G[k]['before']['recovery'] == 'null' and G[k]['after']['recovery'] != 'null' for k in a))
print('all days, steps', *[round(st.mean(f(G[k][w]['steps']) for k in a)) for w in ('before', 'after')])
