import os
import csv,datetime as D,numpy as np,itertools
R=sorted(csv.DictReader(open(os.environ['WATEEN_DATA']+'/'+os.environ['WH']+'/sleeps.csv')),key=lambda r:r['Sleep onset'])
p=lambda s:int((D.datetime.fromisoformat(s)-D.datetime(2026,11,25)).total_seconds()//60)
A=[(p(r['Sleep onset']),p(r['Wake onset']),r['Nap']=='true',float(r['Sleep consistency %'] or 'nan')) for r in R]
main=[a for a in A if not a[2]]; T=60*24*40
def vec(L):
    v=np.zeros(T,bool)
    for a in L: v[a[0]:a[1]]=1
    return v
V=dict(main=vec(main),all=vec(A)); idx=[i for i,a in enumerate(main) if a[3]==a[3]]; y=np.array([main[i][3] for i in idx])
def ev(name,x,show=False):
    x=np.array(x,float); ok=~np.isnan(x); X,Y=x[ok],y[ok]
    if ok.sum()<15 or X.std()<1e-6: return
    raw=abs(X-Y).mean(); loo=[]
    for k in range(len(X)):
        m=np.arange(len(X))!=k; b,a=np.polyfit(X[m],Y[m],1); loo.append(abs(a+b*X[k]-Y[k]))
    b,a=np.polyfit(X,Y,1); out.append((np.mean(loo),raw,np.corrcoef(X,Y)[0,1],name,round(a,1),round(b,2),ok.sum()))
out=[]
def circ(s): return s%1440
def jac(a,b):  # clock-time overlap
    m=np.zeros(1440,bool); n=np.zeros(1440,bool)
    m[np.arange(a[0],a[1])%1440]=1; n[np.arange(b[0],b[1])%1440]=1
    return (m&n).sum(),(m|n).sum(),m.sum(),n.sum()
for src in('main','allsleeps'):
  for K in(3,4,5,6,7):
    for kind in('jac','dice','ovT','ovP'):
      xs=[]
      for i in idx:
        t=main[i]; prev=[a for a in (main if src=='main' else A) if a[1]<=t[0]][-K:] 
        q=[jac(t,a) for a in prev]
        xs.append(100*np.mean([dict(jac=o/u,dice=2*o/(m+n),ovT=o/m,ovP=o/n)[kind] for o,u,m,n in q]))
      ev(f'{kind} {src} last{K}',xs)
# pairwise all combos among last K nights
for K in(3,4,5):
    for kind in('jac','dice'):
        xs=[]
        for i in idx:
            L=main[max(0,i-K+1):i+1]; xs.append(100*np.mean([(lambda o,u,m,n:o/u if kind=='jac' else 2*o/(m+n))(*jac(a,b)) for a,b in itertools.combinations(L,2)]))
        ev(f'pairs {kind} {K} nights',xs)
# circular sd of onset / wake / mid
for K in(3,4,5,7):
    for w in('on','off','mid','both'):
        xs=[]
        for i in idx:
            L=main[max(0,i-K+1):i+1]
            def dev(f):
                th=np.array([f(a) for a in L])/1440*2*np.pi; r=abs(np.exp(1j*th).mean()); return np.sqrt(-2*np.log(r))*24/2/np.pi
            d=dict(on=lambda a:a[0],off=lambda a:a[1],mid=lambda a:(a[0]+a[1])/2)
            xs.append(dev(d[w]) if w!='both' else dev(d['on'])+dev(d['off']))
        ev(f'circular sd {w} {K}',xs)
    for w in('on','off','both'):
        xs=[]
        for i in idx:
            t=main[i]; P=main[max(0,i-K):i]; c=lambda a,b:min((a-b)%1440,(b-a)%1440)
            on=np.mean([c(t[0],a[0]) for a in P]); of=np.mean([c(t[1],a[1]) for a in P]); xs.append(dict(on=on,off=of,both=on+of)[w])
        ev(f'mean abs diff {w} {K}',xs)
# SRI
for s,v in V.items():
  for N in(2,3,4,5,6,7):
    for end in('wake','on'):
      xs=[];xj=[]
      for i in idx:
        e=main[i][1] if end=='wake' else main[i][0]+1440; a,b=v[e-1440*N:e],v[e-1440*(N+1):e-1440*N+0] if 0 else v[e-1440*(N+1):e-1440]
        a=v[e-1440*N:e]; b=v[e-1440*(N+1):e-1440]; m=(a==b).mean(); xs.append(200*m-100); xj.append(100*(a&b).sum()/max(1,(a|b).sum()))
      ev(f'SRI {s} {N}d {end}',xs); ev(f'dayJac {s} {N}d {end}',xj)
      # last day vs each of N previous
      xs=[];xj=[]
      for i in idx:
        e=main[i][1] if end=='wake' else main[i][0]+1440; a=v[e-1440:e]; P=[v[e-1440*(k+1):e-1440*k] for k in range(1,N+1)]
        xs.append(np.mean([200*(a==b).mean()-100 for b in P])); xj.append(100*np.mean([(a&b).sum()/max(1,(a|b).sum()) for b in P]))
      ev(f'SRIlast {s} {N}d {end}',xs); ev(f'dayJacLast {s} {N}d {end}',xj)
      # all pairs of days
      xs=[]
      for i in idx:
        e=main[i][1] if end=='wake' else main[i][0]+1440; P=[v[e-1440*(k+1):e-1440*k] for k in range(N)]
        xs.append(np.mean([200*(a==b).mean()-100 for a,b in itertools.combinations(P,2)]))
      ev(f'SRIpairs {s} {N}d {end}',xs)
for o in sorted(out)[:25]: print('loo %.2f raw %.2f r %.3f  %s  a %s b %s n %d'%o)
print('--- by raw'); 
for o in sorted(out,key=lambda o:o[1])[:8]: print('loo %.2f raw %.2f r %.3f  %s  a %s b %s n %d'%o)
print('constant', abs(y-y.mean()).mean())
