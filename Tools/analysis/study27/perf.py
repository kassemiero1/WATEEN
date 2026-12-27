"""Sleep performance from WHOOP's own parts (to 24 Dec)."""
import csv,numpy as np
from scipy.optimize import least_squares
S=__import__('os').environ['WATEEN_DATA']+'/wh/'
g=lambda r,k: float(r[k]) if r[k] else np.nan
R=sorted(csv.DictReader(open(S+'sleeps.csv')),key=lambda r:r['Sleep onset'])
print('when nap share restor_share cons eff perf | asleep+? ')
X=[]
for r in R:
    need=g(r,'Sleep need (min)'); a=g(r,'Asleep duration (min)'); d=g(r,'Deep (SWS) duration (min)'); m=g(r,'REM duration (min)'); w=g(r,'Awake duration (min)')
    X.append((r['Nap']=='true',a/need,(d+m)/need,g(r,'Sleep consistency %'),100*a/(a+w),g(r,'Sleep performance %'),a,need,d,m,w))
    print(r['Sleep onset'][5:16],r['Nap'][:1],'%.3f %.3f %3.0f %3.0f  %3.0f   rest/asleep %.2f'%(X[-1][1:6]+((d+m)/a,)))
X=np.array(X,float); n=X[:,0]==0; c=~np.isnan(X[:,3]); N=X[n&c]; 
def rep(name,f,q0,D=N):
    y=D[:,5]
    fit=lambda D:least_squares(lambda q:f(q,D)-D[:,5],q0,loss='soft_l1',f_scale=2).x
    q=fit(D); loo=[abs(f(fit(np.delete(D,i,0)),D[i:i+1])[0]-y[i]) for i in range(len(D))]
    print('%-46s miss %.2f held-out %.2f worst %.1f'%(name,abs(f(q,D)-y).mean(),np.mean(loo),max(loo)),np.round(q,3))
sh=lambda D:np.minimum(1,D[:,1]); rs=lambda D:D[:,2]
F=lambda q,D:71/(1+np.exp(-8.35*(sh(D)-.449)))+.19*D[:,3]+.37*D[:,4]-33.8
e=F(None,N)-N[:,5]; print('shipped sleep score: miss %.2f bias %.2f'%(abs(e).mean(),e.mean()),np.round(e,1))
print('hours share only')
rep('line in share, capped',lambda q,D:q[0]+q[1]*np.minimum(sh(D),q[2]),[0,100,.78])
rep('S-curve share',lambda q,D:q[0]/(1+np.exp(-q[1]*(sh(D)-q[2]))),[80,8,.45])
rep('deep+REM vs need, line',lambda q,D:q[0]+q[1]*rs(D),[0,130])
rep('deep+REM vs need, saturating',lambda q,D:q[0]*(1-np.exp(-q[1]*rs(D))),[100,3])
rep('line capped + cons',lambda q,D:q[0]+q[1]*np.minimum(sh(D),q[2])+q[3]*D[:,3],[0,100,.78,0])
rep('line capped + deep+REM',lambda q,D:q[0]+q[1]*np.minimum(sh(D),q[2])+q[3]*rs(D),[0,100,.78,0])
rep('S-curve + cons',lambda q,D:q[0]/(1+np.exp(-q[1]*(sh(D)-q[2])))+q[3]*(D[:,3]-40),[80,8,.45,.1])
rep('S-curve + cons + eff',lambda q,D:q[0]/(1+np.exp(-q[1]*(sh(D)-q[2])))+q[3]*(D[:,3]-40)+q[4]*(D[:,4]-96),[80,8,.45,.1,.1])
rep('shipped shape, offset refit',lambda q,D:F(None,D)+q[0],[0.])
rep('share^p * a',lambda q,D:q[0]*sh(D)**q[1],[100,1])
