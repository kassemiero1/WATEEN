import sys,statistics as stt,math; sys.path.insert(0,'.')
from full import *
E=epochs(); S,C=whoop()
cyc={round(c['on']):c for c in C}
out=[]
for s in S:
    if s['nap'] or s['on']<E[0]['t']+3600: continue
    c=cyc.get(round(s['on']))
    if not c: continue
    e=[x for x in E if s['on']-8*3600<=x['t']<s['off']+2*3600]
    r=analyze(e)
    if not r or abs(r['inbed']-s['on'])>3*3600: continue
    st=r['st']; night=r['night']
    rr=[v for x,k in zip(night,st) if k in (1,2) for v in x['rr']]
    hrv=rmssd(rr)
    asl=[x['bpm'] for x,k in zip(night,st) if k and x['bpm'] and 30<=x['bpm']<=220]
    rhr=pct(asl,50)
    tm=[x['temp'] for x in night if x['temp'] is not None]
    out.append(dict(d=dt.datetime.fromtimestamp(s['on'],TZ).strftime('%m-%d'),hrv=hrv,whrv=c['hrv'],rhr=rhr,wrhr=c['rhr'],temp=mean(tm),wtemp=c['temp'],night=night,st=st,c=c))
for o in out: print(o['d'],'HRV',round(o['hrv'],1),o['whrv'],'RHR',round(o['rhr'],1),o['wrhr'],'temp',round(o['temp'],2),o['wtemp'])
for k in ('hrv','rhr','temp'):
    d=[o[k]-o['w'+k] for o in out]; print(k,'MAE',round(stt.mean(abs(x) for x in d),2),'bias',round(stt.mean(d),2))
