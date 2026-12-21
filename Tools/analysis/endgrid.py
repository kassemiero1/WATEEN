import sys; sys.path.insert(0,'.')
import full, pipe
from pipe import *
E=epochs(); S,C=whoop()
orig=full.lastwake
res=[]
for tail in (30,40,50,60,80):
    for aw in (16,20,24,30):
        full.lastwake=lambda st,tail=tail,aw=aw: orig(st,tail,aw)
        import io,contextlib
        with contextlib.redirect_stdout(io.StringIO()): R=run(E,S,C)
        res.append((tail,aw,summary(R,('end','asleep','deep','rem','light')),[round(o['end']) for o in R if abs(o['end'])>8]))
for r in res: print(r)
