import csv,numpy as np,itertools
import os; S=os.environ['DATA']+'/'
C=sorted((c for c in csv.DictReader(open(S+'wh/physiological_cycles.csv')) if c['Recovery score %']),key=lambda c:c['Wake onset'])
f=lambda k:np.array([float(c[k]) for c in C]); y=f('Recovery score %');day=[c['Wake onset'][:10] for c in C]
W=np.c_[np.log(f('Heart rate variability (ms)')),f('Resting heart rate (bpm)'),f('Respiratory rate (rpm)'),f('Sleep performance %')]
def det(v,m): return {r['time'][:10]:float(r['wateen']) for r in csv.DictReader(open(f'det_{v}.csv')) if r['metric']==m}
O=W.copy(); D={m:det('new',m) for m in('HRV','Resting heart rate','Breathing rate','Sleep performance')}
for i,t in enumerate(day):
    for j,m in enumerate(D):
        if t in D[m]: O[i,j]=np.log(D[m][t]) if j==0 else D[m][t]
n=len(y); own=np.array([t in D['HRV'] for t in day]); print('mornings',n,'with band',own.sum())
L=np.log(np.clip(y,1,99)/(100-np.clip(y,1,99)))
def base(x,kind,p,k0,prior):
    b=[];s=[]
    for i in range(n):
        h=x[:i]
        if kind=='mean': w=np.ones(i); w[:max(0,i-p)]=0
        else: w=p**np.arange(i-1,-1,-1.) if i else np.zeros(0)
        b.append((prior*k0+(w*h).sum())/(k0+w.sum()) if k0+w.sum()>0 else x[0])
    return np.array(b)
def feats(X,k,cols):
    kind,p,k0=k; Z=[X[:,0]-base(X[:,0],kind,p,k0,np.log(55))]
    if 'r' in cols: Z.append(X[:,1]-base(X[:,1],kind,p,k0,64.))
    if 'b' in cols: Z.append(X[:,2]-base(X[:,2],kind,p,k0,18.))
    Z.append((X[:,3]-70)/15)
    if 's' in cols: Z.append(np.minimum(0,X[:,3]-60)/15)
    return np.c_[np.ones(n),np.array(Z).T]
sig=lambda v:100/(1+np.exp(-v))
def fit(Z,t,l=.5):
    c=np.linalg.solve(Z.T@Z+np.diag([1e-6]+[l*.05]+[l]*(Z.shape[1]-2)),Z.T@t)
    for _ in range(6):
        q=1/(1+np.exp(-Z@c));g=q*(1-q); J=Z*g[:,None]*4; r=(1/(1+np.exp(-t))-q)*4; c=c+np.linalg.solve(J.T@J+np.diag([1e-6]+[l*.05]+[l]*(Z.shape[1]-2)),J.T@r-np.r_[0,l*.05*c[1],l*c[2:]])
    return c
K=[('mean',p,k) for p in(7,14,30) for k in(0,2,5)]+[('ew',a,k) for a in(.75,.85,.92,.96) for k in(0,2,5)]; M=[(k,c) for k in K for c in('','r','b','rb','s','rbs')]
I=np.arange(4,n)
def loo(X,m,I): Z=feats(X,*m); return np.array([sig(Z[i]@fit(Z[J],L[J])) for i in I for J in[np.setdiff1d(I,[i])]])
def fwd(X,m,s): Z=feats(X,*m); return np.array([sig(Z[i]@fit(Z[1:i],L[1:i])) for i in range(s,n)])
def cur(X): # today's formula, level only from earlier mornings
    z=np.full(n,np.nan)
    for i in range(3,n):
        h=X[max(0,i-30):i];q=[(X[i,j]-h[:,j].mean())/max(h[:,j].std(ddof=1),(.15,2,.3)[j]) for j in range(3)];z[i]=.3*q[0]-.3*q[1]-.3*q[2]+.5*(X[i,3]-70)/15
    return z
def cf(X,s): 
    z=cur(X);o=[]
    for i in range(s,n):
        g=np.linspace(-.8,1.5,47);c=g[np.argmin([abs(sig(m+.9*z[3:i])-y[3:i]).mean() for m in g])] if i>4 else .35;o.append(sig(c+.9*z[i]))
    return np.array(o)
s=14
for nm,X in(('WHOOP inputs',W),('band inputs',O)):
    t=y[s:]; ow=own[s:]; print(nm,'| today formula, earlier mornings only: %.1f'%abs(cf(X,s)-t).mean())
    F=np.array([fwd(X,m,4+4) for m in M]); E=abs(F-y[8:]); A=np.array([loo(X,m,I) for m in M]); EA=abs(A-y[I])
    o=EA.mean(1).argsort()
    for q in o[:4]: print('   ',M[q],'left out %.1f earlier only %.1f'%(EA[q].mean(),E[q][s-8:].mean()))
    z=cur(X)[4:]; g=np.linspace(-.8,1.5,47); q=np.array([abs(sig(g[np.argmin([abs(sig(m+.9*np.delete(z,i))-np.delete(y[I],i)).mean() for m in g])]+.9*z[i])-y[I][i]) for i in range(len(I))]); print('    today left out %.1f; best new on the same folds, choice inside: %.1f'%(q.mean(),np.mean([EA[np.delete(EA,i,1).mean(1).argmin(),i] for i in range(len(I))])))
    print('    form chosen on earlier mornings only: %.1f'%np.mean([E[E[:,:i-8].mean(1).argmin(),i-8] for i in range(s,n)]))
