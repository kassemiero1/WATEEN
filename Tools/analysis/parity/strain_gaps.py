# Day strain when part of the day is missing. How far low, and which fill is honest? Local data, averages printed.
import os
import csv,numpy as np,datetime as D,json
S=os.environ['DATA']+'/'; Z=int(os.environ['ZONE_SECONDS'])
P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-Z
R=np.load(S+'trial/raw.npy'); T,H=R[:,0],R[:,1]; ok=~np.isnan(H); T=T[ok];H=H[ok]
m=(T//60).astype(int); u,i=np.unique(m,return_index=True); hr=np.add.reduceat(H,i)/np.diff(np.append(i,len(H))); M=dict(zip(u,hr))
C=sorted(csv.DictReader(open(S+'wh/physiological_cycles.csv')),key=lambda c:c['Cycle start time'])
rows=[l.split(',') for l in open(S+'trial/base456.csv').read().split()]; own={float(r[0]):r for r in rows if r[0][0] not in 'WCN'}
nights=sorted((k,float(r[7])) for k,r in own.items() if r[7]!='null')
sl=[(P(x['Sleep onset']),P(x['Wake onset'])) for x in csv.DictReader(open(S+'wh/sleeps.csv'))]
MAX=float(os.environ['MAXHR'])
def usual(t): v=[r for k,r in nights if k<t][-30:]; return np.mean(v) if len(v)>=3 else np.mean([r for k,r in nights][:5])
def load(h,rest): x=(h-rest)/(MAX-rest); return np.where(x>=.31,np.exp(4*(x-.5)),0)
def strain(L):
    a=3.39+5.46*np.log(1+.027*L); K=(np.exp((5.42-3.39)/5.46)-1)/.027
    return min(21,a) if L>=K else 5.42*(L/K)**.5 if L>0 else 0
days=[]
for a,b in zip(C,C[1:]):
    if not a['Day Strain']: continue
    s,e=P(a['Cycle start time']),P(b['Cycle start time']); k=np.arange(int(s//60),int(e//60)); h=np.array([M.get(x,np.nan) for x in k])
    asleep=np.zeros(len(k),bool)
    for p,q in sl: asleep|=(k*60>=p-60)&(k*60<q)
    kn=asleep.copy()
    for p,q in sl:
        z=(k*60>=p-60)&(k*60<q)
        if z.sum() and np.isnan(h[z]).mean()>.5: kn&=~z
    days.append(dict(kn=kn,d=a['Cycle start time'][5:10],w=float(a['Day Strain']),h=h,sl=asleep,r=usual(s+4e4),hrs=(e-s)/3600,avg=float(a['Average HR (bpm)'])))
full=[d for d in days if np.isnan(d['h']).mean()<=.1 and d['hrs']<30]; part=[d for d in days if .1<np.isnan(d['h']).mean()<.6]
def score(d,h,mode,rate):
    l=load(np.nan_to_num(h,nan=0),d['r']); g=np.isnan(h); L=l[~g].sum(); aw=~d['sl']
    if mode=='same day': L+=(l[~g&aw].mean() if (~g&aw).sum()>60 else rate)*(g&aw).sum()
    if mode=='usual': L+=rate*(g&aw).sum()
    if mode=='median': L+=rate*(g&aw).sum()
    return strain(L)
def rates(excl):
    v=[load(np.nan_to_num(x['h'],nan=0),x['r'])[~np.isnan(x['h'])&~x['sl']].mean() for x in full if x is not excl]; return np.mean(v),np.median(v)

# Sleep inside a gap is unknown to Wateen, so a gap counts as awake time unless Wateen itself saw the sleep.
def sc(d,h,kk,rate):
    l=load(np.nan_to_num(h,nan=0),d['r']); g=np.isnan(h); aw=~d['kn']; seen=(~g&aw)
    r=(l[seen].sum()+kk*rate)/(seen.sum()+kk) if kk<1e9 else rate
    return strain(l[~g].sum()+r*(g&aw).sum())
def rate(ex): return np.median([load(np.nan_to_num(x['h'],nan=0),x['r'])[~np.isnan(x['h'])&~x['kn']].mean() for x in full if x is not ex])
rng=np.random.default_rng(1); sh=[np.isnan(d['h']) for d in part]
best=None
for kk in(0,60,120,240,480,960,1e9):
    o=[]
    for d in full:
        base=strain(load(np.nan_to_num(d['h'],nan=0),d['r']).sum())
        for g in sh:
            for off in(0,240,480,720):
                h=np.where(np.roll(np.resize(g,len(d['h'])),off),np.nan,d['h']); o.append(sc(d,h,kk,rate(d))-d['w'])
    m=np.mean(np.abs(o)); print('DEV simulated gaps, k',kk,'miss %.3f lean %+.2f worst %.1f'%(m,np.mean(o),max(map(abs,o))))
    if best is None or m<best[0]: best=(m,kk)
kk=best[1]; print('CHOSEN on simulation only: k =',kk)
a=[strain(load(np.nan_to_num(d['h'],nan=0),d['r']).sum())-d['w'] for d in part]; b=[sc(d,d['h'],kk,rate(None))-d['w'] for d in part]
print('VALIDATION real part days: now %.2f lean %+.2f -> filled %.2f lean %+.2f'%(np.mean(np.abs(a)),np.mean(a),np.mean(np.abs(b)),np.mean(b)),[round(float(x),1) for x in b])
a=[strain(load(np.nan_to_num(d['h'],nan=0),d['r']).sum())-d['w'] for d in full]; b=[sc(d,d['h'],kk,rate(d))-d['w'] for d in full]
print('Near complete days, small gaps: now %.2f -> %.2f'%(np.mean(np.abs(a)),np.mean(np.abs(b))))
