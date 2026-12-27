src=open('cons4.py').read().split("def pred(")[0]; exec(src)
from scipy.optimize import minimize_scalar
M=main; V_=vec(main)
def fe(i,K,K2=None):
    e=main[i][1]; a=v[e-1440:e]; q=[]
    for k in range(1,K+1):
        s=slice(e-1440*(k+1),e-1440*k); q.append((a==v[s]).mean() if V_[s].any() else np.nan)
    return np.array(q)
Q={i:fe(i,7) for i in idx}
def P(K,d,inner):
    o=[]
    for i in idx:
        q=Q[i][:K]; w=d**np.arange(K); ok=~np.isnan(q); o.append(((w[ok]*(inner(q[ok]))).sum()/w[ok].sum()))
    return np.array(o)
def loo1(K,d,mode):
    f=(lambda p:100*P(K,d,lambda q:q**p)) if mode=='each' else (lambda p:100*P(K,d,lambda q:q)**p)
    l=[]
    for k in range(len(y)):
        m=np.arange(len(y))!=k; p=minimize_scalar(lambda p:abs(f(p)[m]-y[m]).mean(),bounds=(1,6),method='bounded').x; l.append(f(p)[k]-y[k])
    p=minimize_scalar(lambda p:abs(f(p)-y).mean(),bounds=(1,6),method='bounded').x; return abs(np.array(l)).mean(),K,d,mode,round(p,2),'p=3: %.2f bias %+.2f'%(abs(f(3)-y).mean(),(f(3)-y).mean()),np.round(f(3)-y).astype(int)
r=sorted([loo1(K,d,m) for K in(3,4,5) for d in(1,.8,.75,.7,.65,.6,.5) for m in('mean','each')],key=lambda r:r[0])
for x in r[:7]: print(*x)
