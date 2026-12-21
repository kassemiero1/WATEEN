from det import *
import math
def trimp(bt):
    t=0
    for x in bt:
        if not x['bpm']: continue
        h=max(0,min(1,(x['bpm']-rest)/(mx-rest))); t+=0.5*h*0.64*math.exp(1.92*h)
    return t
for s,e2,m,a,mxh,st,hi in detect(aw):
    bt=[x for x in aw if s<=x['t']<e2]
    T=trimp(bt); hit=any(w[0]<e2 and w[1]>s for w in W)
    hm=sum(0.5 for x in bt if x['bpm'] and x['bpm']>=rest+0.5*(mx-rest))
    h6=sum(0.5 for x in bt if x['bpm'] and x['bpm']>=rest+0.6*(mx-rest))
    # longest continuous stretch above threshold allowing 1-min dips
    print(f(s), f'{m:5.1f}m strain {2.7*math.log(1+T/2):4.1f} trimp {T:5.1f} highmin {hm:5.1f} >60%res {h6:5.1f} avg%res {(a-rest)/(mx-rest):.2f} spm {st/m:5.1f}', 'WHOOP' if hit else '-----')
