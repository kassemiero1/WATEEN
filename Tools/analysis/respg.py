import io,contextlib,sys,statistics as stt,itertools,json; sys.path.insert(0,'.')
with contextlib.redirect_stdout(io.StringIO()):
    from vitals import *
def est(night,st,half=3,thr=2,agg=50,block=10,rel=None):
    a=[x for x,k in zip(night,st) if k]
    rates=[];k=0
    while k+block<=len(a):
        rr=clean([v for x in a[k:k+block] for v in x['rr']]); k+=block
        if len(rr)<120: continue
        d=[rr[i]-sum(rr[i-half:i+half+1])/(2*half+1) for i in range(half,len(rr)-half)]
        t=thr if rel is None else rel*stt.pstdev(d)
        c=sum(1 for i in range(1,len(d)-1) if d[i]>d[i-1] and d[i]>=d[i+1] and d[i]>t)
        r=c/max(0.1,sum(rr)/60000)
        if 6<=r<=30: rates.append(r)
    return pct(rates,agg) if rates else None
if __name__=='__main__':
    def score(P,nights):
        d=[est(o['night'],o['st'],**P)-o['c']['rr'] for o in nights]
        md=stt.median(d); return stt.mean(abs(x-md) for x in d),md
    G=[dict(half=h,thr=t,agg=a,block=b) for h in (2,3,4) for t in (0,1,2,3) for a in (40,50,60) for b in (10,20)]
    G+=[dict(half=h,rel=r,agg=a) for h in (2,3) for r in (0.2,0.4,0.6,0.8) for a in (40,50,60)]
    S={json.dumps(P):score(P,out) for P in G}
    for k,v in sorted(S.items(),key=lambda kv:kv[1][0])[:12]: print(f"{v[0]:.3f} shift {v[1]:+.2f} {k}")
    print('now',S[json.dumps(dict(half=3,thr=2,agg=50,block=10))])
    # held-out: pick best params without night k, measure night k (with median shift from other nights)
    e=[];e0=[]
    for k in range(len(out)):
        tr=out[:k]+out[k+1:]
        best=min(G,key=lambda P:score(P,tr)[0]); md=score(best,tr)[1]
        e.append(abs(est(out[k]['night'],out[k]['st'],**best)-out[k]['c']['rr']-md))
        P0=dict(half=3,thr=2,agg=50,block=10); md0=score(P0,tr)[1]
        e0.append(abs(est(out[k]['night'],out[k]['st'],**P0)-out[k]['c']['rr']-md0))
    print('held-out: tuned',round(stt.mean(e),3),' now',round(stt.mean(e0),3))
