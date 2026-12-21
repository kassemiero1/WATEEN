import sys,io,contextlib,statistics as s; sys.path.insert(0,'.')
with contextlib.redirect_stdout(io.StringIO()):
    import det2b as d
from det import f
for st,e2,m,a,mxh,stp,hi in d.D:
    bt=[x for x in d.aw if st<=x['t']<e2]; tr=d.trimp(bt)
    if tr<10: continue
    hit=[w for w in d.W if w[0]<e2 and w[1]>st]
    mv=[x['mv'] for x in bt if x['mv'] is not None]
    mo={}
    for x in bt: mo[x['motion']]=mo.get(x['motion'],0)+1
    still=sum(1 for x in bt if x['steps']==0)/len(bt)
    print(f(st),f'{m:4.0f}m mv mean {s.mean(mv):.4f} p75 {sorted(mv)[int(.75*len(mv))]:.4f} no-step epochs {still:4.0%}',mo,'WHOOP' if hit else 'EXTRA')
