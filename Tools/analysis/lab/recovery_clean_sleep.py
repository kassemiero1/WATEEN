"""One question: does recovery improve when the sleep part is worked out without consistency at all (hours and efficiency only), instead of taking 0.19 a point off WHOOP's sleep score? LAB=<workspace> python3 recovery_clean_sleep.py"""
import numpy as np
import recovery_final as F
from recovery import data, sig
d, y, n = F.d, F.y, F.n; r = np.minimum(1, d['asleep'] / d['need']); clean = 71 / (1 + np.exp(-8.35 * (r - .449))) + .37 * d['eff'] - 33.8 + .19 * 60; print('nights with consistency over 60:', int((d['c'] > 60).sum()), 'of', n); alt = dict(d); alt['s'] = clean; alt['c'] = np.full(n, 60.); ok = np.ones(n, bool); hi = d['c'] > 60
for f in ('today', 'R1'):
    for nm, x in (('0.19 a point off', d), ('no consistency at all', alt)):
        o = F.run(x, f, ok); print(f'{f:6}{nm:24}' + ''.join(f'{s} {np.mean([abs(o[s][i] - y[i]) for i in o[s]]):.2f}  ' for s in o) + f'| consistency over 60: {np.mean([abs(o["LOO"][i] - y[i]) for i in np.where(hi)[0]]):.1f} (lean {np.mean([o["LOO"][i] - y[i] for i in np.where(hi)[0]]):+.1f}), the rest {np.mean([abs(o["LOO"][i] - y[i]) for i in o["LOO"] if not hi[i]]):.2f}')
