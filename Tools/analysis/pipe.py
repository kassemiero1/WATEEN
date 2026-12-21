import sys,math,statistics as stt; sys.path.insert(0,'.')
from restage import *
def run(E,S,C,P=None,wake=10,verbose=False):
    cyc={round(c['on']):c for c in C}; rows=[]
    for s in S:
        if s['nap'] or s['on']<E[0]['t']+3600: continue
        e=[x for x in E if s['on']-8*3600<=x['t']<s['off']+2*3600]
        r=analyze(e,P,wake)
        if not r or abs(r['inbed']-s['on'])>3*3600: print('miss',dt.datetime.fromtimestamp(s['on'],TZ)); continue
        st=r['st']; night=r['night']; on=0
        for i in range(len(st)):
            if all(v for v in st[i:i+20]): on=i; break
        if on>10: st=st[on-10:]; night=night[on-10:]
        ns=restage(night,st)
        wl=[];w=0
        while w+10<=len(night):
            ix=[j for j in range(w,w+10) if st[j] in (1,2)]
            if len(ix)>=8:
                v=rmssd([x for j in ix for x in night[j]['rr']])
                if v: wl.append(math.log(v))
            w+=10
        hrv=math.exp(mean(wl)) if len(wl)>=3 else None
        asl=[x['bpm'] for x,k in zip(night,st) if k and x['bpm']]
        c=cyc.get(round(s['on']))
        o=dict(d=dt.datetime.fromtimestamp(s['on'],TZ).strftime('%m-%d'),s=s,c=c,night=night,st=st,ns=ns,
            start=(night[0]['t']-s['on'])/60,end=(night[-1]['t']+30-s['off'])/60,asleep=sum(1 for k in st if k)/2-s['asleep'],
            deep=ns.count(2)/2-s['deep'],rem=ns.count(3)/2-s['rem'],light=ns.count(1)/2-s['light'],
            hrv=(hrv-c['hrv']) if c and hrv else None,rhr=(pct(asl,50)-c['rhr']) if c else None)
        rows.append(o)
        if verbose: print(o['d'],' '.join(f"{k} {o[k]:+.1f}" for k in ('start','end','asleep','deep','rem','light','hrv','rhr') if o[k] is not None))
    return rows
def summary(rows,keys=('start','end','asleep','deep','rem','light','hrv','rhr')):
    return ' | '.join(f"{k} {stt.mean(abs(o[k]) for o in rows if o[k] is not None):.1f}/{stt.mean(o[k] for o in rows if o[k] is not None):+.1f}" for k in keys)
if __name__=='__main__':
    E=epochs(); S,C=whoop()
    R=run(E,S,C,verbose=True); print('n',len(R)); print(summary(R))
