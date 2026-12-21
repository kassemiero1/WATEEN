import sys,statistics as stt; sys.path.insert(0,'.')
from stage import *
def lastwake(st,tail=30,aw=30):
    end=len(st)
    while end>0:
        i=end; found=None
        while i>0:
            if st[i-1]!=0: i-=1; continue
            k=i
            while k>0 and st[k-1]==0: k-=1
            if i-k>=aw: found=(k,i); break
            i=k
        if not found or found[0]<=0 or end-found[1]>=tail: break
        end=found[0]
    return end
MINH=3
def analyze(e,P=None,wake=10):
    if len(e)<360: return None
    med=pct([x['bpm'] for x in e if x['bpm']],50); th=med+2
    def sleepy(x): return still(x) and (x['bpm'] or med)<=th
    def bridges(x): return x['motion']==3 and x['mv'] is not None and x['mv']<MT and (x['bpm'] or med)<=th
    best=None; rs=None; gap=0; last=-1; bridged=False; after=0
    def cand(s,l):
        nonlocal best
        r=(s,l+1)
        if best is None or r[1]-r[0]>best[1]-best[0]: best=r
    for i in range(len(e)):
        if i>0 and e[i]['t']-e[i-1]['t']>1200 and rs is not None and last>=rs:
            cand(rs,last); rs=None; gap=0; bridged=False
        if sleepy(e[i]):
            if rs is None: rs=i
            gap=0
            if bridged:
                after+=1
                if after>=20: bridged=False; last=i
            else: last=i
        elif rs is not None and bridges(e[i]):
            gap=0
            if not bridged: bridged=True; after=0
        elif rs is not None:
            gap+=1
            if gap>40: cand(rs,last); rs=None; gap=0; bridged=False
    if rs is not None and last>=rs: cand(rs,last)
    if best is None or (best[1]-best[0])/120<MINH: return None
    night=e[best[0]:best[1]]
    P=dict(P or {})
    st=stage2(night,med,P,wake)
    end=lastwake(st); st=st[:end]; night=night[:end]
    return dict(inbed=night[0]['t'],out=night[-1]['t']+30,st=st,night=night)
def stage2(night,med,P,wake):
    import stage as S
    # copy of stage with wake threshold
    th=med+2
    def bridges(x): return x['motion']==3 and x['mv'] is not None and x['mv']<MT and (x['bpm'] or med)<=th
    hrs=[x['bpm'] for x in night if x['bpm']]; nm=pct(hrs,50)
    er=[rmssd(x['rr']) for x in night]; rmed=pct([v for v in er if v],50); n=len(night)
    sh=[];sw=[];sl=[]
    for i in range(n):
        lo=max(0,i-5); hi=min(n-1,i+5)
        w=[x['bpm'] for x in night[lo:hi+1] if x['bpm']]
        sh.append(mean(w) if w else nm); sw.append(sd(w) or 0)
        r=[math.log(v) for v in er[lo:hi+1] if v and v>0]; sl.append(mean(r) if r else None)
    de=pct(sh,40); dl=pct(sh,30)
    vc=pct([v for v in sl if v is not None],P.get('vp',60)); cc=pct(sh,P.get('cp',50))
    out=[]
    for i,x in enumerate(night):
        hr=x['bpm'] or nm
        if not (still(x) or bridges(x)) or hr>nm+wake: out.append(0); continue
        f=i/n
        if sl[i] is not None and vc is not None:
            if sl[i]>=vc and sh[i]<cc: out.append(2); continue
        else:
            low=er[i] is not None and rmed and er[i]<0.6*rmed
            if sh[i]<(de if f<0.6 else dl) and sw[i]<6 and not low: out.append(2); continue
        if hr>nm and sw[i]>=1.5 and i>120: out.append(3); continue
        out.append(1)
    for i in range(1,len(out)-1):
        if out[i-1]==out[i+1] and out[i]!=out[i-1]: out[i]=out[i-1]
    return out
if __name__=='__main__':
    E=epochs(); S,C=whoop()
    for label,P,wake in (('current',{},10),('new',{'cp':60},12)):
        rows=[]
        for s in S:
            if s['nap'] or s['on']<E[0]['t']+3600: continue
            e=[x for x in E if s['on']-8*3600<=x['t']<s['off']+2*3600]
            r=analyze(e,P,wake)
            if not r or abs(r['inbed']-s['on'])>3*3600: print('miss',s['on']); continue
            st=r['st']; asl=sum(1 for v in st if v)/2
            rows.append((asl-s['asleep'],(r['inbed']-s['on'])/60,(r['out']-s['off'])/60, st.count(2)/2-s['deep'], st.count(3)/2-s['rem'], st.count(1)/2-s['light']))
        k=['asleep','start','end','deep','rem','light']
        print(label, 'n',len(rows), ' '.join(f"{k[j]} MAE {stt.mean(abs(r[j]) for r in rows):.1f} bias {stt.mean(r[j] for r in rows):+.1f}" for j in range(6)))
