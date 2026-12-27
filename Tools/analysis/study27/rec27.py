import os
"""Recovery from WHOOP's own inputs, nights to 24 Dec. Every model: in-sample, leave-one-out, and walk-forward from night 12."""
import csv,itertools,numpy as np,warnings
warnings.filterwarnings('ignore')
S=os.environ['WATEEN_DATA']+'/'+os.environ['WH']+'/'
g=lambda r,k: float(r[k]) if r[k] else np.nan
R=[r for r in sorted(csv.DictReader(open(S+'physiological_cycles.csv')),key=lambda r:r['Cycle start time']) if r['Recovery score %']]
allc=sorted(csv.DictReader(open(S+'physiological_cycles.csv')),key=lambda r:r['Cycle start time'])
rec=np.array([g(r,'Recovery score %') for r in R]); hrv=np.log([g(r,'Heart rate variability (ms)') for r in R]); rhr=np.array([g(r,'Resting heart rate (bpm)') for r in R])
rr=np.array([g(r,'Respiratory rate (rpm)') for r in R]); perf=np.array([g(r,'Sleep performance %') for r in R]); temp=np.array([g(r,'Skin temp (celsius)') for r in R]); ox=np.array([g(r,'Blood oxygen %') for r in R])
strain=np.array([g(allc[allc.index(r)-1],'Day Strain') for r in R]); D=[r['Cycle start time'][5:10] for r in R]
L=np.log(rec/(100-rec)); n=len(R)
def base(x,i,win,incl,med,floor):
    P=x[max(0,i-win):i+(1 if incl else 0)]
    if len(P)<3: return np.nan
    m=np.median(P) if med else P.mean(); s=P.std(ddof=1); return (x[i]-m)/max(s,floor) if floor>0 else x[i]-m
def feats(win=30,incl=False,med=False,fl=(.15,2,.3)):
    H=np.array([base(hrv,i,win,incl,med,fl[0]) for i in range(n)]);Q=np.array([base(rhr,i,win,incl,med,fl[1]) for i in range(n)]);B=np.array([base(rr,i,win,incl,med,fl[2]) for i in range(n)]);T=np.array([base(temp,i,win,incl,med,.2) for i in range(n)])
    return H,Q,B,T
sig=lambda x:100/(1+np.exp(-x))
def ridge(X,y,lam,prior=None):
    A=np.c_[np.ones(len(X)),X]; P=np.eye(A.shape[1])*lam; P[0,0]=1e-6; p0=np.zeros(A.shape[1]) if prior is None else prior
    return np.linalg.solve(A.T@A+P,A.T@y+P@p0)
def score(X,lam=1.0,name='',show=False,prior=None):
    ok=np.where(~np.isnan(X).any(1))[0]; Z=X[ok]; y=L[ok]; r=rec[ok]
    pr=lambda q,Z:np.clip(sig(np.c_[np.ones(len(Z)),Z]@q),1,99)
    q=ridge(Z,y,lam,prior); ins=abs(pr(q,Z)-r).mean(); loo=np.array([pr(ridge(np.delete(Z,i,0),np.delete(y,i),lam,prior),Z[i:i+1])[0]-r[i] for i in range(len(ok))])
    wf=np.array([pr(ridge(Z[:i],y[:i],lam,prior),Z[i:i+1])[0]-r[i] for i in range(9,len(ok))])
    if name: print('%-52s n=%d in %.2f  LOO %.2f  walk %.2f'%(name,len(ok),ins,abs(loo).mean(),abs(wf).mean()),np.round(q,2))
    if show: print('    ',' '.join('%s:%+.0f'%(D[ok[i]],loo[i]) for i in range(len(ok))))
    return abs(loo).mean()
if __name__=='__main__':
    H,Q,B,T=feats(); p=(perf-70)/15
    now=sig(.35+.9*(.3*H-.3*Q+.5*p-.3*B)); ok=~np.isnan(H); e=(now-rec)[ok]; print('Wateen formula now, on WHOOP inputs: miss %.2f'%abs(e).mean(),' '.join('%s:%+.0f'%z for z in zip(np.array(D)[ok],e)))
    print('always the average: %.2f'%abs(rec-rec.mean()).mean())
    c=lambda *a:np.column_stack(a)
    for nm,X in [('HRV',c(H)),('sleep',c(p)),('HRV+sleep',c(H,p)),('HRV+RHR',c(H,Q)),('HRV+sleep+RHR',c(H,p,Q)),('HRV+sleep+RR',c(H,p,B)),('HRV+sleep+RR+RHR',c(H,p,B,Q)),('... + skin temp',c(H,p,B,Q,abs(T))),('... + yesterday strain',c(H,p,B,Q,(strain-12.5)/2)),('HRV+sleep+RR one-sided',c(H,p,np.maximum(0,B))),('HRV+sleep+oxygen',c(H,p,(ox-94)/2))]:
        score(X,1,nm)
    # raw levels: does WHOOP use absolute as well as relative values?
    print(); h0=hrv-np.log(52); q0=rhr-65; b0=rr-18.2
    for nm,X in [('raw lnHRV, RHR, RR, sleep',c(h0*5,q0/3,b0/.5,p)),('raw lnHRV, sleep',c(h0*5,p)),('raw lnHRV, sleep, RR',c(h0*5,p,b0/.5))]: score(X,1,nm,True)
    score(c(H,p,B,Q),1,'HRV+sleep+RR+RHR',True)
