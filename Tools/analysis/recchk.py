import sys,math,statistics as s,io,contextlib,runpy
sys.argv=['x']
with contextlib.redirect_stdout(io.StringIO()):
    g=runpy.run_path('s20/rec21.py')
rows=g['rows']; z=g['z']
def logi(r,a,b): return min(99,max(1,round(100/(1+math.exp(-(a+b*z(r)))))))
for a,b in ((0.35,0.85),(0.35,0.9),(0.35,0.95),(0.3,0.9)):
    print('wateen inputs',a,b,round(s.mean(abs(logi(r,a,b)-r['rec']) for r in rows),2))
print('linear now',round(s.mean(abs(min(99,max(1,round(55+20*z(r))))-r['rec']) for r in rows),2))
