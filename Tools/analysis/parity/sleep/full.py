from edge2 import *
o=np.argsort([d[i]['a'] for i in IX]); IY=[IX[k] for k in o]; iso=isn[o]; n=len(IY); Z={k:np.array([d[i][k] for i in IY]) for k in('asleep','awake','deep','rem','light','eff')}
rows=[]
for i in IY:
    a,b=rule(i); t,mv,h=ARR[i]; h=h[a:b]; med=np.nanmedian(h); aw=(mv[a:b]>.03)&(np.nan_to_num(h,nan=med)>med+2)
    f={}
    for w in(15,21,31):
        s=np.array([np.nanstd(h[max(0,j-w//2):j+w//2+1],ddof=1) for j in range(len(h))])
        for c in(.9,1,1.1,1.25,1.4,1.5): f[w,c]=((s<c)&~aw).sum()/2
    rows.append(((b-a)/2,aw.sum()/2,f))
bed=np.array([r[0] for r in rows]);awk=np.array([r[1] for r in rows]);asl=bed-awk
def ols(x,y): c=np.linalg.lstsq(np.c_[np.ones(len(x)),x],y,rcond=None)[0]; return c
P=lambda c,x:c[0]+c[1]*x
def loo(x,y): return np.array([P(ols(np.delete(x,i),np.delete(y,i)),x[i]) for i in range(n)])
def fw(x,y,s=14): return np.array([P(ols(x[:i],y[:i]),x[i]) for i in range(s,n)])
m=lambda p,y,w=None:(abs(p-y) if w is None else abs(p-y)[w]).mean()
print('asleep %.1f nights %.1f; efficiency nights %.1f'%(m(asl,Z['asleep']),m(asl,Z['asleep'],iso),m(100*asl/bed,Z['eff'],iso)))
for k in rows[0][2]:
    x=np.array([r[2][k] for r in rows]); p=loo(x,Z['deep']);f=fw(x,Z['deep']);print(k,'deep LOO %.1f nights %.1f naps %.1f | earlier only %.1f nights %.1f | line %s corr %.3f'%(m(p,Z['deep']),m(p,Z['deep'],iso),m(p,Z['deep'],~iso),m(f,Z['deep'][14:]),m(f,Z['deep'][14:],iso[14:]),ols(x,Z['deep']).round(3),np.corrcoef(x,Z['deep'])[0,1]))
r_=-28+.319*asl; print('REM as today on new minutes: %.1f nights %.1f; refit LOO %.1f nights %.1f %s'%(m(r_,Z['rem']),m(r_,Z['rem'],iso),m(loo(asl,Z['rem']),Z['rem']),m(loo(asl,Z['rem']),Z['rem'],iso),ols(asl,Z['rem']).round(3)))
x=np.array([r[2][21,1.25] for r in rows]);p=loo(x,Z['deep']);r2=loo(asl,Z['rem']); L=asl-p-np.maximum(0,r_); print('light nights %.1f all %.1f'%(m(L,Z['light'],iso),m(L,Z['light'])))
for u in(Z['deep'],): 
    q=asl-p; # REM from what deep leaves
    print('REM from asleep-deep LOO %.1f nights %.1f'%(m(loo(q,Z['rem']),Z['rem']),m(loo(q,Z['rem']),Z['rem'],iso)))
