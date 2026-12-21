import sys,math,statistics as s,io,contextlib,runpy,itertools
with contextlib.redirect_stdout(io.StringIO()):
    g=runpy.run_path('s20/rec21.py')
    h=runpy.run_path('s20/rec.py')
rows=g['rows']; z=g['z']
W=list(itertools.product([0.2,0.3,0.4,0.5],[0.1,0.2,0.3,0.4],[0.4,0.5,0.6,0.7],[0,0.1,0.2,0.3]))
f=lambda r,w: min(99,max(1,round(100/(1+math.exp(-(0.35+0.9*z(r,w)))))))
m=lambda w,ex=None: s.mean(abs(f(r,w)-r['rec']) for j,r in enumerate(rows) if j!=ex)
std=(0.3,0.3,0.5,0.3)
lo=[abs(f(rows[k],min(W,key=lambda w:m(w,k)))-rows[k]['rec']) for k in range(len(rows))]
print('wateen inputs: curve+standard',round(m(std),2),' curve+weights LOO',round(s.mean(lo),2),' best',min(W,key=m),round(m(min(W,key=m)),2))
for bw in (0.1,0.2,0.3): print(' breathing',bw,round(m((0.3,0.3,0.5,bw)),2))
hr=h['rows']; zc=h['zc']
fh=lambda r,w: min(99,max(1,round(100/(1+math.exp(-(0.35+0.9*zc(r,w)))))))
for bw in (0.1,0.2,0.3): print(' whoop inputs breathing',bw,round(s.mean(abs(fh(r,(0.3,0.3,0.5,bw))-r['rec']) for r in hr),2))
