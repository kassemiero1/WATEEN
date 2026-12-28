# Why 52? Each part of the formula, run on the saved zone minutes. Profile is what is entered in the app.
import os
import json,numpy as np,os
S=os.environ['DATA']+'/'
z=json.load(open(S+'bk/band/healthspan-zones.json')); v=list(z.values()) if isinstance(z,dict) else z
while v and not isinstance(v[0],dict): v=v[0] if isinstance(v[0],list) else [x for x in v if isinstance(x,(dict,list))]
z=v
lo=np.array([x.get('low',0) or 0 for x in z][-28:]); hi=np.array([x.get('high',0) or 0 for x in z][-28:])
w=len(lo)/7; act=(lo+hi)>=15; print('days',len(lo),'active days a week %.1f, hard min a week %.1f, minutes on an active day %.0f'%(act.sum()/w,hi.sum()/w,(lo+hi)[act].mean() if act.any() else 0))
rh=np.median([float(l.split(',')[7]) for l in open(S+'trial/base456.csv') if l[0] not in 'WCN' and l.split(',')[7]!='null'])
A=float(os.environ['AGE']);B=float(os.environ['KG'])/(float(os.environ['CM'])/100)**2
f=lambda r,pa:92.05-.327*A-.933*B-.167*r+.257*pa
fr=lambda n:0 if n<1 else 1 if n<2 else 2 if n<4 else 3
n=act.sum()/w; pa=fr(n)+(10 if hi.sum()/w>=20 else 5 if n>=1 else 0)+(1.5 if act.any() and (lo+hi)[act].mean()>=30 else 1)
print('now: activity index',pa,'value %.1f'%f(rh+5,pa)); 
print('sleeping rate used as is (no +5): %.1f'%f(rh,pa)); print('no activity at all: %.1f'%f(rh+5,1)); print('to reach 43 the activity index would need to be %.0f (lowest possible 1)'%((43-f(rh+5,0))/.257))
print('one published standard error: 5.8, gap in errors: %.1f'%((f(rh+5,pa)-43)/5.8))
