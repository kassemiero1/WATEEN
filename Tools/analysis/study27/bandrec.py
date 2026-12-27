import sys; from e2e import *; import numpy as np
band=Band(); N=load_nights(band); days=load_days(); S,C,A=whoop(); M=New(band,N,days,needrule=0,sleep=0,recov=0)
print('history rows',[(day(n['off'])[5:],n['src'] or 'band',round(n['hrv']) if n['hrv'] else None) for n in N])
sig=lambda x:100/(1+np.exp(-x)); rows=[]
for i,n in enumerate(N):
    c=next((c for c in C if c['off'] and abs(c['off']-n['off'])<3600),None)
    if n['src'] or not c: continue
    r=Model.score(M,i); past=N[:i]
    def z(key,w,fl,log=False):
        g=(lambda x:math.log(x)) if log else (lambda x:x); P=[g(p[key]) for p in past[-w:] if p[key]]; return (g(n[key])-mean(P))/max(sd(P),fl) if len(P)>=3 else np.nan
    rows.append((day(n['off'])[5:],c['rec'],z('hrv',30,.15,1),z('hrv',14,.15,1),z('rhr',30,2),z('rhr',14,2),z('resp',30,.3),(r['perf']-70)/15,(c['perf']-70)/15,n['hrv'],c['hrv'],n['rhr'],c['rhr']))
for r in rows: print(r[0],'W %d'%r[1],'z30 %.1f z14 %.1f rhr30 %.1f rhr14 %.1f br %.1f sleep %.1f (W %.1f) hrv %.0f/%.0f rhr %.0f/%.0f'%r[2:])
A_=np.array([r[1:] for r in rows if not np.isnan(r[2])],float); y=A_[:,0]; L=np.log(y/(100-y)); d=[r[0] for r in rows if not np.isnan(r[2])]; te=np.array([x>'12-20' for x in d])
def ridge(X,y,lam,prior=None):
    A=np.c_[np.ones(len(X)),X]; P=np.eye(A.shape[1])*lam; P[0,0]=1e-6; p0=np.zeros(A.shape[1]) if prior is None else prior; return np.linalg.solve(A.T@A+P,A.T@y+P@p0)
pr=lambda q,X:np.clip(sig(np.c_[np.ones(len(X)),X]@q),1,99)
print('\nband inputs, n=%d: LOO / tuned to 20 Dec scored 21-24'%len(y))
ship=sig(.35+.9*(.3*A_[:,1]-.3*A_[:,3]+.5*A_[:,6]-.3*A_[:,5]))-y; print('shipped as is  all %.2f  21-24 %.2f'%(abs(ship).mean(),abs(ship[te]).mean()))
for nm,cols in (('HRV30+sleep',(1,6)),('HRV14+sleep',(2,6)),('HRV30+RHR30+sleep',(1,3,6)),('HRV14+RHR14+sleep',(2,4,6)),('HRV30+RR+sleep',(1,5,6)),('HRV30+RHR+RR+sleep',(1,3,5,6)),('RHR30+RR+sleep',(3,5,6))):
    X=A_[:,cols]; e=np.array([pr(ridge(np.delete(X,i,0),np.delete(L,i),1),X[i:i+1])[0]-y[i] for i in range(len(y))]); q=ridge(X[~te],L[~te],1); print('%-22s %.2f / %.2f'%(nm,abs(e).mean(),abs(pr(q,X[te])-y[te]).mean()),np.round(ridge(X,L,1),2),' '.join('%s:%+.0f'%z for z in zip(d,e)))
