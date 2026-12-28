# Saved days that stopped early: when they froze, and what it costs. Same current formula both ways, so only the freeze differs.
import os
import csv,json,numpy as np,datetime as D
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'strain_gaps_base.py')).read().split("def score(")[0])
s=R[:,2]; j=np.where(~np.isnan(s))[0]; TS=R[j,0]; V=s[j]; d=np.diff(V); r=np.concatenate([[0],np.where(d<0,V[1:],d)])
sv={D.datetime.fromtimestamp(x['day']+978307200+Z,D.timezone.utc).strftime('%m-%d'):x for x in json.load(open(S+'bk/band/days.json'))}
need=lambda q:12.4*(q/10)**2.68
out=[]
for a,b in zip(C,C[1:]):
    if not a['Day Strain'] or not a['Wake onset']: continue
    lab=a['Wake onset'][5:10]; x=sv.get(lab); st,e=P(a['Cycle start time']),P(b['Cycle start time']); 
    if not x or not x.get('steps') or (e-st)>30*3600: continue
    k=np.arange(int(st//60),int(e//60)); h=np.array([M.get(q,np.nan) for q in k])
    if np.isnan(h).mean()>.1: continue
    q=(TS>=st)&(TS<e); c=np.cumsum(r[q]); full=c[-1]; i=np.searchsorted(c,x['steps']*.985); t=TS[q][min(i,len(c)-1)]
    rest=usual(st+4e4); l=load(np.nan_to_num(h,nan=0),rest); cut=strain(l[k*60<=t].sum()); al=strain(l.sum())
    out.append((lab,x['steps'],full,(e-t)/3600,cut,al,float(a['Day Strain'])))
o=np.array([v[1:] for v in out]); L=[v[0] for v in out]
for v in out: print(v[0],'steps saved %d, full %d, froze %.1f h before the day ended, strain then %.1f, full %.1f, WHOOP %.1f'%v[1:])
for nm,m in(('all',np.ones(len(o),bool)),('7-18 Dec',np.array([x<='12-18' for x in L])),('19-26 Dec',np.array([x>'12-18' for x in L]))):
    q=o[m]; print(nm,m.sum(),'days: steps saved %.0f full %.0f (%.0f %% lost) | strain miss saved early %.2f -> full %.2f | sleep need shift %.1f min (worst %.0f)'%(q[:,0].mean(),q[:,1].mean(),100*(1-q[:,0].sum()/q[:,1].sum()),abs(q[:,3]-q[:,5]).mean(),abs(q[:,4]-q[:,5]).mean(),(need(q[:,4])-need(q[:,3])).mean(),(need(q[:,4])-need(q[:,3])).max()))
