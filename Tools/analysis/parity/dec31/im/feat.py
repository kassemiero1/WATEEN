import pickle,numpy as np
d=pickle.load(open('d.pkl','rb')); r=pickle.load(open('ecg.pkl','rb'))
def ma(x,k): 
    c=np.convolve(np.nan_to_num(x),np.ones(k),'same')/np.convolve(~np.isnan(x),np.ones(k),'same'); return c
def epochs(x,pre=0,post=0):
    a,b=x['a']-pre*30,x['b']+post*30; q=x['raw']; n=int((b-a)//30); k=((q[:,0]-a)//30).astype(int); ok=(k>=0)&(k<n); q=q[ok];k=k[ok]
    def m(c):
        v=q[:,c]; g=~np.isnan(v); return np.bincount(k[g],v[g],n)/np.where(np.bincount(k[g],minlength=n)==0,np.nan,np.bincount(k[g],minlength=n))
    h=m(1); mv=m(5); fl=m(3); tmp=m(6)
    rr=[[] for _ in range(n)]
    for s,g in x['rr'].items():
        j=int((s-a)//30)
        if 0<=j<n: rr[j]+=g
    return h,mv,q,k,n,rr,tmp
def clean(v):
    o=[]
    for g in v:
        if 300<=g<=2000 and (not o or abs(g-o[-1])/o[-1]<=.2): o.append(g)
    return np.array(o)
X=[];M=[]
for i,x in enumerate(d):
    if x['cov']<.9: continue
    h,mv,q,k,n,rr,tmp=epochs(x); C=[clean(v) for v in rr]
    ln=np.array([np.log(max(1,np.sqrt(np.mean(np.diff(c)**2)))) if len(c)>=10 else np.nan for c in C]); 
    hs=ma(h,11); sw=np.array([np.nanstd(h[max(0,j-5):j+6]) for j in range(n)]); med=np.nanmedian(h)
    # breathing regularity: spread of breath-length per 5 min
    br=[]
    for j in range(0,n-9,10):
        c=np.concatenate(C[j:j+10]) if n else []; 
        if len(c)<100: continue
        s=c-np.convolve(np.pad(c,2,'edge'),np.ones(5)/5,'valid'); pk=[t for t in range(1,len(s)-1) if s[t]>s[t-1] and s[t]>=s[t+1] and s[t]>3]
        tt=np.cumsum(c)[pk]/1000; g=np.diff(tt); br.append(np.std(g)/np.mean(g) if len(g)>10 else np.nan)
    prev=[y for y in d if y['b']<=x['a']]; since=(x['a']-prev[-1]['b'])/3600 if prev else 12
    sl24=sum(y['asleep'] for y in prev if y['b']>x['a']-86400)
    clock=((x['a']+10800)/3600)%24; clockm=(((x['a']+x['b'])/2+10800)/3600)%24
    P=r['wrn-gru-mesa',i];Q=r['wrn-gru-mesa-weighted',i]
    f=dict(ecgrem=(P[:,2].mean()+Q[:,2].mean())/2,ecgwake=(P[:,3].mean()+Q[:,3].mean())/2,
      calm=(sw<1.5).mean(),swing=np.nanmean(sw),range=np.nanpercentile(h,90)-np.nanpercentile(h,10),move=(mv>.03).mean(),mvmean=np.nanmean(mv),low=np.nanmin(hs)-med,
      ln=np.nanmean(ln),lnsd=np.nanstd(ln),brsd=np.nanmedian(br),breg=np.nanmean(np.array(br)<np.nanpercentile(br,30)) ,hr=med,trend=np.nanmean(h[n//2:])-np.nanmean(h[:n//2]),
      since=since,sl24=sl24,ccos=np.cos(clock/24*2*np.pi),csin=np.sin(clock/24*2*np.pi),mcos=np.cos(clockm/24*2*np.pi),msin=np.sin(clockm/24*2*np.pi),nap=float(x['nap']),
      temp=np.nanmean(tmp),tslope=np.nanmean(tmp[n//2:])-np.nanmean(tmp[:n//2]))
    X.append(f);M.append([x['asleep'],x['deep'],x['rem'],x['light'],x['awake'],x['bed'],x['nap'],x['a']])
names=list(X[0]); X=np.array([[f[k] for k in names] for f in X]);M=np.array(M,float); np.savez('f.npz',X=X,M=M,names=names)
A=M[:,0];night=M[:,6]==0; n=len(A)
def fit(Z,y,l):
    m,s=Z.mean(0),Z.std(0)+1e-9;W=(Z-m)/s;c=np.linalg.solve(W.T@W+np.diag([1e-6]+[l]*(Z.shape[1]-1)),W.T@(y-y.mean()));return lambda N:(N-m)/s@c+y.mean()
def loo(Z,y,l=2): return np.array([fit(np.delete(Z,i,0),np.delete(y,i),l)(Z[i:i+1])[0] for i in range(n)])
def fwd(Z,y,l=2,s=14): return np.array([fit(Z[:i],y[:i],l)(Z[i:i+1])[0] for i in range(s,n)])
print('sleeps',n,'nights',night.sum())
for nm,j in(('deep',1),('rem',2)):
    y=M[:,j]; b=loo(A[:,None],y); w=fwd(A[:,None],y); res=y-fit(A[:,None],y,1e-6)(A[:,None])
    print(nm,'line: LOO all %.1f nights %.1f | walk-forward %.1f'%(abs(b-y).mean(),abs(b-y)[night].mean(),abs(w-y[14:]).mean()))
    o=[]
    for c,k in enumerate(names):
        g=X[:,c]*(A if k not in('since','sl24','nap','ccos','csin','mcos','msin') else 1); Z=np.c_[A,g]; e=abs(loo(Z,y)-y);f=abs(fwd(Z,y)-y[14:])
        o.append((e.mean(),k,np.corrcoef(res,X[:,c])[0,1],e[night].mean(),f.mean()))
    for q in sorted(o)[:9]: print('   %-8s LOO %.1f nights %.1f fwd %.1f  corr with leftover %.2f'%(q[1],q[0],q[3],q[4],q[2]))
