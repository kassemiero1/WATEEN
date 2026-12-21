import io,contextlib,sys,statistics as stt; sys.path.insert(0,'.')
with contextlib.redirect_stdout(io.StringIO()):
    from vitals import *
sl={round(s['on']):s for s in S}
def resp(night,st,minbeats=120,thr=2,half=3,block=10,agg=50):
    a=[x for x,k in zip(night,st) if k]
    rates=[];k=0
    while k+block<=len(a):
        rr=clean([v for x in a[k:k+block] for v in x['rr']]); k+=block
        if len(rr)<minbeats: continue
        d=[rr[i]-sum(rr[i-half:i+half+1])/(2*half+1) for i in range(half,len(rr)-half)]
        c=sum(1 for i in range(1,len(d)-1) if d[i]>d[i-1] and d[i]>=d[i+1] and d[i]>thr)
        r=c/max(0.1,sum(rr)/60000)
        if 6<=r<=30: rates.append(r)
    return pct(rates,agg)
for P in [dict(),dict(thr=1),dict(thr=3),dict(half=2),dict(half=4),dict(agg=60),dict(agg=40),dict(block=20)]:
    d=[]
    for o in out:
        w=o['c']['rr']; v=resp(o['night'],o['st'],**P)
        if v: d.append(v-w)
    print(P,'n',len(d),'MAE',round(stt.mean(abs(x) for x in d),2),'bias',round(stt.mean(d),2),'MAE after median shift',round(stt.mean(abs(x-stt.median(d)) for x in d),2))
