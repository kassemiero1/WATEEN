"""Python copy of SleepAnalyzer.analyze (Sleep.kt), checked against the app's own output."""
import numpy as np, pickle, os, math
from math import floor
import os; S=os.environ['DATA']+'/'
AW,LI,DE,RE=0,1,2,3
def rnd(x): return int(math.floor(x+.5))
def pct(x,p):
    x=[v for v in x if v is not None and v==v]
    if not x: return None
    s=sorted(x); return s[min(len(s)-1,max(0,rnd(p/100*(len(s)-1))))]
def clean(rr):
    o=[]
    for v in rr:
        if not 300<=v<=2000: continue
        if o and abs(v-o[-1])/o[-1]>.2: continue
        o.append(v)
    return o
def rmssd(rr):
    c=clean(rr)
    if len(c)<20: return None
    c=np.array(c); return float(np.sqrt((np.diff(c)**2).sum()/(len(c)-1)))
class E: __slots__=('t','bpm','rr','mv','motion','temp','step','hr','sec')
def build(a,b,R,B):
    T=R[:,0]; i,j=np.searchsorted(T,[a,b+1e-6]); q=R[i:j]; k=np.floor(q[:,0]/30)*30; out=[]
    st=np.r_[0,np.nonzero(np.diff(k))[0]+1,len(k)] if len(k) else [0]
    for u,v in zip(st[:-1],st[1:]):
        g=q[u:v]; e=E(); e.t=k[u]; h=g[~np.isnan(g[:,1]),1]; e.hr=h; e.bpm=float(h.mean()) if len(h) else None
        m=g[~np.isnan(g[:,5]),5]; e.mv=float(m.mean()) if len(m) else None
        f=g[~np.isnan(g[:,4]),4]; e.motion=None
        if len(f): w,c=np.unique(f,return_counts=True); top=[x for x in w if c[list(w).index(x)]==c.max()]; e.motion=int(next(x for x in f if x in top))
        t=g[~np.isnan(g[:,6]),6]; e.temp=float(t.mean()) if len(t) else None; e.step=0; e.sec=g[:,0]
        e.rr=[z for s in g[:,0] for z in B.get(int(s),())]; out.append(e)
    return out
def win(x,i): return x[max(0,i-5):i+6]
def mean(x): x=[v for v in x if v is not None]; return sum(x)/len(x) if x else None
def sd(x): x=[v for v in x if v is not None]; return float(np.std(x,ddof=1)) if len(x)>1 else None
def last_wake(st,tail=40,awake=30):
    end=len(st)
    while end>0:
        i=end;fr=to=-1
        while i>0:
            if st[i-1]!=AW: i-=1; continue
            k=i
            while k>0 and st[k-1]==AW: k-=1
            if i-k>=awake: fr,to=k,i; break
            i=k
        if fr<=0 or end-to>=tail: break
        end=fr
    return end
def analyze(e,minH=3.,opt={}):
    if len(e)<int(minH*120): return None
    hrs=[x.bpm for x in e if x.bpm is not None]; medHR=pct(hrs,50)
    if medHR is None: return None
    still=lambda x:(x.motion in(1,2)) if x.motion is not None else (x.mv<.03 if x.mv is not None else True)
    live=all(x.motion is None and x.mv is None for x in e); thr=pct(hrs,60) if live else medHR+2
    b_=lambda x:x.bpm if x.bpm is not None else medHR
    sleepy=lambda x:still(x) and b_(x)<=thr
    bridges=lambda x:x.motion==3 and x.mv is not None and x.mv<.03 and b_(x)<=thr
    best=None;rs=-1;gap=0;ls=-1;br=False;sa=0
    def close():
        nonlocal best
        if best is None or ls-rs>best[1]-best[0]: best=(rs,ls)
    for i,x in enumerate(e):
        if i>0 and x.t-e[i-1].t>1200 and rs>=0 and ls>=rs: close(); rs=-1;gap=0;br=False
        if sleepy(x):
            if rs<0: rs=i
            gap=0
            if br:
                sa+=1
                if sa>=20: br=False; ls=i
            else: ls=i
        elif rs>=0 and bridges(x):
            gap=0
            if not br: br=True;sa=0
        elif rs>=0:
            gap+=1
            if gap>40: close(); rs=-1;gap=0;br=False
    if rs>=0 and ls>=rs: close()
    if best is None: return None
    p0,p1=best
    if (p1-p0+1)/120<minH: return None
    early=0
    if minH>=3 and not live:
        f=first(e,p0,opt)
        if f is not None: early=p0-f
    night=e[p0-early:p1+1]; em=pct([x.bpm for x in night[:early]],50)
    nh=[x.bpm for x in night]; p30=pct(nh,30) or medHR; nm=pct(nh,50) or medHR
    er=[rmssd(x.rr) for x in night]; rm=pct(er,50)
    sh=[mean(win(nh,i)) for i in range(len(nh))]; sh=[nm if v is None else v for v in sh]
    de,dl=pct(sh,40),pct(sh,30); ln=[None if v is None or v<=0 else math.log(v) for v in er]; sl=[mean(win(ln,i)) for i in range(len(ln))]
    vc=pct(sl,60); cc=pct(sh,50); up=opt.get('up',10); st=[]; aw=[]
    for i,x in enumerate(night):
        hr=x.bpm if x.bpm is not None else nm
        base=((em if i<early else None) or nm)
        if 'm' in opt: aw.append((x.mv>opt['m'] and hr>base+opt['k']) or hr>base+opt['u2'] if x.mv is not None else (not(still(x) or bridges(x)) or hr>base+up))
        if not(still(x) or bridges(x)) or hr>base+up: st.append(AW); continue
        sw=sd(win(nh,i)) or 0
        if sl[i] is not None and vc is not None:
            if sl[i]>=vc and sh[i]<cc: st.append(DE); continue
        else:
            low=er[i] is not None and rm is not None and er[i]<.6*rm
            if sh[i]<(de if i/len(night)<.6 else dl) and sw<6 and not low: st.append(DE); continue
        st.append(RE if hr>nm and sw>=1.5 and i>120 else LI)
    for i in range(1,len(st)-1):
        if st[i-1]==st[i+1]!=st[i] and not(opt.get('keep') and AW in(st[i],st[i-1])): st[i]=st[i-1]
    old=st
    if 'm' in opt:
        if not opt.get('keep'):
            for i in range(1,len(aw)-1):
                if aw[i-1]==aw[i+1]!=aw[i]: aw[i]=aw[i-1]
        st=[AW if w else (LI if o==AW else o) for w,o in zip(aw,old)]
    end=last_wake(st if opt.get('ends',1) else old); st=st[:end];old=old[:end];night=night[:end]
    ref=st if opt.get('ends',1) else old
    f=next((i for i in range(len(st)-19) if all(s!=AW for s in ref[i:i+20])),None)
    if f is not None and f>10: st=st[f-10:];old=old[f-10:];night=night[f-10:]
    onset=next((i for i in range(len(st)) if all(s!=AW for s in st[i:i+20])),0)
    return dict(night=night,st=st,old=old,onset=onset,asleep=sum(s!=AW for s in st)/2,inb=night[0].t,out=night[-1].t+30,fell=night[0].t+onset*30)
def first(e,i,opt):
    fr=max(0,i-480)
    if i-fr<90: return None
    part=e[fr:i]; n=analyze(part,.5,opt)
    if n is None or n['asleep']<45 or e[i].t-n['out']>1200: return None
    en=next((k for k,x in enumerate(part) if x.t>=n['out']),-1)
    if en>=0 and len(part)-en>40: return None
    k=next((k for k,x in enumerate(part) if x.t>=n['inb']),None); return None if k is None else k+fr
def hrv(n):
    w=[]; N,st=n['night'],n['old']
    for a in range(0,len(N)-9,10):
        ix=[i for i in range(a,a+10) if st[i] in(LI,DE)]
        if len(ix)>=8:
            r=rmssd([g for i in ix for g in N[i].rr])
            if r: w.append(math.log(r))
    return math.exp(sum(w)/len(w)) if len(w)>=3 else None
def rhr(n):
    a=[x.bpm for x,s in zip(n['night'],n['old']) if s!=AW and x.bpm is not None]
    return pct(a,50) if len(a)>=120 else None
if __name__=='__main__':
    d=pickle.load(open('d.pkl','rb')); R=np.load(S+'trial/raw.npy'); B={}
    for l in open(S+'trial/beats.csv'):
        a,b,c=l.rstrip('\n').split(',')
        if c: B[int(a)]=[float(z) for z in c.split()]
    rows=[l.strip().split(',') for l in open(S+'trial/baseline.csv')]
    K={float(r[1]):[float(v) if v!='null' else np.nan for v in r[2:]] for r in rows if r[0]=='N'}
    ep={}
    for i,x in enumerate(d):
        if x['cov']<.9: continue
        ep[i]=build(x['a']-(5*3600 if not x['nap'] else 1800),x['b']+(5400 if not x['nap'] else 1800),R,B)
    pickle.dump({i:[(e.t,e.bpm,e.rr,e.mv,e.motion,e.temp) for e in v] for i,v in ep.items()},open('ep.pkl','wb'))
    bad=0
    for i,x in enumerate(d):
        if x['nap'] or x['b'] not in K or i not in ep: continue
        n=analyze(ep[i]); c,on,off,a,l,de,re_,aw,eff,hv,rh,br,sk=K[x['b']]
        e=(n['fell']-on,n['out']-off,n['asleep']-a,hrv(n)-hv,rhr(n)-rh)
        if any(abs(v)>1e-6 for v in e): bad+=1; print(x['day'],e)
    print('nights that differ from the app:',bad)
