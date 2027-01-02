"""Reads the real-code runs (ws/trial/lab.log, ws/im/det_lab*.csv) and prints held-out recovery and paired gains. Averages only."""
import re,csv,numpy as np
r=np.random.default_rng(1); D={}
for l in open('ws/trial/lab.log'):
    m=re.search(r'HELD(\d\d),(.*)',l)
    if m: p=m[2].strip().split(','); D.setdefault(m[1],{})[int(p[0])]=[np.nan if x=='null' else float(x) for x in p[1:]]
def ci(g): q=[g[(r.integers(0,len(g),len(g)//3+1)[:,None]+np.arange(3)).ravel()%len(g)][:len(g)].mean() for _ in range(4000)]; return '%+.2f (%+.2f to %+.2f)'%(g.mean(),*np.percentile(q,[2.5,97.5]))
names=['tuned as the phone','LOO','block of 5','earlier only','standard weights']
for v in ('01','21','31'):
    print('recovery, version',v,'against 00')
    K=sorted(set(D['00'])&set(D[v])); a=np.array([D['00'][k] for k in K]); b=np.array([D[v][k] for k in K])
    for j,n in enumerate(names,1):
        ok=~np.isnan(a[:,j])&~np.isnan(b[:,j]); x=abs(a[ok,j]-a[ok,0]); y=abs(b[ok,j]-b[ok,0]); print(f'  {n:20} n {ok.sum()}  {x.mean():.2f} -> {y.mean():.2f}  worst {x.max():.0f} -> {y.max():.0f}  gain {ci(x-y)}  closer {(y<x).sum()} further {(y>x).sum()}')
def rd(v,m): return {x['time']:float(x['difference']) for x in csv.DictReader(open(f'ws/im/det_lab{v}.csv')) if x['metric']==m}
for v in ('21','31'):
    for m in ('Day strain, band under 90 %','Calories, band under 90 %','Day strain'):
        A,B=rd('00',m),rd(v,m); g=np.array([abs(A[k])-abs(B[k]) for k in A]); q=[r.choice(g,len(g)).mean() for _ in range(4000)]; print(v,m,'gain %+.2f (%+.2f to %+.2f)'%(g.mean(),*np.percentile(q,[2.5,97.5])),'closer',(g>.001).sum(),'further',(g<-.001).sum(),'worst',round(max(map(abs,A.values())),1),'->',round(max(map(abs,B.values())),1))
