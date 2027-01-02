# can any rule tell WHOOP's activities from the rest? candidates = stretches over a low bar, scored by left-one-day-out
import os
from act import *
import itertools
g=np.random.default_rng(4); RH=float(os.environ['RH']); MX=float(os.environ['MAXHR'])
k=(T//30).astype(int); u,ix=np.unique(k,return_index=True); 
hh=np.where(np.isnan(H),0,H); c=np.add.reduceat(hh,ix); w=np.add.reduceat((~np.isnan(H)).astype(float),ix); hr=np.where(w>0,c/np.maximum(w,1),np.nan)
m_=np.add.reduceat(np.nan_to_num(mv),ix)/np.add.reduceat((~np.isnan(mv)).astype(float),ix).clip(1); st=np.r_[0,np.diff(np.maximum.accumulate(np.nan_to_num(np.maximum.reduceat(np.nan_to_num(stp),ix))))].clip(0,120); x=(hr-RH)/(MX-RH); t=u*30.
nights=[(P(r['Sleep onset']),P(r['Wake onset'])) for r in csv.DictReader(open('wh/sleeps.csv'))]; inbed=np.zeros(len(t),bool)
for a,b in nights: inbed|=(t>=a)&(t<b)
def bouts(th,dip,join,mn):
    o=[];i=0;n=len(t)
    while i<n:
        if not(x[i]>=th) or inbed[i]: i+=1; continue
        j=i;l=i;q=0
        while j+1<n and t[j+1]-t[j]<=180 and not inbed[j+1]:
            j+=1
            if x[j]>=th: l=j;q=0
            else:
                q+=1
                if q>dip: break
        if o and t[i]-t[o[-1][1]]<=join*60: o[-1][1]=l
        else: o.append([i,l])
        i=l+1
    return [(a,b) for a,b in o if (t[b]-t[a])/60+.5>=mn]
have=[q for q in W if 'no band' not in desc(q[0],q[1])]
def judge(B):
    used=set();h=0;ex=0
    for a,b in B:
        z=[i for i,q in enumerate(have) if min(q[1],t[b]+30)-max(q[0],t[a])>.3*min(q[1]-q[0],t[b]-t[a]+30)]
        if z: used|=set(z)
        elif not any(min(q[1],t[b])-max(q[0],t[a])>0 for q in W): ex+=1
    return len(used),ex

load_=np.concatenate([[0],np.cumsum(np.where(np.nan_to_num(x)>.31,np.exp(4*(np.nan_to_num(x)-.5)),0)/2)]); load=lambda a,b:load_[b+1]-load_[a]
day=lambda s:int((s+10800-4*3600)//86400)
HD=np.array([day(q[0]) for q in have]); D_=sorted(set(day(z) for z in t[::60])); 
def perday(B):
    f={d:0 for d in D_}; e=dict(f); used=set()
    for a,b in B:
        z=[i for i,q in enumerate(have) if min(q[1],t[b]+30)-max(q[0],t[a])>.3*min(q[1]-q[0],t[b]-t[a]+30)]
        for i in z:
            if i not in used: used.add(i); f[HD[i]]+=1
        if not z and not any(min(q[1],t[b])-max(q[0],t[a])>0 for q in W): e[day(t[a])]+=1
    return np.array([f[d] for d in D_]),np.array([e[d] for d in D_])
w=np.array([(HD==d).sum() for d in D_]); D_=list(D_)
R=[]
for th,dip,join,mn in itertools.product((.40,.45,.5,.55),(4,6),(0,4,8),(10,12,14)):
    B=bouts(th,dip,join,mn)
    for ml in(0,6,8,10,12,14,16,18): f,e=perday([(a,b) for a,b in B if load(a,b)>=ml]); R.append(((th,dip,join,mn,ml),f,e))
F=np.array([r[1] for r in R]);E=np.array([r[2] for r in R]); N=len(R)
sc=lambda f,e,w:2*f/(f+e+w)   # F score: found, extra, listed
A=[[float(z) for z in l.split(',')[1:]] for l in open('trial/new.csv') if l.startswith('W')]
def idx(z): return int(np.searchsorted(t,z))
af,ae=perday([(idx(q[0]),min(len(t)-1,idx(q[1])-1)) for q in A]); print('days',len(D_),'rules',N,'| the app now: found',af.sum(),'extra',ae.sum(),'F %.2f'%sc(af.sum(),ae.sum(),w.sum()))
tot=sc(F.sum(1),E.sum(1),w.sum()); b=tot.argmax(); print('best with all days seen',R[b][0],F[b].sum(),E[b].sum(),'F %.2f'%tot[b])
nf=ne=0; pick=[]
for i in range(len(D_)):
    k=sc(F.sum(1)-F[:,i],E.sum(1)-E[:,i],w.sum()-w[i]).argmax(); pick.append(R[k][0]); nf+=F[k,i]; ne+=E[k,i]
print('rule chosen without the day: found',nf,'extra',ne,'F %.2f'%sc(nf,ne,w.sum()),{p:pick.count(p) for p in set(pick)})
for c in(12,14,16,18):
    k=sc(F[:,:c].sum(1),E[:,:c].sum(1),w[:c].sum()).argmax(); print('chosen on first',c,'days',R[k][0],'then later days: found',F[k,c:].sum(),'of',w[c:].sum(),'extra',E[k,c:].sum(),'| app now',af[c:].sum(),'extra',ae[c:].sum())
print('neighbours of the best:'); 
for r,z in zip(R,tot):
    q=r[0]; p=R[b][0]
    if sum(a!=c for a,c in zip(q,p))==1: print('  ',q,r[1].sum(),r[2].sum(),'%.2f'%z)
