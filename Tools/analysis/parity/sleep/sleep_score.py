import csv,numpy as np
import os; S=os.environ['DATA']+'/'
C=sorted((c for c in csv.DictReader(open(S+'wh/physiological_cycles.csv')) if c['Sleep performance %']),key=lambda c:c['Wake onset'])
g=lambda k:np.array([float(c[k] or 'nan') for c in C])
a,n,c,e,y=g('Asleep duration (min)'),g('Sleep need (min)'),g('Sleep consistency %'),g('Sleep efficiency %'),g('Sleep performance %')
k=~np.isnan(c); a,n,c,e,y=[v[k] for v in(a,n,c,e,y)]; day=[x['Wake onset'][:10] for x,z in zip(C,k) if z]
h=np.clip(a/n,0,1); f=71/(1+np.exp(-8.35*(h-.449)))+.19*c+.37*e-33.8; r=f-y
for i in range(len(y)): print(day[i],'slept %3.0f%% cons %2.0f eff %2.0f  WHOOP %3.0f formula %5.1f  %+.1f'%(h[i]*100,c[i],e[i],y[i],f[i],r[i]))
N=len(y); I=np.arange(N); L=np.array([r[i]-np.median(np.delete(r,i)) for i in I]); F=np.array([r[i]-np.median(r[:i]) for i in range(8,N)])
print(N,'today %.2f %+.2f | shifted, left out %.2f | shifted by earlier nights only %.2f vs %.2f'%(abs(r).mean(),r.mean(),abs(L).mean(),abs(F).mean(),abs(r[8:]).mean()),'| median %.2f'%np.median(r), '| floor %.2f, floor+shift'%abs(np.floor(f)-y).mean())
def L(v,m): return {q['time'][:10]:(float(q['whoop']),float(q['wateen'])) for q in csv.DictReader(open(f'det_{v}.csv')) if q['metric']==m}
lg=lambda p:np.log(p/(100-p)); sg=lambda z:100/(1+np.exp(-z)); R=np.random.default_rng(2)
for v in('old','new'):
    P,Q=L(v,'Sleep performance'),L(v,'Recovery'); t=[x for x in day if x in P and x in Q]
    for nm,s in(('none',lambda x:0.),('left out',lambda x:-np.median([r[i] for i in I if day[i]!=x])),('earlier only',lambda x:-np.median([r[i] for i in I if day[i]<x] or [0.]) if sum(d<x for d in day)>4 else 0.)):
        p=np.array([P[x][1]+s(x) for x in t]);w=np.array([P[x][0] for x in t]);q=np.array([sg(lg(Q[x][1])+.9*.578*s(x)/15)-Q[x][0] for x in t])
        print(v,nm,'score %.2f %+.2f recovery %.2f %+.2f'%(abs(p-w).mean(),(p-w).mean(),abs(q).mean(),q.mean()))
