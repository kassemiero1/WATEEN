from rec31 import *
from scipy.optimize import minimize
g=np.random.default_rng(2); m=~np.isnan(X['cons']); q=sp[m]; r=(X['asleep']/X['need'])[m]; c=X['cons'][m]; e=X['eff'][m]; N=len(q); dd=[d for d,k in zip(day,m) if k]
rs=((X['deep']+X['rem'])/X['asleep'])[m]; deepr=(X['deep']/X['asleep'])[m]; aw=X['awake'][m]; hr=rhr[m]
s=lambda r,b=8.35,h=.449:1/(1+np.exp(-b*(r-h)))
now=71*s(np.minimum(1,r))+.19*c+.37*e-33.8
print('today %.2f lean %+.2f; one lower %.2f'%(abs(now-q).mean(),(now-q).mean(),abs(now-1.1-q).mean()))
print([(a,int(b),round(w-b,1),'share %.2f cons %d eff %d'%(x,y_,z)) for a,b,w,x,y_,z in zip(dd,q,now,r,c,e)])
er=q-now
for k,v in(('share',r),('over need',np.maximum(0,r-1)),('cons',c),('eff',e),('restorative share',rs),('deep share',deepr),('awake',aw),('resting hr',hr),('hrv',hrv[m]),('strain before',np.nan_to_num(prev[m],nan=12)),('debt',X['debt'][m]),('need',X['need'][m]),('asleep',X['asleep'][m]),('rem',X['rem'][m])): print('  leftover vs %-18s %+.2f'%(k,np.corrcoef(v,er)[0,1]))
# families, each left one out: linear pieces on share + cons + eff (+ one more)
def loo(F,l=1e-3):
    F=np.c_[np.ones(N),F]; o=[]
    for i in range(N):
        J=np.arange(N)!=i; mu,sd=F[J].mean(0),F[J].std(0); mu[0]=0; sd[sd==0]=1; A=(F-mu)/sd; o.append(A[i]@np.linalg.solve(A[J].T@A[J]+l*N*np.diag([0]+[1]*(F.shape[1]-1)),A[J].T@q[J])-q[i])
    return np.array(o)
def fw(F,l=1e-3):
    F=np.c_[np.ones(N),F]; o=[]
    for i in range(14,N):
        J=np.arange(i); mu,sd=F[J].mean(0),F[J].std(0); mu[0]=0; sd[sd==0]=1; A=(F-mu)/sd; o.append(A[i]@np.linalg.solve(A[J].T@A[J]+l*N*np.diag([0]+[1]*(F.shape[1]-1)),A[J].T@q[J])-q[i])
    return np.array(o)
M={'today curve, refit weights':np.c_[s(np.minimum(1,r)),c,e],'curve not capped':np.c_[s(r),c,e],'straight share':np.c_[np.minimum(1,r),c,e],'straight, not capped':np.c_[r,c,e],'two pieces .7':np.c_[np.minimum(.7,r),np.clip(r-.7,0,.3),c,e],'pieces .7 and over':np.c_[np.minimum(.7,r),np.clip(r-.7,0,.3),np.maximum(0,r-1),c,e],'curve + over need':np.c_[s(np.minimum(1,r)),np.maximum(0,r-1),c,e],'curve + restorative':np.c_[s(np.minimum(1,r)),c,e,rs],'curve + resting hr':np.c_[s(np.minimum(1,r)),c,e,hr],'product':np.c_[s(np.minimum(1,r)),c,e,s(np.minimum(1,r))*c]}
for k,F in M.items(): a,b=loo(F),fw(F); print('%-28s left-out %.2f worst %.1f earlier-only %.2f'%(k,abs(a).mean(),abs(a).max(),abs(b).mean()))
print('today, same later nights %.2f'%abs((now-q)[14:]).mean())
