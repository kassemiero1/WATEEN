import csv,numpy as np,datetime as D
Z=10800; P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-Z
W=[(P(r['Sleep onset']),P(r['Wake onset']),r['Nap']) for r in csv.DictReader(open('wh/sleeps.csv')) if r['Wake onset']]
t=[];m=[]
for l in open('trial/raw.csv'):
    p=l.split(','); t.append(int(p[0])); m.append(1 if p[4]=='2' else 0)
t=np.array(t);m=np.array(m); lo=t[0]//60; n=t[-1]//60-lo+1
c=np.bincount(t//60-lo,minlength=n); s=np.bincount(t//60-lo,weights=m,minlength=n); fl=np.where(c>=30,s/np.maximum(c,1)>.5,False)
wa=np.zeros(n,bool)
for a,b,_ in W: wa[max(0,int(a//60-lo)):max(0,int(b//60-lo))]=1
cs=np.r_[0,np.cumsum(wa)]
f2=fl[:-1]&fl[1:]   # two minutes flagged asleep
for g in (20,30,60,90,120,180,240,300,360,480):
    i=np.arange(1,n-g-2); ok=f2[i-1]&f2[i+g]; i=i[ok]; sh=(cs[i+g]-cs[i])/g
    # separate places: count distinct wrong stretches
    bad=i[sh<.8]; runs=1+int((np.diff(bad)>60).sum()) if len(bad) else 0
    print(g,'min hole: places',len(i),'asleep right through (>95%%) %.1f%%'%(100*(sh>.95).mean()),'mean share asleep %.3f'%sh.mean(),'under 80%% asleep %.2f%% in %d separate spots'%(100*(sh<.8).mean(),runs), [D.datetime.fromtimestamp((x+lo)*60+Z,D.timezone.utc).strftime('%d %H:%M')+' %.2f'%q for x,q in list(zip(i[sh<.8],sh[sh<.8]))[:1]])
