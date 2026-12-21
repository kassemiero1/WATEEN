import sys,json; sys.path.insert(0,'.')
import fullnap as F
from fullnap import *
E_=epochs(); S,C=whoop(); F.MINH=1/3
mains=sorted([s for s in S if not s['nap']],key=lambda s:s['on'])
def detect(e,mn):
    r=F.analyze(e)
    if not r: return None
    st=r['st']; asl=sum(1 for k in st if k)/2
    if asl<mn or r['out']-r['inbed']>4.5*3600: return None
    on=next((i for i,k in enumerate(st) if k),0); return (r['night'][on]['t'],r['out'])
def alln(e,d=0):
    if len(e)<40 or d>3: return []
    n=detect(e,20 if d==0 else 45)
    if not n: return []
    return alln([x for x in e if x['t']<n[0]-1800],d+1)+[n]+alln([x for x in e if x['t']>n[1]+1800],d+1)
out=[]
for p,q in zip(mains,mains[1:]):
    out+=alln([x for x in E_ if p['off']+1800<=x['t']<q['on']])
json.dump(out,open('naps_det.json','w'))
print(len(out))
