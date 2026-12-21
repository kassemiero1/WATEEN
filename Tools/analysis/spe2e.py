import json,csv,math,datetime as dt,statistics as s,sys
sys.path.insert(0,'s20')
ref=dt.datetime(2001,1,1,tzinfo=dt.timezone.utc); tz=dt.timezone(dt.timedelta(hours=3))
T=lambda x:(ref+dt.timedelta(seconds=x)).astimezone(tz)
ns=sorted(json.load(open('bk21/band/nights.json')),key=lambda n:n['outOfBed'])
W={r['Wake onset'][:10]:r for r in csv.DictReader(open('wh20/physiological_cycles.csv')) if r['Wake onset']}
NEED=dict(l.split() for l in open('s20/need_wateen.txt'))
naps=[(dt.datetime.fromtimestamp(a,tz),dt.datetime.fromtimestamp(b,tz)) for a,b in json.load(open('s20/naps_det.json'))]
def mask(a,b,m=None):
    m=m or [0]*1440; L=int(round((b-a).total_seconds()/60)); f=a.hour*60+a.minute
    for k in range(min(L,1440)): m[(f+k)%1440]=1
    return m
def ov(a,b):
    both=sum(1 for x,y in zip(a,b) if x and y); ei=sum(1 for x,y in zip(a,b) if x or y); return both/ei if ei else 0
M=[]
for i,n in enumerate(ns):
    m=mask(T(n['inBed']+60*n.get('latencyMinutes',0)),T(n['outOfBed']))
    before=T(ns[i-1]['outOfBed']) if i else T(n['inBed'])-dt.timedelta(days=1)
    for a,b in naps:
        if a>=before and b<=T(n['inBed']): m=mask(a,b,m)
    M.append(m)
rows=[]
for i,n in enumerate(ns):
    d=T(n['outOfBed']).strftime('%m-%d'); w=W.get('2026-'+d)
    if not w or d not in NEED or i==0: continue
    reg=100*sum(ov(M[i],M[j]) for j in range(max(0,i-4),i))/min(4,i)
    q=n['asleepMinutes']/float(NEED[d]); f=n['efficiency']*100
    rows.append(dict(d=d,q=q,c=reg,f=f,y=float(w['Sleep performance %']),wq=float(w['Asleep duration (min)'])/float(w['Sleep need (min)']),wc=float(w['Sleep consistency %'] or 0),wf=float(w['Sleep efficiency %'])))
wat=lambda q,c,f: 0.78*min(100,q*100/0.76)
rep=lambda q,c,f,fs=0: min(100,max(0,71/(1+math.exp(-8.35*(min(q,1)-0.449)))+0.19*c+0.37*(f+fs)-33.8))
fs=s.median(r['wf']-r['f'] for r in rows)
for nm,F in (('Wateen now',lambda r:wat(r['q'],r['c'],r['f'])),('repo shape',lambda r:rep(r['q'],r['c'],r['f'])),(f'repo shape, eff +{fs:.1f}',lambda r:rep(r['q'],r['c'],r['f'],fs))):
    e=[F(r)-r['y'] for r in rows]; print(f'{nm:24s} sleep-perf avg miss {s.mean(map(abs,e)):.2f} bias {s.mean(e):+.2f}')
for r in rows: print(r['d'],'WHOOP',int(r['y']),'now',round(wat(r['q'],r['c'],r['f'])),'repo',round(rep(r['q'],r['c'],r['f'],fs)),'| ratio',round(r['q'],2),round(r['wq'],2),'cons',round(r['c']),int(r['wc']),'eff',round(r['f']),int(r['wf']))
json.dump({r['d']:dict(now=wat(r['q'],r['c'],r['f']),repo=rep(r['q'],r['c'],r['f'],fs)) for r in rows},open('s20/sp_wateen.json','w'))
