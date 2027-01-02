from rec31b import *
g=np.random.default_rng(3); I=np.arange(S0,n)
def z14(v): 
    o=np.zeros(n)
    for i in range(3,n): h=v[max(0,i-14):i]; h=h[~np.isnan(h)]; o[i]=0 if np.isnan(v[i]) or len(h)<3 else (v[i]-h.mean())/max(h.std(ddof=1),1e-6)
    return np.clip(o,-3,3)
def one(col,l=.5):
    Z=feats(W,'win',14); Z=np.c_[Z,col] if col is not None else Z; return abs(ev(Z,l)[0])
b=one(None); lo,_=ev(feats(W,'win',14),.5); print('base %.2f'%b.mean()); print('misses',dict(zip([day[i] for i in I],lo.round(0).astype(int))))
ex={k:z14(v) for k,v in X.items() if k not in('lnhrv','rhr','br','sp','t')}
s=lambda v:np.nan_to_num((v-np.nanmean(v))/np.nanstd(v))
ex.update({k+' level':s(X[k]) for k in('temp','o2','asleep','rem','deep','eff','cons','need','prev')})
ex['temp away']=abs(ex['temp']); ex['hrv x sleep']=base(W,'win',14)[:,0]*(sp-70)/15; ex['hrv jump']=np.r_[0,np.diff(W[:,0])]/.15; ex['yesterday recovery']=np.r_[0,L[:-1]]; ex['hrv/rhr ratio']=s(hrv/rhr); ex['hrv squared']=base(W,'win',14)[:,0]**2
ex={k:np.nan_to_num(v) for k,v in ex.items()}
gain={k:(b-one(v)).mean() for k,v in ex.items()}
# chance: the same number of shuffled columns, best of them each time
best=[]
for _ in range(120): p=g.permutation(n); best.append(max((b-one(v[p])).mean() for v in list(ex.values())[::2]))
print('best of a shuffled set: usual %.2f, 95%% %.2f'%(np.median(best),np.quantile(best,.95)))
for k,v in sorted(gain.items(),key=lambda q:-q[1])[:8]: print('  + %-20s gain %+.2f'%(k,v))
# other kinds of model: Gaussian process and nearest mornings, on the z values
for nm,Xi in(('WHOOP inputs',W),('band inputs',O)):
    for kind in(('win',14),('fixed',0)):
        Z=feats(Xi,*kind)[:,1:]; Z=np.nan_to_num(Z); lin=Z@np.array(PR)
        for ls in(1.5,3.):
            for noise in(.3,.6):
                K=lambda a,b_:np.exp(-((a[:,None]-b_[None])**2).sum(2)/2/ls**2)*.8
                r=[]
                for i in I:
                    J=np.setdiff1d(I,[i]); m=(L[J]-lin[J]).mean(); r.append(sig(lin[i]+m+K(Z[[i]],Z[J])@np.linalg.solve(K(Z[J],Z[J])+noise**2*np.eye(len(J)),L[J]-lin[J]-m))[0]-y[i])
                print(nm,kind[0],'gaussian process ls %.1f noise %.1f: %.2f'%(ls,noise,abs(np.array(r)).mean()))
        r=[]
        for i in I:
            J=np.setdiff1d(I,[i]); w=np.exp(-((Z[J]-Z[i])**2).sum(1)); r.append(sig((w@L[J])/w.sum())-y[i])
        print(nm,kind[0],'nearest mornings %.2f'%abs(np.array(r)).mean())
# WHOOP's own rounding and the size of a floor: how far apart are recoveries of near-identical mornings
Z=feats(W,'win',14)[:,1:]; q=[(np.sqrt(((Z[i]-Z[j])**2).sum()),abs(y[i]-y[j]),day[i],day[j],int(y[i]),int(y[j])) for i in I for j in I if i<j]; q.sort(); print('most alike mornings',q[:6])
