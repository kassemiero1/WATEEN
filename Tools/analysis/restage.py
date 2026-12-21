import sys,math,statistics as stt; sys.path.insert(0,'.')
from full import *
DA,DB,RA,RB=47,0.235,-28,0.319
def restage(night,st):
    n=len(night); idx=[i for i in range(n) if st[i]!=0]
    A=len(idx)/2
    dT=int(round(2*min(A,max(0,DA+DB*A)))); rT=int(round(2*min(A-dT/2,max(0,RA+RB*A))))
    hr=[x['bpm'] for x in night if x['bpm']]; nm=pct(hr,50)
    er=[rmssd(x['rr']) for x in night]
    sh=[];sl=[];sw=[]
    for i in range(n):
        lo=max(0,i-5); hi=min(n-1,i+5)
        w=[x['bpm'] for x in night[lo:hi+1] if x['bpm']]
        sh.append(mean(w) if w else nm); sw.append(sd(w) or 0)
        r=[math.log(v) for v in er[lo:hi+1] if v and v>0]; sl.append(mean(r) if r else None)
    def z(v,pop):
        m=mean(pop); s=sd(pop) or 1; return (v-m)/s
    shp=[sh[i] for i in idx]; slp=[sl[i] for i in idx if sl[i] is not None]; swp=[sw[i] for i in idx]
    def deep(i):
        f=i/n; v=-z(sh[i],shp)-f
        if sl[i] is not None and len(slp)>10: v+=z(sl[i],slp)
        return v
    def remsc(i):
        f=i/n; return z(night[i]['bpm'] or nm,[night[j]['bpm'] or nm for j in idx])+z(sw[i],swp)+f-(3 if i<=120 else 0)
    out=[0]*n
    for i in idx: out[i]=1
    for i in sorted(idx,key=deep,reverse=True)[:dT]: out[i]=2
    rest=[i for i in idx if out[i]==1]
    for i in sorted(rest,key=remsc,reverse=True)[:rT]: out[i]=3
    for i in range(1,n-1):
        if out[i-1]==out[i+1] and out[i]!=out[i-1] and out[i]!=0 and out[i-1]!=0: out[i]=out[i-1]
    return out
if __name__=='__main__':
    E=epochs(); S,C=whoop(); cyc={round(c['on']):c for c in C}
    rows=[]
    for s in S:
        if s['nap'] or s['on']<E[0]['t']+3600: continue
        e=[x for x in E if s['on']-8*3600<=x['t']<s['off']+2*3600]
        r=analyze(e)
        if not r or abs(r['inbed']-s['on'])>3*3600: continue
        st=r['st']; night=r['night']; on=0
        for i in range(len(st)):
            if all(v for v in st[i:i+20]): on=i; break
        cut=max(0,on-10); st=st[cut:]; night=night[cut:]
        ns=restage(night,st)
        def hrv(stg):
            wl=[];w=0
            while w+10<=len(night):
                ix=[j for j in range(w,w+10) if stg[j] in (1,2)]
                if len(ix)>=8:
                    v=rmssd([x for j in ix for x in night[j]['rr']])
                    if v: wl.append(math.log(v))
                w+=10
            return math.exp(mean(wl)) if len(wl)>=3 else None
        c=cyc.get(round(s['on']))
        rows.append(dict(d=dt.datetime.fromtimestamp(s['on'],TZ).strftime('%m-%d'),s=s,old=[st.count(k)/2 for k in (2,3,1)],new=[ns.count(k)/2 for k in (2,3,1)],hold=hrv(st),hnew=hrv(ns),wh=c['hrv'] if c else None,ns=ns))
    for o in rows: print(o['d'],'whoop D/R/L',o['s']['deep'],o['s']['rem'],o['s']['light'],' old',o['old'],' new',o['new'],' hrv',o['wh'],round(o['hold'],1),round(o['hnew'],1))
    for j,k in enumerate(('deep','rem','light')):
        print(k,'old MAE',round(stt.mean(abs(o['old'][j]-o['s'][k]) for o in rows),1),'new MAE',round(stt.mean(abs(o['new'][j]-o['s'][k]) for o in rows),1))
    print('HRV old',round(stt.mean(abs(o['hold']-o['wh']) for o in rows),2),'new',round(stt.mean(abs(o['hnew']-o['wh']) for o in rows),2))
