import csv,itertools,sys
from rec31 import *
D={}
for r in csv.DictReader(open('im/det_new.csv')): D.setdefault(r['metric'],{})[r['time'][5:10]]=float(r['wateen'])
W=np.c_[np.log(hrv),rhr,br,sp]; O=W.copy(); has=np.zeros(n,bool)
for i,t in enumerate(day):
    for j,m in enumerate(('HRV','Resting heart rate','Breathing rate','Sleep performance')):
        if t in D[m]: O[i,j]=np.log(D[m][t]) if j==0 else D[m][t]; has[i]=True
SD=np.array([.15,2.8,.45]); FL=np.array([.15,2,.3]); PR=np.array([.30,-.30,-.30,.50])*.9
def base(X,kind,p):
    """z of the three body signals against a usual that only knows earlier mornings"""
    Z=np.full((n,3),np.nan)
    for i in range(1,n):
        h=X[:i,:3]
        if kind=='all': m=h.mean(0); s=np.maximum(h.std(0,ddof=1) if i>2 else FL,FL)
        elif kind=='win': h=h[-p:]; m=h.mean(0); s=SD
        elif kind=='winsd': h=h[-p:]; m=h.mean(0); s=np.maximum(h.std(0,ddof=1) if len(h)>2 else FL,FL)
        elif kind=='ew': w=(1-p)**np.arange(i)[::-1]; m=(w[:,None]*h).sum(0)/w.sum(); s=SD
        elif kind=='med': h=h[-p:]; m=np.median(h,0); s=SD
        elif kind=='fixed': m=np.array([np.log(50),65,18.1]); s=SD
        elif kind=='pct': Z[i]=[2*np.mean(h[-p:,j]<X[i,j])+np.mean(h[-p:,j]==X[i,j])-1 for j in range(3)]; continue
        Z[i]=(X[i,:3]-m)/s
    return Z
def feats(X,kind,p,extra=()):
    Z=base(X,kind,p); q=[np.ones(n),*Z.T,(X[:,3]-70)/15]
    if 'low' in extra: q.append(np.minimum(0,X[:,3]-60)/15)
    if 'log' in extra: q[-1]=np.log(np.clip(X[:,3],10,99)/(100-np.clip(X[:,3],10,99)))
    if 'time' in extra: q.append(np.arange(n)/10.-1.4)
    return np.array(q).T
def fit(Z,yy,l):
    k=Z.shape[1]; pr=np.r_[.3,PR,np.zeros(k-5)]; P=np.diag([.02]+[l]*(k-1)); c=pr.copy()
    for _ in range(8):
        q=1/(1+np.exp(-Z@c)); J=Z*(q*(1-q))[:,None]*4; r=(yy/100-q)*4; c=c+np.linalg.solve(J.T@J+P,J.T@r-P@(c-pr))
    return c
S0=4
def ev(Z,l,I=None):
    I=np.arange(S0,n) if I is None else I
    lo=np.array([sig(Z[i]@fit(Z[np.setdiff1d(I,[i])],y[np.setdiff1d(I,[i])],l))-y[i] for i in I]); J=[i for i in I if i>=14]
    fw=np.array([sig(Z[i]@fit(Z[I[I<i]],y[I[I<i]],l))-y[i] for i in J]); return lo,fw
if __name__=='__main__':
    M={}
    G=[('all',0)]+[('win',p) for p in(3,5,7,10,14,21)]+[('winsd',p) for p in(7,14,21)]+[('ew',p) for p in(.05,.1,.15,.2,.3)]+[('med',p) for p in(7,14,28)]+[('pct',p) for p in(14,28)]+[('fixed',0)]
    for nm,X in(('WHOOP inputs',W),('band inputs',O)):
        print('==',nm); R=[]
        for (k,p),ex in itertools.product(G,((),('low',),('log',),('time',))):
            Z=feats(X,k,p,ex)
            for l in(.1,.5): lo,fw=ev(Z,l); R.append((abs(lo).mean(),abs(fw).mean(),k,p,ex,l,lo,fw))
        R.sort(key=lambda r:r[0]); M[nm]=R
        t=next(r for r in R if r[2]=='all' and r[4]==() and r[5]==.5)
        for r in R[:10]: d=abs(t[6])-abs(r[6]); print('%.2f fw %.2f %-6s %-4s %-9s l %.1f  gain on today %.2f +-%.2f'%(*r[:4],r[4],r[5],d.mean(),1.96*d.std(ddof=1)/len(d)**.5))
        print('today-like %.2f fw %.2f'%t[:2]); 
        # choice made without the morning: pick the best model on the other mornings' left-out misses
        E=np.array([abs(r[6]) for r in R]); I=range(E.shape[1]); ne=[E[np.argmin(np.delete(E,i,1).mean(1)),i] for i in I]; print('choice without the morning %.2f'%np.mean(ne),'| today-like',round(E[R.index(t)].mean(),2))
        F=np.array([abs(r[7]) for r in R]); g=[F[np.argmin(F[:,:i].mean(1)) if i>3 else R.index(t),i] for i in range(F.shape[1])]; print('choice from earlier mornings only %.2f | today-like %.2f'%(np.mean(g),F[R.index(t)].mean()))
