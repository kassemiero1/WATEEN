import sys; sys.path.insert(0,'..')
from wateen import *
import numpy as np
from scipy.optimize import nnls
band=Band(); N=load_nights(band); R=sorted(csv.DictReader(open(WH+'/physiological_cycles.csv')),key=lambda r:r['Cycle start time']); WK=list(csv.DictReader(open(WH+'/workouts.csv')))
ts=lambda s: dt.datetime.fromisoformat(s).replace(tzinfo=TZ).timestamp()
bmr=(10*83+6.25*176-5*18+5)/1440; per=(51.5-.33*18-3.5)*83*5/1000; mx=195
def restnight(t): 
    P=[n['rhr'] for n in N if n['off']<=t+12*3600 and n['rhr']]; return P[-1] if P else 65
def usual(t): P=[n['rhr'] for n in N if n['off']<=t+3600 and n['rhr']][-30:]; return mean(P) if P else 65
def ser(a,b):
    e=[x for x in band.cut(a,b) if x['bpm']]; h=np.array([x['bpm'] for x in e]); 
    h=np.array([np.median(h[max(0,i-1):i+2]) for i in range(len(h))]); return h,len(e)*30/(b-a)
def act(h,rest,s=1): f=np.clip((h-rest-5)/(mx-rest-5),0,1); t=np.clip((f-.25)/.25,0,1); return s*per*(f*t*t*(3-2*t)).sum()*.5
D_=[]; 
for r in R:
    if not r['Cycle end time'] or not r['Energy burned (cal)']: continue
    a,b=ts(r['Cycle start time']),ts(r['Cycle end time']); h,c=ser(a,b)
    if c>.9: D_.append((r['Cycle start time'][5:10],(b-a)/60,h,usual(a),float(r['Energy burned (cal)']),restnight(a),float(r['Average HR (bpm)'])))
W_=[]
for r in WK:
    a,b=ts(r['Workout start time']),ts(r['Workout end time']); h,c=ser(a,b)
    if c>.9 and r['Energy burned (cal)']: W_.append(((b-a)/60,h,usual(a),float(r['Energy burned (cal)']),float(r['Average HR (bpm)'])))
print('workouts kcal/min vs HR:',[(round(k/m,1),round(h.mean())) for m,h,_,k,_ in W_])
for s in(1,.9,.8): 
    e=np.array([bmr*m+act(h,rn,s)-k for d,m,h,u,k,rn,_ in D_]); K=np.array([x[4] for x in D_]); w=np.array([bmr*m+act(h,u,s)-k for m,h,u,k,_ in W_])
    print('scale',s,'days %.1f%% bias %+.1f%%'%(100*abs(e/K).mean(),100*(e/K).mean()),'workouts miss %.0f of %.0f kcal'%(abs(w).mean(),np.mean([x[3] for x in W_])),np.round(100*e/K).astype(int))
# free curve: kcal/min as a function of share of reserve in bins, by nnls
def binned(h,rest,edges): f=(h-rest)/(mx-rest); return np.array([.5*((f>=a)&(f<b)).sum() for a,b in zip(edges,edges[1:])])
ed=[-9,.1,.2,.3,.4,.5,.6,9]
X=np.array([binned(h,u,ed) for d,m,h,u,k,rn,_ in D_]); X*= (np.array([x[1] for x in D_])/X.sum(1))[:,None]; Y=np.array([x[4] for x in D_])
XW=np.array([binned(h,u,ed) for m,h,u,k,_ in W_]); YW=np.array([x[3] for x in W_])
A=np.r_[X/Y[:,None],XW/YW[:,None]*.3]; print('kcal/min by share bin',ed,np.round(nnls(A,np.r_[np.ones(len(Y)),.3*np.ones(len(YW))])[0],2),'bmr/min %.2f'%bmr)
# parametric: base*mins + k*sum over e^... load-like
def par(b0,thr,k,p,h,m,u): f=np.clip((h-u)/(mx-u),0,1); return b0*m+k*np.where(f>=thr,f**p,0).sum()*.5
from scipy.optimize import minimize
def fit(idx,thr,p):
    A=np.array([[D_[i][1],np.where((f:=np.clip((D_[i][2]-D_[i][3])/(mx-D_[i][3]),0,1))>=thr,f**p,0).sum()*.5] for i in idx]); y=Y[idx]; return np.linalg.lstsq(A/y[:,None],np.ones(len(y)),rcond=None)[0]
best=[]
for thr in(0,.1,.2,.25,.3,.31,.35,.4):
  for p in(.5,1,1.5,2,3):
    er=[]
    for i in range(len(Y)):
        J=np.array([j for j in range(len(Y)) if j!=i]); b0,k=fit(J,thr,p); er.append(abs(par(b0,thr,k,p,D_[i][2],D_[i][1],D_[i][3])/Y[i]-1))
    b0,k=fit(np.arange(len(Y)),thr,p); w=np.mean([abs(par(b0,thr,k,p,h,m,u)-kc)/kc for m,h,u,kc,_ in W_]); best.append((100*np.mean(er),thr,p,round(b0,2),round(k,1),'workouts %.0f%%'%(100*w)))
for b in sorted(best)[:8]: print(b)
