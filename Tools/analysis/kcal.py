import sys,statistics as stt; sys.path.insert(0,'.')
from lib import *
E=epochs(); S,C=whoop()
bmr=(10*83+6.25*176-5*18+5)/1440
rest=64+5; mx=195; vo2=51.5-0.33*18
per=(vo2-3.5)*83*5/1000
def eff(f):
    t=min(1,max(0,(f-0.2)/0.25)); return f*t*t*(3-2*t)
def active(e,lo=0.2,hi=0.45,perR=per):
    e=[x for x in e if x['bpm']]; a=0
    for i in range(len(e)):
        near=sorted(x['bpm'] for x in e[max(0,i-1):i+2] if abs(x['t']-e[i]['t'])<=60)
        hr=near[len(near)//2]; f=min(1,max(0,(hr-rest)/(mx-rest)))
        t=min(1,max(0,(f-lo)/(hi-lo))); a+=perR*f*t*t*(3-2*t)*0.5
    return a
rows=[]
for c in sorted(C,key=lambda c:c['start']):
    if not c['kcal'] or not c['end'] or c['start']<E[0]['t']: continue
    e=[x for x in E if c['start']<=x['t']<c['end']]
    cov=len(e)/((c['end']-c['start'])/30)
    if cov<0.9: continue
    mins=(c['end']-c['start'])/60
    a=active(e); tot=bmr*mins+a
    steps=sum(x['steps'] for x in e)
    rows.append((c,a,tot,steps,mins,e))
    print(dt.datetime.fromtimestamp(c['start'],TZ).strftime('%m-%d %H:%M'),f'{mins/60:4.1f}h cov {cov:.2f} whoop {c["kcal"]:5.0f} wateen {tot:5.0f} ({tot/c["kcal"]-1:+.0%}) active {a:5.0f} whoopActive {c["kcal"]-bmr*mins:5.0f} steps {steps}')
print('MAPE',round(stt.mean(abs(r[2]/r[0]['kcal']-1) for r in rows)*100,1))
