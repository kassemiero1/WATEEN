import sys; sys.path.insert(0,'.')
import fullnap as F
from fullnap import *
E_=epochs(); S,C=whoop()
F.MINH=1/3
mains=sorted([s for s in S if not s['nap']],key=lambda s:s['on'])
def detect(e,cap,mn=20):
    r=F.analyze(e)
    if not r: return None
    st=r['st']; asl=sum(1 for k in st if k)/2
    if asl<mn or r['out']-r['inbed']>cap*3600: return None
    on=next((i for i,k in enumerate(st) if k),0)
    return (r['night'][on]['t'],r['out'])
def all_naps(e,cap,depth=0):
    if len(e)<40 or depth>3: return []
    n=detect(e,cap,20 if depth==0 else MN)
    if not n: return []
    a=[x for x in e if x['t']<n[0]-1800]; b=[x for x in e if x['t']>n[1]+1800]
    return all_naps(a,cap,depth+1)+[n]+all_naps(b,cap,depth+1)
f=lambda t: dt.datetime.fromtimestamp(t,TZ).strftime('%m-%d %H:%M')
for MN in (20,45,60):
  for cap in (4.5,):
    tot=[]
    for p,q in zip(mains,mains[1:]):
        lo=p['off']+1800; hi=q['on']
        e=[x for x in E_ if lo<=x['t']<hi]
        mine=all_naps(e,cap); one=detect(e,cap) if len(e)>40 else None
        wn=[s for s in S if s['nap'] and lo<=s['on']<hi]
        wm=sum((s['off']-s['on'])/60 for s in wn); mm=sum((b-a)/60 for a,b in mine); om=(one[1]-one[0])/60 if one else 0
        tot.append((mm-wm,om-wm))
        if wn or mine: print(cap,f(lo),'whoop',[f"{f(s['on'])}-{f(s['off'])[6:]}" for s in wn],'all',[f"{f(a)}-{f(b)[6:]}" for a,b in mine],'one',round(om))
    import statistics as st
    print('cap',cap,'nap minutes MAE all',round(st.mean(abs(a) for a,b in tot),1),'one',round(st.mean(abs(b) for a,b in tot),1))
