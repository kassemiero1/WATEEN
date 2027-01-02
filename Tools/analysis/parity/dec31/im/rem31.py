import pickle,numpy as np,warnings; warnings.filterwarnings('ignore')
s=open('feat.py').read().split("X=[];M=[]")[0].replace(" r=pickle.load(open('ecg.pkl','rb'))","").replace("d=pickle.load(open('d.pkl','rb'));","d=pickle.load(open('d.pkl','rb'))"); exec(s)
X=[];M=[]; g=np.random.default_rng(1)
for i,x in enumerate(d):
    if x['cov']<.9: continue
    h,mv,q,k,n,rr,tmp=epochs(x); C=[clean(v) for v in rr]; med=np.nanmedian(h)
    ln=np.array([np.log(max(1,np.sqrt(np.mean(np.diff(c)**2)))) if len(c)>=10 else np.nan for c in C])
    sd15=np.array([np.nanstd(h[max(0,j-7):j+8],ddof=1) for j in range(n)]); hs=ma(h,11); aw=(mv>.03)&(h>med+2); late=np.arange(n)>=120
    prev=[y for y in d if y['b']<=x['a']]; since=(x['a']-prev[-1]['b'])/3600 if prev else 12; nights=[y for y in prev if not y['nap']][-3:]
    a_=(~aw).sum()/2; c0=((x['a']+10800)/3600)%24
    end=((x['b']+10800)/3600)%24
    X.append(dict(asleep=a_,lively=((sd15>=2)&~aw&late).sum()/2,lively3=((sd15>=3)&~aw&late).sum()/2,fast=((hs>med)&~aw&late).sum()/2,fastlively=((hs>med)&(sd15>=1.5)&~aw&late).sum()/2,stillfast=((hs>med)&(mv<.012)&late).sum()/2,steady=((sd15<1.25)&~aw).sum()/2,
      lowhrv=((ma(ln,11)<np.nanmedian(ln))&~aw&late).sum()/2,since=since*10,remdebt=np.mean([y['rem'] for y in nights]) if nights else 95,start=((c0-22)%24)*10,mornhours=max(0,min(x['b'],x['a']-((c0-6)%24)*3600+(86400 if c0>6 else 0))-x['a'])/60*0+max(0,(x['b']-x['a'])/60-max(0,((6-c0)%24)*60)),after4h=max(0,a_-240),short=max(0,240-a_)))
    M.append((x['asleep'],x['rem'],x['deep'],x['light'],x['nap'],x['day']))
K=list(X[0]); F=np.array([[f[k] for k in K] for f in X]); y=np.array([m[1] for m in M]); nap=np.array([m[4] for m in M]); A=F[:,0]; n=len(y); print('sleeps',n,'nights',(~nap).sum())
def fit(Z,t,l): m,s=Z.mean(0),Z.std(0)+1e-9; W=(Z-m)/s; c=np.linalg.solve(W.T@W+l*np.eye(Z.shape[1]),W.T@(t-t.mean())); return lambda N:(N-m)/s@c+t.mean()
loo=lambda Z,l=1:np.array([fit(np.delete(Z,i,0),np.delete(y,i),l)(Z[i:i+1])[0]-y[i] for i in range(n)]); fw=lambda Z,l=1:np.array([fit(Z[:i],y[:i],l)(Z[i:i+1])[0]-y[i] for i in range(16,n)])
today=np.maximum(0,-28+.319*A)-y; print('today %.1f nights %.1f last 5 nights'%(abs(today).mean(),abs(today)[~nap].mean()),today[~nap][-5:].round(0)); b=loo(A[:,None]); print('line refit left-out %.1f earlier-only %.1f (today same %.1f)'%(abs(b).mean(),abs(fw(A[:,None])).mean(),abs(today[16:]).mean()))
R=[]
for j,k in enumerate(K[1:],1): Z=F[:,[0,j]]; e=loo(Z); R.append((abs(e).mean(),abs(e)[~nap].mean(),abs(fw(Z)).mean(),k))
for r in sorted(R)[:7]: print('  + %-11s left-out %.1f nights %.1f earlier-only %.1f'%(r[3],*r[:3]))
nul=[min(abs(loo(np.c_[A,F[g.permutation(n),j]])).mean() for j in range(1,F.shape[1])) for _ in range(150)]; print('best of the same number of shuffled ones: usual %.1f, best 5%% %.1f'%(np.median(nul),np.quantile(nul,.05)))
for l in(3,10,30): print('all together, ridge %d: %.1f nights %.1f earlier-only %.1f'%(l,abs(loo(F,l)).mean(),abs(loo(F,l))[~nap].mean(),abs(fw(F,l)).mean()))
# what light sleep's miss is made of
print('28 Dec hole: a night WHOOP saw and the band did not; without it, REM miss tonight list',[(m[5][:5],int(m[1]),round(t)) for m,t in zip(M,today) if not m[4]][-8:])
