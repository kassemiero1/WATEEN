from rec import *
p=(perf-70)/15; c=lambda *a:np.column_stack(a); d=np.array(D); te=d>'12-20'
pr=lambda q,Z:np.clip(sig(np.c_[np.ones(len(Z)),Z]@q),1,99)
def loo(X):
    ok=np.where(~np.isnan(X).any(1))[0]; e=np.full(n,np.nan)
    for i in ok: m=ok[ok!=i]; e[i]=pr(ridge(X[m],L[m],1),X[i:i+1])[0]-rec[i]
    return e
print('window x spread floor: LOO / trained to 20 Dec, scored 21-27')
for w in (7,10,12,14,17,21,30):
    row=[]
    for fl in (.05,.1,.15,.2,.3):
        X=c(feats(w,fl=(fl,2,.3))[0],p); e=loo(X); ok=~np.isnan(X).any(1); q=ridge(X[~te&ok],L[~te&ok],1); row.append('%.1f/%.1f'%(np.nanmean(abs(e)),abs(pr(q,X[te])-rec[te]).mean()))
    print(w,'  '.join(row))
X=c(feats(14)[0],p); e=loo(X); H,Q,B,T=feats(); s=sig(.35+.9*(.3*H-.3*Q+.5*p-.3*B))-rec; ok=~np.isnan(e)&~np.isnan(s)
q=ridge(X[~np.isnan(X).any(1)],L[~np.isnan(X).any(1)],1); print('all nights fit',np.round(q,3)); dd=abs(s[ok])-abs(e[ok]); r=np.random.default_rng(1); bs=[r.choice(dd,len(dd)).mean() for _ in range(5000)]
print('14-night LOO %.2f, shipped (partly tuned on these) %.2f, gain %.2f [90%% %.2f..%.2f], better on %d of %d'%(abs(e[ok]).mean(),abs(s[ok]).mean(),dd.mean(),*np.percentile(bs,[5,95]),(dd>0).sum(),len(dd)))
res=e[ok]; print('rounding+unknown: sd of misses %.1f, next-night correlation %.2f'%(res.std(),np.corrcoef(res[1:],res[:-1])[0,1]))
for nm,v in (('RHR z',Q),('breathing z',B),('temp z',T),('oxygen',ox),('yesterday strain',strain)): print('  left-over miss vs %-16s r=%.2f'%(nm,np.corrcoef(res,v[ok])[0,1]))
