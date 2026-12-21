from det import *
import math, itertools
W2=[w for w in W if w[0]>E[0]['t']+3600]
def trimp(bt):
    t=0
    for x in bt:
        if not x['bpm']: continue
        h=max(0,min(1,(x['bpm']-rest)/(mx-rest))); t+=0.5*h*0.64*math.exp(1.92*h)
    return t
res=[]
for frac,dipm,minm,smin in itertools.product([0.35,0.38,0.4,0.42,0.45,0.5],[4,6,8,10],[10,12,15],[0,4.5,5,5.5,6]):
    D=detect(aw,frac,dipm,minm)
    D=[d for d in D if 2.7*math.log(1+trimp([x for x in aw if d[0]<=x['t']<d[1]])/2)>=smin]
    found=sum(1 for w in W2 if any(d[0]<w[1] and d[1]>w[0] for d in D))
    extra=sum(1 for d in D if not any(d[0]<w[1] and d[1]>w[0] for w in W2))
    # window error for found
    res.append((found-extra, found, extra, frac,dipm,minm,smin))
res.sort(reverse=True)
print(len(W2),'whoop workouts')
for r in res[:25]: print(r)
print('current', [r for r in res if r[3:]==(0.5,6,12,0)])
