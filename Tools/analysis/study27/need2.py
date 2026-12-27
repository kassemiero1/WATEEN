from e2e import *
band=Band(); N=load_nights(band); days=load_days(); S,C,A=whoop()
class Step(New):
    def score(s,i): s.base=(453.6 if day(s.N[i]['off'])<'2026-12-13' else 471.8)/60; return super().score(i)
a=New(band,N,days,needrule=0,sleep=0,recov=0); b=Step(band,N,days,recov=0)
WS={day(c['off'] or c['start']):c['strain'] for c in C}
d2={k:dict(v,strain=WS.get(k) or v.get('strain')) for k,v in days.items()}; c_=Step(band,N,d2,recov=0)
R=[]
for i,n in enumerate(N):
    s=next((s for s in S if not s['nap'] and abs(s['off']-n['off'])<3600),None)
    if n['src'] or not s: continue
    R.append((day(n['off'])[5:],a.score(i)['need']-s['need'],b.score(i)['need']-s['need'],c_.score(i)['need']-s['need']))
for r in R: print(r[0],'%+.0f %+.0f %+.0f'%r[1:])
for k,nm in ((1,'now'),(2,'new rule'),(3,'new rule + WHOOP strain')): print(nm,'mean %.1f median %.1f'%(mean([abs(r[k]) for r in R]),stt.median([abs(r[k]) for r in R])), 'without 11 Dec chain (10-12) %.1f'%mean([abs(r[k]) for r in R if r[0] not in('12-11','12-12')]))
