import os
import numpy as np,datetime as D,csv
S=os.environ['DATA']+'/'; Z=int(os.environ['ZONE_SECONDS'])
P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-Z
F=lambda x:D.datetime.fromtimestamp(x+Z,D.timezone.utc).strftime('%d %H:%M')
R=np.load(S+'trial/raw.npy'); T=R[:,0]; st=R[:,2]; hr=R[:,1]
ev=[(P(x['Workout start time']),P(x['Workout end time']),'activity') for x in csv.DictReader(open(S+'wh/workouts.csv'))]+[(P(x['Sleep onset']),P(x['Wake onset']),'sleep') for x in csv.DictReader(open(S+'wh/sleeps.csv'))]
d=np.diff(T); i=np.where(d>120)[0]; tot=d[i].sum()/3600
print('gaps with no record at all >2 min:',len(i),'hours',round(tot,1),'of',round((T[-1]-T[0])/3600,1))
print('records without heart rate (band says off / not reading): %.1f h'%(np.isnan(hr).sum()/3600))
for k in i:
    if d[k]<1500: continue
    a,b=T[k],T[k+1]; s0,s1=st[k],st[k+1]
    w=[(n,round((min(b,e)-max(a,s))/60)) for s,e,n in ev if min(b,e)-max(a,s)>60]
    print(F(a),F(b),'%.0f min'%(d[k]/60),'steps before/after',s0,s1,'WHOOP recorded inside:',w)
