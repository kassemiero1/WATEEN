import os
import csv,numpy as np,datetime as D
S=os.environ['DATA']+'/'; Z=int(os.environ['ZONE_SECONDS'])
R=np.load(S+'trial/raw.npy'); T=R[:,0]
P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-Z
F=lambda x:D.datetime.fromtimestamp(x+Z,D.timezone.utc).strftime('%d %H:%M')
W=[]; N=[]; rhr=[]
for l in open(S+'trial/baseline.csv'):
    r=l.strip().split(',')
    if r[0]=='WP' and float(r[4])>.9: W.append((float(r[1]),float(r[2])))
    if r[0]=='P': N.append((float(r[1]),float(r[2])))
for l in open(S+'trial/base456.csv'):
    r=l.split(',')
    if r[0][0] not in 'WCN' and r[7]!='null': rhr.append((float(r[0]),float(r[7])))
def steps(a,b):
    s=R[(T>=a)&(T<b),2]; s=s[~np.isnan(s)]; d=np.diff(s); return d[d>0].sum()
print('steps inside each real WHOOP nap (first/last 3 min left out):',[int(steps(a+180,b-180)) for a,b in W])
def feat(a,b):
    q=R[(T>=a)&(T<b)]; u=np.median([v for k,v in rhr if k<a][-14:]); h=q[:,1]; h=h[~np.isnan(h)]
    m=[np.nanmean(q[(q[:,0]//30)==k,1]) for k in np.unique(q[:,0]//30)]
    return np.median(h)-u, np.nanpercentile(m,10)-u, np.nanmean(q[:,5])
print('median HR over usual, calmest tenth over usual, movement')
for a,b in N:
    w=[x for x in W if min(b,x[1])-max(a,x[0])>1200]; print(F(a),'real ' if w else 'FALSE',*['%.3g'%v for v in feat(a,b)],'start %+.0f end %+.0f'%((a-w[0][0])/60,(b-w[0][1])/60) if w else '')
# Rule: a rise of the step counter ends a nap (10+ steps in a minute).
print('after rule: a nap ends when 10+ steps come in a minute')
for a,b in N:
    w=[x for x in W if min(b,x[1])-max(a,x[0])>1200]
    if not w: continue
    e=b
    for t in np.arange(a+1200,b-60,30):
        if steps(t,t+60)>=10: e=t; break
    if e!=b: print(F(a),'end moves from %+.0f to %+.0f min'%((b-w[0][1])/60,(e-w[0][1])/60))
