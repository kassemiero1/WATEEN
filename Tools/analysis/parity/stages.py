import os
import csv,numpy as np
S=os.environ['DATA']+'/'
from collections import defaultdict
r=list(csv.DictReader(open(S+'trial/details456.csv'))); m=defaultdict(dict)
for x in r: m[x['metric']][x['time']]=(float(x['whoop']),float(x['wateen']))
t=sorted(m['Deep sleep']); A=np.array([m['Time asleep'][k] for k in t])
rng=np.random.default_rng(0)
for s in('Light sleep','Deep sleep','REM sleep'):
    v=np.array([m[s][k] for k in t]); w,o=v.T; n=len(w)
    loo=np.array([np.delete(w/A[:,0],i).mean()*A[i,1] for i in range(n)])
    dt=A[:,1]-A[:,0]; e=o-w; share=(o/A[:,1])*A[:,0]-w
    b=[np.mean(abs(e[j])-abs((loo-w)[j])) for j in rng.integers(0,n,(4000,n))]
    print(s,'Wateen miss %.1f | same split every night (left out) %.1f | gain 95%% %.1f..%.1f | miss if total sleep were right %.1f | corr with WHOOP %.2f, share corr %.2f | whoop sd %.1f'%(abs(e).mean(),abs(loo-w).mean(),*np.percentile(b,[2.5,97.5]),abs(share).mean(),np.corrcoef(w,o)[0,1],np.corrcoef(w/A[:,0],o/A[:,1])[0,1],w.std()))
