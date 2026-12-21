import sys,math; sys.path.insert(0,'.')
from lib import *
MT=0.03
def still(x):
    if x['motion'] is not None: return x['motion'] in (1,2)
    if x['mv'] is not None: return x['mv']<MT
    return x['steps']==0
def stage(night, medianHR, P=None):
    P=P or {}
    threshold=medianHR+2
    def bridges(x): return x['motion']==3 and x['mv'] is not None and x['mv']<MT and (x['bpm'] or medianHR)<=threshold
    hrs=[x['bpm'] for x in night if x['bpm']]
    p30=pct(hrs,30); nm=pct(hrs,50)
    er=[rmssd(x['rr']) for x in night]
    rmed=pct([v for v in er if v],50)
    n=len(night)
    sh=[]; sl=[]; sw=[]
    for i in range(n):
        lo=max(0,i-5); hi=min(n-1,i+5)
        w=[x['bpm'] for x in night[lo:hi+1] if x['bpm']]
        sh.append(mean(w) if w else nm); sw.append(sd(w) or 0)
        r=[math.log(v) for v in er[lo:hi+1] if v and v>0]
        sl.append(mean(r) if r else None)
    de=pct(sh,40); dl=pct(sh,30)
    vc=pct([v for v in sl if v is not None],P.get('vp',60)); cc=pct(sh,P.get('cp',50))
    remsw=P.get('remsw',1.5); remhr=P.get('remhr',0)
    st=[]
    for i,x in enumerate(night):
        hr=x['bpm'] or nm
        if not (still(x) or bridges(x)) or hr>nm+10: st.append(0); continue
        f=i/n
        if sl[i] is not None and vc is not None:
            if sl[i]>=vc and sh[i]<cc: st.append(2); continue
        else:
            low= er[i] is not None and rmed is not None and er[i]<0.6*rmed
            if sh[i]<(de if f<0.6 else dl) and sw[i]<6 and not low: st.append(2); continue
        if hr>nm+remhr and sw[i]>=remsw and i>120: st.append(3); continue
        st.append(1)
    for i in range(1,len(st)-1):
        if st[i-1]==st[i+1] and st[i]!=st[i-1]: st[i]=st[i-1]
    return st
