import csv,numpy as np,datetime as D,pickle
import os; S=os.environ['DATA']+'/'
P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-10800
R=np.load(S+'trial/raw.npy'); T=R[:,0]
B={}
for l in open(S+'trial/beats.csv'):
    a,b,c=l.rstrip('\n').split(',')
    if c: B[int(a)]=[float(x) for x in c.split()]
F=lambda x: float(x) if x not in('',None) else np.nan
out=[]
cy={c['Sleep onset']:c for c in csv.DictReader(open(S+'wh/physiological_cycles.csv')) if c['Sleep onset']}
for x in sorted(csv.DictReader(open(S+'wh/sleeps.csv')),key=lambda x:x['Sleep onset']):
    a,b=P(x['Sleep onset']),P(x['Wake onset']); i,j=np.searchsorted(T,[a-7200,b+7200]); q=R[i:j]
    cov=((q[:,0]>=a)&(q[:,0]<b)&~np.isnan(q[:,1])).sum()/(b-a)
    d=dict(a=a,b=b,nap=x['Nap'].lower()=='true',cov=cov,raw=q,rr={int(t):B[int(t)] for t in q[:,0] if int(t) in B},day=x['Sleep onset'][5:16])
    for k,n in (('asleep','Asleep duration (min)'),('bed','In bed duration (min)'),('light','Light sleep duration (min)'),('deep','Deep (SWS) duration (min)'),('rem','REM duration (min)'),('awake','Awake duration (min)'),('resp','Respiratory rate (rpm)'),('perf','Sleep performance %'),('eff','Sleep efficiency %')): d[k]=F(x[n])
    c=cy.get(x['Sleep onset'])
    if c and not d['nap']: d.update(hrv=F(c['Heart rate variability (ms)']),rhr=F(c['Resting heart rate (bpm)']),rec=F(c['Recovery score %']),temp=F(c['Skin temp (celsius)']),o2=F(c['Blood oxygen %']))
    out.append(d); print(d['day'],'nap' if d['nap'] else 'night','cov %.2f'%cov,*(int(d[k]) for k in('asleep','light','deep','rem','awake')))
pickle.dump(out,open('d.pkl','wb')); print(R.shape, np.nanmax(R[:,1:],0),np.nanmin(R[:,1:],0))
