import sys,math; sys.path.insert(0,'.')
from det import *
def trimp(bt):
    t=0
    for x in bt:
        if not x['bpm']: continue
        r=max(0,min(1,(x['bpm']-rest)/(mx-rest)))
        if r<0.25: continue
        t+=0.5*r*0.64*math.exp(1.92*r)
    return t
D=detect(aw)
for s,e2,m,a,mxh,st,hi in D:
    bt=[x for x in aw if s<=x['t']<e2]; tr=trimp(bt)
    hit=[w for w in W if w[0]<e2 and w[1]>s]
    print(f(s),f(e2)[6:],f'{m:5.1f}m avg{a:5.0f} max{mxh:4.0f} steps{st:5d} TRIMP{tr:5.1f}', ('<- WHOOP '+' '.join(w[2]+' '+w[3] for w in hit)) if hit else ('kept' if tr>=10 else 'dropped by TRIMP'))
print()
th=rest+0.5*(mx-rest)
for s,e2,m,a,mxh,st,hi in D:
    bt=[x for x in aw if s<=x['t']<e2]; tr=trimp(bt)
    if tr<10: continue
    hit=[w for w in W if w[0]<e2 and w[1]>s]
    run=best=0
    for x in bt:
        run=run+1 if (x['bpm'] or 0)>=th else 0; best=max(best,run)
    hs=[x['bpm'] for x in bt if x['bpm']]; hs.sort()
    p80=hs[int(0.8*len(hs))]; p50=hs[len(hs)//2]
    mov=sum(x.get('mov',0) or 0 for x in bt)/len(bt) if 'mov' in bt[0] else None
    print(f(s),f'{m:5.1f}m high{hi:4.0%} longest{best/2:5.1f}m spm{st/m:5.0f} p50{p50:4.0f} p80{p80:4.0f} TRIMP{tr:5.1f}','WHOOP '+hit[0][3] if hit else 'EXTRA')
print(sorted(aw[0].keys()))
