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
    days.append(dict(d=a['Cycle start time'][5:10],w=float(a['Day Strain']),h=h,sl=asleep,r=usual(s+4e4),hrs=(e-s)/3600,avg=float(a['Average HR (bpm)'])))
full=[d for d in days if np.isnan(d['h']).mean()<=.1 and d['hrs']<30]; part=[d for d in days if .1<np.isnan(d['h']).mean()<.6]
def score(d,h,mode,rate):
    l=load(np.nan_to_num(h,nan=0),d['r']); g=np.isnan(h); L=l[~g].sum(); aw=~d['sl']
    if mode=='same day': L+=(l[~g&aw].mean() if (~g&aw).sum()>60 else rate)*(g&aw).sum()
    if mode=='usual': L+=rate*(g&aw).sum()
    if mode=='median': L+=rate*(g&aw).sum()
    return strain(L)
def rates(excl):
    v=[load(np.nan_to_num(x['h'],nan=0),x['r'])[~np.isnan(x['h'])&~x['sl']].mean() for x in full if x is not excl]; return np.mean(v),np.median(v)
print('days',len(full),'near complete;',len(part),'with >10 % missing')
print('near complete, my copy of the formula: miss %.2f'%np.mean([abs(score(d,d['h'],'none',0)-d['w']) for d in full]))
for mode in('none','same day','usual','median'):
    o=[score(d,d['h'],mode,rates(None)[1 if mode=='median' else 0])-d['w'] for d in part]; print('real part days',mode,'miss %.2f lean %+.2f'%(np.mean(np.abs(o)),np.mean(o)),[round(x,1) for x in o])
# real gap shapes laid over complete days
sh=[np.isnan(d['h']) for d in part]; print('gap days',[(d['d'],round(np.isnan(d['h']).mean(),2)) for d in part])
for mode in('none','same day','usual','median'):
    o=[]
    for d in full:
        for g in sh:
            for off in(0,240,480,720):
                gg=np.roll(np.resize(g,len(d['h'])),off); h=np.where(gg,np.nan,d['h']); o.append(score(d,h,mode,rates(d)[1 if mode=='median' else 0])-d['w'])
    print('simulated',mode,'miss %.2f lean %+.2f worst %.1f n %d'%(np.mean(np.abs(o)),np.mean(o),max(map(abs,o)),len(o)))
