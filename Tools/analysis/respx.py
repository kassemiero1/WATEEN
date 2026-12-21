import io,contextlib,sys,statistics as stt,math,json; sys.path.insert(0,'.')
import numpy as np
with contextlib.redirect_stdout(io.StringIO()):
    from vitals import *
def peaks(rr,half=3,thr=2):
    d=[rr[i]-sum(rr[i-half:i+half+1])/(2*half+1) for i in range(half,len(rr)-half)]
    c=sum(1 for i in range(1,len(d)-1) if d[i]>d[i-1] and d[i]>=d[i+1] and d[i]>thr)
    return c/max(0.1,sum(rr)/60000)
def spec(rr,lo=0.13,hi=0.5,fs=4.0):
    t=np.cumsum(rr)/1000.0; x=np.array(rr,float)
    tt=np.arange(t[0],t[-1],1/fs)
    if len(tt)<64: return None
    y=np.interp(tt,t,x); y=y-np.polyval(np.polyfit(tt,y,2),tt)
    y=y*np.hanning(len(y)); n=4096
    P=np.abs(np.fft.rfft(y,n))**2; f=np.fft.rfftfreq(n,1/fs)
    m=(f>=lo)&(f<=hi)
    if not m.any(): return None
    i=np.argmax(np.where(m,P,0))
    # parabolic refine
    if 0<i<len(P)-1:
        a,b,c=P[i-1],P[i],P[i+1]; den=a-2*b+c; off=0.5*(a-c)/den if den else 0
    else: off=0
    fr=(i+off)*fs/n
    sharp=P[i]/max(1e-9,P[m].sum())
    return fr*60,sharp
def est(night,st,keep=lambda k:k!=0,block=10,method='peaks',agg=50,minq=0):
    a=[x for x,k in zip(night,st) if keep(k)]
    rates=[];k=0
    while k+block<=len(a):
        rr=clean([v for x in a[k:k+block] for v in x['rr']]); k+=block
        if len(rr)<120: continue
        if method=='peaks': r=peaks(rr); q=1
        else:
            o=spec(rr)
            if not o: continue
            r,q=o
        if 6<=r<=30 and q>=minq: rates.append(r)
    if len(rates)<3: return None
    if agg=='tmean':
        s=sorted(rates); c=len(s)//5; s=s[c:len(s)-c] or s; return sum(s)/len(s)
    return pct(rates,agg)
nrem=lambda k:k in (1,2); deep=lambda k:k==2; asl=lambda k:k!=0
V={
 'now (peaks, all asleep)':dict(),
 'peaks non-REM':dict(keep=nrem),
 'peaks deep':dict(keep=deep),
 'peaks tmean':dict(agg='tmean'),
 'spectral all':dict(method='spec'),
 'spectral non-REM':dict(method='spec',keep=nrem),
 'spectral deep':dict(method='spec',keep=deep),
 'spectral q.3':dict(method='spec',minq=0.3),
 'spectral q.5':dict(method='spec',minq=0.5),
 'spectral nonREM q.3':dict(method='spec',keep=nrem,minq=0.3),
 'spectral 2.5min':dict(method='spec',block=5),
 'spectral 10min':dict(method='spec',block=20),
 'spectral deep q.3':dict(method='spec',keep=deep,minq=0.3),
}
res={}
for name,P in V.items():
    d=[];vals={}
    for o in out:
        v=est(o['night'],o['st'],**P)
        if v is None: continue
        vals[o['d']]=v; d.append(v-o['c']['rr'])
    md=stt.median(d)
    res[name]=vals
    print(f"{name:24s} n{len(d):2d} bias {stt.mean(d):+.2f}  spread-miss {stt.mean(abs(x-md) for x in d):.3f}  worst {max(abs(x-md) for x in d):.2f}")
json.dump(res,open('resp_variants.json','w'))
print(' '.join(o['d'] for o in out)); print(' '.join(f"{o['c']['rr']:5.1f}" for o in out))
