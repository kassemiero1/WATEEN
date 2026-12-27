from rec import *
from scipy.optimize import least_squares
p=(perf-70)/15
def ew(x,a,m0,incl=False):
    m=m0; o=[]
    for v in x:
        if incl: m=m+a*(v-m); o.append(v-m)
        else: o.append(v-m); m=m+a*(v-m)
    return np.array(o)
c=lambda *a:np.column_stack(a)
def nested(Xs,lam=1):
    pr=lambda q,Z:np.clip(sig(np.c_[np.ones(len(Z)),Z]@q),1,99); e=[];pick=[]
    for i in range(n):
        m=np.arange(n)!=i; bs=None
        for k,X in Xs.items():
            Z=X[m];y=L[m];r=rec[m]; t=np.mean([abs(pr(ridge(np.delete(Z,j,0),np.delete(y,j),lam),Z[j:j+1])[0]-r[j]) for j in range(len(y))])
            if bs is None or t<bs[0]: bs=(t,k)
        X=Xs[bs[1]]; e.append(pr(ridge(X[m],L[m],lam),X[i:i+1])[0]-rec[i]); pick.append(bs[1])
    return np.array(e),pick
if __name__=="__main__":
    print('== window length, HRV+sleep; mean or median; today in the baseline or not')
    for w in (5,7,10,14,30):
        for med in (0,1):
            for inc in (0,1):
                H=feats(w,inc,med)[0]; print(w,'median' if med else 'mean  ','incl' if inc else 'excl',end=' '); score(c(H,p),1,'')
                ok=~np.isnan(H); print(round(score(c(H,p),1),2),end=' | '); 
                H2=np.array([base(hrv,i,w,inc,med,0) for i in range(n)]); print('log ratio, no spread',round(score(c(H2*6,p),1),2))
    print('== EWMA starting from a population value (uses all 22 nights)')
    best=[]
    for a in (.03,.05,.08,.12,.2,.3):
        for m0 in (45,50,55,60,65,70,80,90):
            X=c(ew(hrv,a,np.log(m0))*6,p); best.append((score(X,1),a,m0))
    for b in sorted(best)[:8]: print('LOO %.2f alpha %.2f start %d'%b)
    b=sorted(best)[0]; X=c(ew(hrv,b[1],np.log(b[2]))*6,p); score(X,1,'best',True)
    print('  nested: choose alpha/start without the held-out night')
    Xs={(a,m0):c(ew(hrv,a,np.log(m0))*6,p) for a in (.03,.05,.08,.12,.2,.3) for m0 in (45,50,55,60,65,70,80,90)}
    e,pk=nested(Xs); print('  nested LOO %.2f'%abs(e).mean(),' '.join('%s:%+.0f'%z for z in zip(D,e)),set(pk))
    