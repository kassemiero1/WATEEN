import sys,math,statistics as s,io,contextlib,runpy
with contextlib.redirect_stdout(io.StringIO()):
    g=runpy.run_path('s20/rec21.py'); h=runpy.run_path('s20/rec.py')
rows=g['rows']
def zw(r,cap,bw=0.3):
    hz=r['h'][0]/max(r['h'][1],0.15); rz=r['r'][0]/max(r['r'][1],2); bz=r['b'][0]/max(r['b'][1],0.3)
    bz=max(-cap,min(cap,bz)); return 0.3*hz-0.3*rz+0.5*(r['sp']-70)/15-bw*bz
f=lambda z: min(99,max(1,round(100/(1+math.exp(-(0.35+0.9*z))))))
for cap in (9,1.5,1.0,0.75,0.5):
    print('cap',cap,'wateen inputs',round(s.mean(abs(f(zw(r,cap))-r['rec']) for r in rows),2),'20 Dec',f(zw(rows[-1],cap)))
hr=h['rows']
for cap in (9,1.5,1.0,0.75,0.5):
    print('cap',cap,'whoop inputs',round(s.mean(abs(f(0.3*r['hz']-0.3*r['rz']+0.5*(r['sp']-70)/15-0.3*max(-cap,min(cap,r['bz'])))-r['rec']) for r in hr),2))
