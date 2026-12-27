import sys; sys.path.insert(0,'..')
from wateen import *; import numpy as np
band=Band(); N=load_nights(band); S,C,A=whoop(); J={round(n['inBed']+REF):n for n in json.load(open(BK+'/band/nights.json'))}
out=[]
for n in N:
    c=next((c for c in C if c['off'] and abs(c['off']-n['off'])<3600),None); s=next((s for s in S if not s['nap'] and abs(s['off']-n['off'])<3600),None)
    if n['src'] or not c or not s: continue
    e=band.cut(n['on'],n['off']); r=analyze(band.cut(n['on']-1800,n['off']+1800)) or None
    if not r: continue
    out.append((day(n['off'])[5:],e,r,c,s))
print(len(out),'nights')
def wins(r,step=2,L=10):
    st=r['st'];nt=r['night'];o=[]
    for w in range(0,len(nt)-L+1,step):
        ix=[j for j in range(w,w+L) if st[j]]
        if len(ix)<8: continue
        v=rmssd([q for j in ix for q in nt[j]['rr']])
        if v: o.append((math.log(v),sum(st[j]==2 for j in ix)/len(ix),w/len(nt),sum(st[j]==3 for j in ix)/len(ix),mean([nt[j]['bpm'] for j in ix if nt[j]['bpm']])))
    return np.array(o)
W=[wins(o[2]) for o in out]; y=np.array([o[3]['hrv'] for o in out]); q=np.array([o[3]['rhr'] for o in out])
def rep(nm,f,t=y,cal=True):
    v=np.array([f(w) for w in W]); k=[np.mean(np.delete(t,i))/np.mean(np.delete(v,i)) if cal else 1 for i in range(len(t))]; e=v*k-t
    print('%-46s miss %.2f worst %.1f  scale %.3f  scatter %.2f'%(nm,abs(e).mean(),abs(e).max(),np.mean(k),e.std()))
sh=np.array([n[2]['hrv'] for n in out],float); e=sh-y; print('shipped HRV miss %.2f worst %.1f bias %.2f'%(abs(e).mean(),abs(e).max(),e.mean()))
for nm,wt in {'all sleep, log mean':lambda w:np.ones(len(w)),'deep x2':lambda w:1+w[:,1],'deep x4':lambda w:1+3*w[:,1],'later x2':lambda w:1+w[:,2],'deep x4 and later x3':lambda w:(1+3*w[:,1])*(1+2*w[:,2]),'no REM':lambda w:1-w[:,3]+1e-6,'no REM, later x3':lambda w:(1-w[:,3]+1e-6)*(1+2*w[:,2]),'no REM, deep x3, later x3':lambda w:(1-w[:,3]+1e-6)*(1+2*w[:,1])*(1+2*w[:,2])}.items():
    rep('HRV '+nm,lambda w:math.exp(np.average(w[:,0],weights=wt(w)))); rep('   plain-mean version',lambda w:np.average(np.exp(w[:,0]),weights=wt(w)))
e=np.array([o[2]['rhr'] for o in out])-q; print('shipped RHR miss %.2f worst %.1f bias %.2f'%(abs(e).mean(),abs(e).max(),e.mean()))
for nm,wt in {'mean all':lambda w:np.ones(len(w)),'deep x4 later x3':lambda w:(1+3*w[:,1])*(1+2*w[:,2]),'later x3':lambda w:1+2*w[:,2]}.items(): rep('RHR '+nm,lambda w:np.average(w[:,4],weights=wt(w)),q,False)
print('\nstages (min): band own stages, shipped lines, WHOOP')
D=np.array([[o[4]['deep'],o[4]['rem'],o[4]['light'],o[4]['asleep'],o[2]['asleep'],sum(k==2 for k in o[2]['st'])/2,sum(k==3 for k in o[2]['st'])/2] for o in out]); a=D[:,4]
allS=np.array([[s['deep'],s['rem'],s['light'],s['asleep'],s['nap']] for s in S],float); aw=allS[:,3]
def L(pred): return ['%.1f'%abs(pred-D[:,k]).mean() for k in ()]
dp,rm=47+.235*a,-28+.319*a; print('shipped lines    deep %.1f REM %.1f light %.1f'%(abs(dp-D[:,0]).mean(),abs(rm-D[:,1]).mean(),abs(a-dp-rm-D[:,2]).mean()))
print('band own stages  deep %.1f REM %.1f light %.1f'%(abs(D[:,5]-D[:,0]).mean(),abs(D[:,6]-D[:,1]).mean(),abs(a-D[:,5]-D[:,6]-D[:,2]).mean()))
# on WHOOP's own sleep times: does deep saturate? (all nights and naps)
from scipy.optimize import curve_fit
def loo(fn,p0,k,m): 
    x=aw[m];v=allS[m,k];e=[]
    for i in range(len(x)):
        q,_=curve_fit(fn,np.delete(x,i),np.delete(v,i),p0=p0,maxfev=9000); e.append(abs(fn(x[i],*q)-v[i]))
    return np.mean(e),curve_fit(fn,x,v,p0=p0,maxfev=9000)[0]
m=np.ones(len(aw),bool); mm=allS[:,4]==0
for nm,mk in (('nights',mm),('nights+naps',m)):
    for k,kn in ((0,'deep'),(1,'REM')):
        r1=loo(lambda x,a,b:a+b*x,[50,.2],k,mk); r2=loo(lambda x,a,b:a*(1-np.exp(-x/b)),[150,150],k,mk); r3=loo(lambda x,a,b:a*x**b,[.3,1],k,mk)
        print('%-12s %-5s line %.1f  saturating %.1f  power %.1f'%(nm,kn,r1[0],r2[0],r3[0]),np.round(r2[1],1),np.round(r3[1],3))
