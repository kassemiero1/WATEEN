"""Fair contest: every family trained only on nights to 20 Dec (what the shipped formula was tuned on), scored on 21-27 Dec; plus walk-forward and LOO on all 25."""
from rec import *
p=(perf-70)/15; c=lambda *a:np.column_stack(a); d=np.array(D); tr=d<='12-20'; te=~tr
def ew(x,a,m0):
    m=m0;o=[]
    for v in x: o.append(v-m); m+=a*(v-m)
    return np.array(o)
def shr(x,k,m0,win=30):   # average of the nights so far, plus k nights' worth of a population value
    return np.array([x[i]-(m0*k+x[max(0,i-win):i].sum())/(k+min(i,win)) for i in range(len(x))])
pr=lambda q,Z:np.clip(sig(np.c_[np.ones(len(Z)),Z]@q),1,99)
def ev(X,lam=1,prior=None):
    ok=~np.isnan(X).any(1); q=ridge(X[tr&ok],L[tr&ok],lam,prior); t=pr(q,X[te])-rec[te]
    idx=np.where(ok)[0]; loo=np.array([pr(ridge(X[idx[idx!=i]],L[idx[idx!=i]],lam,prior),X[i:i+1])[0]-rec[i] for i in idx])
    wf=np.array([pr(ridge(X[idx[idx<i]],L[idx[idx<i]],lam,prior),X[i:i+1])[0]-rec[i] for i in idx if (idx<i).sum()>=9])
    return abs(t).mean(),abs(loo).mean(),abs(wf).mean(),t,q,loo
H,Q,B,T=feats(); pri=np.array([.35,.27,-.27,.45,-.27])
now=sig(.35+.9*(.3*H-.3*Q+.5*p-.3*B)); e=now-rec; print('shipped: 21-27 Dec %.2f, all %.2f'%(abs(e[te]).mean(),np.nanmean(abs(e))),np.round(e[te]))
out=[]
def add(nm,X,**k): r=ev(X,**k); out.append((r[2],nm,r))
add('30d z: HRV+sleep',c(H,p)); add('30d z: 4 inputs, ridge to 0',c(H,Q,p,B)); 
for l in (1,3,10,30): add('30d z: 4 inputs, pulled to shipped lam%d'%l,c(H,Q,p,B),lam=l,prior=pri)
for a in (.03,.05,.08,.12,.2,.3):
    for m0 in (60,65,70,75,80): 
        h=ew(hrv,a,np.log(m0))*6; add('run a%.2f s%d'%(a,m0),c(h,p)); add('run a%.2f s%d + RHR'%(a,m0),c(h,p,ew(rhr,a,60)/4)); add('run a%.2f s%d +RHR+RR'%(a,m0),c(h,p,ew(rhr,a,60)/4,ew(rr,a,18)/.5))
for k in (1,2,3,5,8,14,30):
    for m0 in (60,65,70,75,80):
        h=shr(hrv,k,np.log(m0))*6; add('shrunk k%d s%d'%(k,m0),c(h,p)); add('shrunk k%d s%d + RHR'%(k,m0),c(h,p,shr(rhr,k,60)/4)); add('shrunk k%d s%d +RHR+RR'%(k,m0),c(h,p,shr(rhr,k,60)/4,shr(rr,k,18)/.5))
for w in (7,14): 
    Hw,Qw,Bw,_=feats(w); add('%dd z HRV+sleep'%w,c(Hw,p)); add('%d+30d'%w,c(Hw,H,p))
h0=(hrv-np.log(55))*6; add('no baseline at all',c(h0,p)); add('no baseline +RHR',c(h0,p,(rhr-65)/4))
print('%-34s 21-27  LOO  walk'%'sorted by walk-forward')
for _,nm,r in sorted(out,key=lambda x:x[0])[:14]: print('%-34s %.2f  %.2f  %.2f'%(nm,*r[:3]),np.round(r[3]),np.round(r[4],2))
print('by 21-27');
for _,nm,r in sorted(out,key=lambda x:x[2][0])[:8]: print('%-34s %.2f  %.2f  %.2f'%(nm,*r[:3]),np.round(r[3]))
print('named');
for _,nm,r in out[:6]+out[-6:]: print('%-34s %.2f  %.2f  %.2f'%(nm,*r[:3]),np.round(r[3]),np.round(r[4],2))
# noise floor: the same model on simulated truth, to see what 25 nights can tell apart
