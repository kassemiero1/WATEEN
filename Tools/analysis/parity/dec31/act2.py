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
print('WHOOP activities with band data',len(have),'days',len(set((t/86400).astype(int))))
load=lambda a,b:np.nansum(np.where(x[a:b+1]>.3,np.exp(4*(x[a:b+1]-.5)),0))/2
res=[]
for th,dip,join,mn in itertools.product((.30,.35,.40,.45,.5),(2,6),(0,4,8),(10,12,14)):
    B=bouts(th,dip,join,mn); 
    for ml in(0,8,10,12,15):
        for mm in(0,.15,.2,.25): 
            C_=[(a,b) for a,b in B if load(a,b)>=ml and np.nanmean(m_[a:b+1])>=mm]; h,e=judge(C_); res.append((h/(len(have))*2*(h/(h+e) if h+e else 0)/((h/len(have))+(h/(h+e)) if h else 1),h,e,th,dip,join,mn,ml,mm))
res.sort(reverse=True); 
for r in res[:8]: print('F %.2f found %d extra %d  bar %.2f dip %d join %d min %d load %d move %.2f'%r)
print('nearest to today:',[r for r in res if r[3:]==(.5,6,8,12,10,0)])
print('best with at most 5 extra:',max((r for r in res if r[2]<=5),key=lambda r:r[1])); print('most found:',max(res,key=lambda r:(r[1],-r[2])))
