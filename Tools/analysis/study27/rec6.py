import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): exec(open('rec5.py').read())
sh=np.minimum(1,asl/need); Sg=78.2/(1+np.exp(-8.2*(sh-.411)))
ship=lambda c_,e:71/(1+np.exp(-8.35*(sh-.449)))+.19*c_+.37*e-33.8
rng=np.random.default_rng(1)
def full(nm,X,lam=.3):
    ok=np.where(~np.isnan(X).any(1))[0]; Z=X[ok]; y=L[ok]; r=rec[ok]; pr=lambda q,Z:np.clip(sig(np.c_[np.ones(len(Z)),Z]@q),1,99)
    q=ridge(Z,y,lam); loo=np.array([pr(ridge(np.delete(Z,i,0),np.delete(y,i),lam),Z[i:i+1])[0]-r[i] for i in range(len(ok))])
    wf=np.array([pr(ridge(Z[:i],y[:i],lam),Z[i:i+1])[0]-r[i] for i in range(9,len(ok))])
    h1=ok<ok[len(ok)//2]; q1=ridge(Z[h1],y[h1],lam); q2=ridge(Z[~h1],y[~h1],lam)
    print('%-44s LOO %.2f rms %.2f | walk %.2f | 1st->2nd half %.2f, back %.2f'%(nm,abs(loo).mean(),np.sqrt((loo**2).mean()),abs(wf).mean(),abs(pr(q1,Z[~h1])-r[~h1]).mean(),abs(pr(q2,Z[h1])-r[h1]).mean()),np.round(q,2)); return loo
s=lambda x:(x-70)/15
bases=dict(ew9=H,m14=b(hrv,14)/.17,m30=b(hrv,30)/.17,z14=b(hrv,14,True,.15),z30=b(hrv,30,True,.15))
A0=full('HRV ew + sleep %',c(H,s(perf)))
A1=full('HRV ew + hours part only',c(H,s(Sg)))
for k in(.05,.1,.13,.2,.3): full('sleep%% - %.2f(cons-40)'%k,c(H,s(perf-k*(cons-np.nanmean(cons)))))
for k,v in bases.items(): full(k+' + hours part',c(v,s(Sg)))
for k,v in bases.items(): full(k+' + sleep %',c(v,s(perf)))
Q=b(rhr,30)/3; B=b(rr,30)/.5
full('hours + RHR',c(H,s(Sg),Q)); full('hours + RR',c(H,s(Sg),B)); full('hours + both',c(H,s(Sg),Q,B)); full('hours + cons',c(H,s(Sg),z(cons))); full('hours + eff',c(H,s(Sg),z(eff)));full('hours + eff+cons',c(H,s(Sg),z(eff),z(cons)))
# curve for hours of its own
from scipy.optimize import least_squares
m=~np.isnan(H)
def mdl(q,H,x): return sig(q[0]+q[1]*H+q[2]*np.minimum(x,q[3]))
def cv(f,q0,x,lab):
    I=np.where(m)[0]; l=[]
    for i in I:
        J=I[I!=i]; q=least_squares(lambda q:f(q,H[J],x[J])-rec[J],q0,loss='soft_l1',f_scale=4).x; l.append(f(q,H[i],x[i])-rec[i])
    q=least_squares(lambda q:f(q,H[I],x[I])-rec[I],q0,loss='soft_l1',f_scale=4).x; print('%-44s LOO %.2f'%(lab,abs(np.array(l)).mean()),np.round(q,2)); return np.array(l)
cv(mdl,[-3,.57,5,.8],sh,'capped line in share')
cv(lambda q,H,x:sig(q[0]+q[1]*H+q[2]/(1+np.exp(-8.2*(x-.411)))),[-3,.57,4],sh,'S share (points loss)')
cv(lambda q,H,x:sig(q[0]+q[1]*H+q[2]*np.log(np.minimum(x,q[3]))),[1,.57,3,.8],sh,'capped log share')
d=abs(A0)-abs(A1); bs=[rng.choice(d,len(d)).mean() for _ in range(4000)]; print('gain of dropping consistency %.2f (90%%: %.2f to %.2f)'%(d.mean(),*np.percentile(bs,[5,95])))
