src=open('cons.py').read().split("def ev(")[0]; exec(src)
from scipy.optimize import least_squares
g=lambda r,k: float(r[k]) if r[k] else np.nan
def reg_old(t,P): 
    return 100*np.mean([ (lambda o,u,m,n:o/u)(*jac(t,a)) for a in P[-4:]]) if P else 45
v=V['all']
def reg_new(e,K=4,d=.7):
    w=[];x=[]
    for k in range(1,K+1): x.append(200*(v[e-1440:e]==v[e-1440-1440*k:e-1440*k]).mean()-100); w.append(d**(k-1))
    return 6.0+.74*np.dot(w,x)/sum(w)
def jac(a,b):
    m=np.zeros(1440,bool); n=np.zeros(1440,bool); m[np.arange(a[0],a[1])%1440]=1; n[np.arange(b[0],b[1])%1440]=1
    return (m&n).sum(),(m|n).sum(),m.sum(),n.sum()
X=[]
for r in R:
    t=(p(r['Sleep onset']),p(r['Wake onset'])); nap=r['Nap']=='true'; a=g(r,'Asleep duration (min)'); need=g(r,'Sleep need (min)'); P=[m for m in main if m[1]<=t[0]]
    X.append((nap,a/need,g(r,'Sleep consistency %'),100*a/(a+g(r,'Awake duration (min)')),g(r,'Sleep performance %'),reg_old(t,P),reg_new(t[1]),(g(r,'Deep (SWS) duration (min)')+g(r,'REM duration (min)'))/a,g(r,'Awake duration (min)')))
X=np.array(X,float); M=X[(X[:,0]==0)&~np.isnan(X[:,2])]; print('old consistency miss %.2f new %.2f'%(abs(M[:,5]-M[:,2]).mean(),abs(M[:,6]-M[:,2]).mean()))
D0=X; 
def rep(name,f,q0,D,c=2,show=False):
    y=D[:,4]; fit=lambda D:least_squares(lambda q:f(q,D,c)-D[:,4],q0,loss='soft_l1',f_scale=2).x
    q=fit(D); l=[f(fit(np.delete(D,i,0)),D[i:i+1],c)[0]-y[i] for i in range(len(D))]
    print('%-34s in %.2f held %.2f worst %.1f'%(name,abs(f(q,D,c)-y).mean(),abs(np.array(l)).mean(),max(map(abs,l))),np.round(q,3)); 
    if show: print('   ',np.round(l,1))
sh=lambda D:np.minimum(1,D[:,1])
ship=lambda q,D,c:np.clip(71/(1+np.exp(-8.35*(sh(D)-.449)))+.19*D[:,c]+.37*D[:,3]-33.8,0,100)
for c,n in((2,'WHOOP cons'),(5,'old cons'),(6,'new cons')):
    e=ship(None,M,c)-M[:,4]; print('shipped with',n,'miss %.2f bias %.2f'%(abs(e).mean(),e.mean()),np.round(e).astype(int))
S3=lambda q,D,c:q[0]/(1+np.exp(-q[1]*(sh(D)-q[2])))+q[3]*(D[:,c]-40)+q[4]*(D[:,3]-96)
S2=lambda q,D,c:q[0]/(1+np.exp(-q[1]*(sh(D)-q[2])))+q[3]*(D[:,c]-40)
G=lambda q,D,c:q[0]/(1+np.exp(-q[1]*(sh(D)-q[2])))
for c,n in((2,'WHOOP'),(6,'new'),(5,'old')):
    rep('S+cons+eff '+n,S3,[78,8,.42,.15,.2],M,c,c==2); rep('S+cons '+n,S2,[78,8,.42,.15],M,c)
rep('S only',G,[78,8,.42],M)
PL=lambda q,D,c:q[0]*np.minimum(sh(D)/q[1],1)**q[2]+q[3]*(D[:,c]-40)+q[4]*(D[:,3]-96)
rep('power capped',PL,[78,.8,1.2,.15,.2],M)
MU=lambda q,D,c:G(q,D,c)*(1+q[3]*(D[:,c]-40)/100+q[4]*(D[:,3]-96)/100)
rep('multiplicative',MU,[78,8,.42,.2,.2],M)
N=X[X[:,0]==1]; print('naps share,perf',[(round(a,3),int(b)) for a,b in sorted(zip(N[:,1],N[:,4]))])
print('nights',[(round(a,3),int(c),int(e),int(b)) for a,c,e,b in sorted(zip(M[:,1],M[:,2],M[:,3],M[:,4]))])
