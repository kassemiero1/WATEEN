"""Strain and calories: different kinds of curve, over WHOOP's own day and activity times, each item judged by a curve fitted on the others. LAB=<workspace> python3 strain.py"""
import numpy as np, json
from scipy.optimize import least_squares
from load import sec, table, LAB
from gapfill import epochs, profile, usualrest, E
e = epochs(sec()); mx = profile()['max']; N = sorted((x['outOfBed'] + E, x['restingHR']) for x in json.load(open(f'{LAB}/bk/band/nights.json')) if x.get('restingHR') and not x.get('source')); O = []
for c in table('physiological_cycles'):
    a, b = c['Cycle start time'], c['Cycle end time']; i, j = np.searchsorted(e['t'], [a, b]) if b == b else (0, 0)
    if c['Day Strain'] == c['Day Strain'] and b - a and (j - i) * 30 / (b - a) >= .9: O.append(('day', e['hr'][i:j], usualrest(N, a + 4e4), c['Day Strain'], c['Energy burned (cal)'], (b - a) / 3600))
for w in table('workouts'):
    a, b = w['Workout start time'], w['Workout end time'] + 1; i, j = np.searchsorted(e['t'], [a, b])
    if (j - i) * 30 / (b - a) >= .9: O.append(('act', e['hr'][i:j], usualrest(N, w['Cycle start time'] + 4e4), w['Activity Strain'], w['Energy burned (cal)'], (b - a) / 3600))
D = np.array([o[0] == 'day' for o in O]); S = np.array([o[3] for o in O]); K = np.array([o[4] for o in O]); T = np.array([o[5] for o in O]); x = lambda m=mx: [np.clip((o[1] - o[2]) / (m - o[2]), 0, 1) for o in O]; X0 = x(); X0 = [np.nan_to_num(v) for v in X0]
L = lambda k, f=.31, X=None: np.array([(np.exp(k * (v - .5)) * (v >= f)).sum() / 2 for v in (X or X0)])
def rep(t, P, Y, u): r = P - Y; print(f'{t:56}days {abs(r[D]).mean():6.{u}f} worst {abs(r[D]).max():5.{u}f} | activities {abs(r[~D]).mean():6.{u}f} worst {abs(r[~D]).max():5.{u}f}')
def loo(f, p0, Y, w, sd):  # f(p) -> all predictions; p0 the start and the pull, sd its looseness
    P = np.zeros(len(Y)); p0 = np.array(p0, float); sd = np.array(sd, float)
    for i in range(len(Y)): k = np.arange(len(Y)) != i; P[i] = f(p0 + sd * least_squares(lambda q: np.r_[((f(p0 + sd * q) - Y) / w)[k], q * .3], np.zeros(len(p0)), loss='soft_l1', max_nfev=40).x)[i]
    return P
print('days', D.sum(), 'activities', (~D).sum(), '\nSTRAIN'); L4 = L(4.); rep('today\'s curve as it is', np.minimum(21, 3.39 + 5.46 * np.log1p(.027 * L4)), S, 2); rep('whoop-formulas as it is (top rate 190)', 3.76 + 8.53 * np.log1p(.0106 * L(5.99, .31, [np.nan_to_num(np.clip((o[1] - o[2]) / (190 - o[2]), 0, 1)) for o in O])), S, 2)
w = np.where(D, .3, .3); lg = lambda l, a, b, c: a + b * np.log1p(abs(c) * l)
rep('today\'s shape refitted', loo(lambda p: lg(L4, *p), [3.39, 5.46, .027], S, w, [.5, 1, .01]), S, 2)
rep('steepness free too', loo(lambda p: lg(L(p[3]), *p[:3]), [3.39, 5.46, .027, 4], S, w, [.5, 1, .01, 1]), S, 2)
rep('no start step: power then log', loo(lambda p: p[0] * np.log1p((L4 / abs(p[1])) ** p[2]), [8, 60, .5], S, w, [2, 30, .1]), S, 2)
rep('saturating at 21: 21 (1 - e^-(load/k)^p)', loo(lambda p: 21 * (1 - np.exp(-(L4 / abs(p[0])) ** p[1])), [300, .4], S, w, [150, .1]), S, 2)
Z = np.array([[((v >= a) & (v < b)).sum() / 2 for a, b in ((.3, .4), (.4, .5), (.5, .6), (.6, .7), (.7, 1.01))] for v in X0]); rep('five zones, free weights', loo(lambda p: lg(Z @ np.exp(p[3:]), *p[:3]), [3.39, 5.46, .027, *np.log([.55, .82, 1.2, 1.8, 2.9])], S, w, [.5, 1, .01, .4, .4, .4, .4, .4]), S, 2)
tr = np.array([(v * np.exp(1.92 * v) * (v >= .31)).sum() / 2 for v in X0]); rep('Banister load (exercise science), refitted curve', loo(lambda p: lg(tr, *p), [3.39, 5.46, .02], S, w, [.5, 1, .02]), S, 2)
print('CALORIES'); u = lambda q: np.array([(np.clip(v, 0, 1) ** q * np.clip((v - .3) / .1, 0, 1)).sum() / 2 for v in X0]); act = {q: u(q) for q in (1, 1.5, 2, 2.5, 3)}; wk = np.where(D, 40, 10)
for q in act: rep(f'two numbers fitted: rest an hour + x^{q}', loo(lambda p: p[0] * T + p[1] * act[q], [80, 15], K, wk, [10, 5]), K, 0)
