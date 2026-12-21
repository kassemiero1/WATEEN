import json,csv,datetime as dt,math,numpy as np
S=(__import__('os').environ.get('WATEEN_DATA','data').rstrip('/')+'/')
ref=dt.datetime(2001,1,1,tzinfo=dt.timezone.utc); tz=dt.timezone(dt.timedelta(hours=3))
T=lambda x:(ref+dt.timedelta(seconds=x)).astimezone(tz)
P=lambda s:dt.datetime.strptime(s,'%Y-%m-%d %H:%M:%S').replace(tzinfo=tz)
ns=sorted(json.load(open(S+'bk21/band/nights.json')),key=lambda n:n['outOfBed'])
WS=list(csv.DictReader(open(S+'wh20/sleeps.csv'))); mains=[r for r in WS if r['Nap']=='false']
import json as _j
naps=[(dt.datetime.fromtimestamp(a,tz),dt.datetime.fromtimestamp(b,tz)) for a,b in _j.load(open('naps_det.json'))] if __import__('os').environ.get('DET') else [(P(r['Sleep onset']),P(r['Wake onset'])) for r in WS if r['Nap']=='true']
cyc={r['Cycle start time'][:10]:r for r in csv.DictReader(open(S+'wh20/physiological_cycles.csv'))}
days={T(d['day']).date():d for d in json.load(open(S+'bk21/band/days.json'))}
base=7.75
import sys
NAPCHAIN=len(sys.argv)>1
sh=lambda s:0.967*math.exp(0.2486*min(21,max(0,s)))/60
def strain_of(d,src):
    if src=='whoop':
        r=cyc.get(d.isoformat()); return float(r['Day Strain']) if r and r['Day Strain'] else None
    x=days.get(d); return x and x.get('strain')
def need(i,src):
    n=ns[i]; inBed=T(n['inBed'])
    before=[p for p in ns[:i] if T(p['outOfBed'])<=inBed]
    prev=before[-1] if before and (inBed-T(before[-1]['outOfBed'])).total_seconds()<30*3600 else None
    dayBefore=(T(n['outOfBed'])-dt.timedelta(days=1)).date()
    s=strain_of(dayBefore,src); sp=sh(s) if s else 0
    debt=0
    if prev:
        chain=before[-4:]; pw=T(before[-5]['outOfBed']) if len(before)>4 else None
        for c in chain:
            sd=(pw or T(c['inBed'])-dt.timedelta(hours=12)).date(); st=strain_of(sd,src); spart=sh(st) if st else 0
            ci=ns.index(c); pv=ns[ci-1] if ci>0 else None
            f2=(T(pv['outOfBed']) if pv else T(c['inBed'])-dt.timedelta(hours=16))+dt.timedelta(minutes=30)
            cn=sum((e-s).total_seconds()/60 for s,e in naps if s>=f2 and e<=T(c['inBed'])) if NAPCHAIN else 0
            nd=max(base-99,base+spart+debt-cn/60); debt=min(127/60,0.8*max(0,nd-c['asleepMinutes']/60)); pw=T(c['outOfBed'])
    raw=round((base+sp+debt)*60)/60
    frm=(T(prev['outOfBed']) if prev else inBed-dt.timedelta(hours=16))+dt.timedelta(minutes=30)
    napm=sum((e-s).total_seconds()/60 for s,e in naps if s>=frm and e<=inBed)
    return max(base-99,raw-napm/60)*60, sp*60, debt*60, napm
E=[]
for i,n in enumerate(ns):
    if n.get('source'): continue
    wk=T(n['outOfBed']); r=[r for r in mains if abs((P(r['Wake onset'])-wk).total_seconds())<3600]
    if not r: continue
    r=r[0]
    a=need(i,'wateen'); b=need(i,'whoop')
    E.append((a[0]-float(r['Sleep need (min)']),b[0]-float(r['Sleep need (min)'])))
    print(wk.strftime('%m-%d'),'WHOOP need',r['Sleep need (min)'],'debt',r['Sleep debt (min)'],'| Wateen (its strain)',round(a[0]),'strain',round(a[1]),'debt',round(a[2]),'nap',round(a[3]),'| with WHOOP strain',round(b[0]))

E=np.array(E); print('need miss min (own strain / WHOOP strain): MAE',np.abs(E).mean(0).round(1),'mean',E.mean(0).round(1))
