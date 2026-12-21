import sys,statistics as stt,math; sys.path.insert(0,'.')
from lib import *
E=epochs(); S,C=whoop()
def trimp(e,rest,mx):
    t=0
    for x in e:
        if not x['bpm']: continue
        h=max(0,min(1,(x['bpm']-rest)/max(1,mx-rest))); t+=0.5*h*0.64*math.exp(1.92*h)
    return t
rows=[]
for c in sorted(C,key=lambda c:c['start']):
    if c['strain'] is None or not c['end'] or c['start']<E[0]['t']: continue
    e=[x for x in E if c['start']<=x['t']<c['end']]
    cov=len(e)/((c['end']-c['start'])/30)
    if cov<0.85: continue
    rows.append((c,e))
def run(rest,mx,k=2.7,cc=2.0,verbose=False):
    d=[]
    for c,e in rows:
        s=min(21,k*math.log(1+trimp(e,rest,mx)/cc)); d.append(s-c['strain'])
        if verbose: print(dt.datetime.fromtimestamp(c['start'],TZ).strftime('%m-%d'),'whoop',c['strain'],'wateen',round(s,1))
    return stt.mean(abs(x) for x in d), stt.mean(d)
print(len(rows))
print('rest64 max195',run(64,195,verbose=True))
