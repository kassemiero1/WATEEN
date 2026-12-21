import sys,math,itertools,statistics as stt; sys.path.insert(0,'.')
from stage import *
E=epochs(); S,C=whoop()
N=[]
for s in S:
    if s['nap'] or s['on']<E[0]['t']: continue
    night=[e for e in E if s['on']<=e['t']<s['off']]
    if len(night)<300: continue
    day=[e for e in E if s['on']-6*3600<=e['t']<s['off']]
    med=pct([e['bpm'] for e in day if e['bpm']],50)
    hrs=[x['bpm'] for x in night if x['bpm']]; nm=pct(hrs,50)
    er=[rmssd(x['rr']) for x in night]; n=len(night)
    sh=[];sw=[];sl=[]
    for i in range(n):
        lo=max(0,i-5); hi=min(n-1,i+5)
        w=[x['bpm'] for x in night[lo:hi+1] if x['bpm']]
        sh.append(mean(w) if w else nm); sw.append(sd(w) or 0)
        r=[math.log(v) for v in er[lo:hi+1] if v and v>0]; sl.append(mean(r) if r else None)
    th=med+2
    awake=[not (still(x) or (x['motion']==3 and x['mv'] is not None and x['mv']<MT and (x['bpm'] or med)<=th)) for x in night]
    N.append(dict(d=dt.datetime.fromtimestamp(s['on'],TZ).strftime('%m-%d'),hr=[x['bpm'] or nm for x in night],nm=nm,sh=sh,sw=sw,sl=sl,er=er,aw=awake,
                  w=[s['awake'],s['light'],s['deep'],s['rem']]))
def st(nt,vp,cp,remsw,remhr,wake=10,early=0):
    n=len(nt['hr']); vc=pct([v for v in nt['sl'] if v is not None],vp); cc=pct(nt['sh'],cp)
    de=pct(nt['sh'],40); dl=pct(nt['sh'],30); rmed=pct([v for v in nt['er'] if v],50)
    out=[]
    for i in range(n):
        hr=nt['hr'][i]
        if nt['aw'][i] or hr>nt['nm']+wake: out.append(0); continue
        f=i/n
        if nt['sl'][i] is not None:
            if nt['sl'][i]>=vc and nt['sh'][i]<cc: out.append(2); continue
        else:
            low=nt['er'][i] is not None and rmed and nt['er'][i]<0.6*rmed
            if nt['sh'][i]<(de if f<0.6 else dl) and nt['sw'][i]<6 and not low: out.append(2); continue
        if hr>nt['nm']+remhr and nt['sw'][i]>=remsw and i>120: out.append(3); continue
        out.append(1)
    for i in range(1,len(out)-1):
        if out[i-1]==out[i+1] and out[i]!=out[i-1]: out[i]=out[i-1]
    return [out.count(k)/2 for k in range(4)]
def err(nt,P):
    m=st(nt,*P); return sum(abs(a-b) for a,b in zip(m,nt['w'])), [a-b for a,b in zip(m,nt['w'])]
grid=list(itertools.product([45,50,55,60,65],[45,50,55,60,65,70],[1.0,1.25,1.5,2.0,2.5],[-3,-1.5,0,1.5],[8,10,12,15]))
print(len(grid),'combos')
cache={}
for P in grid: cache[P]=[err(nt,P)[0] for nt in N]
base=(60,50,1.5,0,10)
tot=lambda P: stt.mean(cache[P])
best=min(grid,key=tot)
print('current total stage miss/night',round(tot(base),1),' best in-sample',best,round(tot(best),1))
# leave one night out
lo=[]; lb=[]
for k in range(len(N)):
    bp=min(grid,key=lambda P: sum(v for j,v in enumerate(cache[P]) if j!=k))
    lo.append(cache[bp][k]); lb.append(cache[base][k])
print('LOO: chosen',round(stt.mean(lo),1),' current',round(stt.mean(lb),1))
for P in sorted(grid,key=tot)[:10]: print(P, round(tot(P),1))
mae=lambda P: [round(stt.mean(abs(err(nt,P)[1][k]) for nt in N),1) for k in range(4)]
bias=lambda P: [round(stt.mean(err(nt,P)[1][k] for nt in N),1) for k in range(4)]
print('current MAE',mae(base),'bias',bias(base)); print('best MAE',mae(best),'bias',bias(best))
