from rec2 import ew,nested
from rec import *
c=lambda *a:np.column_stack(a); p=(perf-70)/15
slp=np.array([g(r,'Asleep duration (min)')/g(r,'Sleep need (min)') for r in R]); asl=np.array([g(r,'Asleep duration (min)') for r in R]); need=np.array([g(r,'Sleep need (min)') for r in R]); debt=np.array([g(r,'Sleep debt (min)') for r in R]); cons=np.array([g(r,'Sleep consistency %') for r in R])
rest=np.array([g(r,'Deep (SWS) duration (min)')+g(r,'REM duration (min)') for r in R]); deep=np.array([g(r,'Deep (SWS) duration (min)') for r in R])
lp=np.log(perf/(100-perf))
A=[(a,m) for a in (.08,.12,.2,.3) for m in (60,65,70,80)]
hr={k:ew(hrv,k[0],np.log(k[1]))*6 for k in A}
def go(nm,extra=None,sleep=p,h=lambda x:x,lam=1):
    Xs={k:c(*([h(v),sleep]+([] if extra is None else extra))) for k,v in hr.items()}
    b=min((score(X,lam),k) for k,X in Xs.items()); e,pk=nested(Xs,lam); print('%-44s best LOO %.2f %s  nested %.2f  worst %.0f'%(nm,b[0],b[1],abs(e).mean(),abs(e).max()),flush=True); return e
import sys
T=ew(temp,.15,33.4); jobs=[
 ('HRV + sleep %',{}),('sleep: logit of sleep %',dict(sleep=lp)),('sleep: hours/need',dict(sleep=(np.minimum(slp,1)-.7)*4)),('sleep: deep+REM/need',dict(sleep=(np.minimum(rest/need,.6)-.4)*5)),('sleep: hours asleep',dict(sleep=(asl-350)/100)),
 ('+ RHR (own running usual)',dict(extra=[ew(rhr,.12,60)/4])),('+ breathing',dict(extra=[ew(rr,.12,18.3)/.5])),('+ breathing above usual only',dict(extra=[np.maximum(0,ew(rr,.12,18.3)/.5)])),('+ skin temp off usual',dict(extra=[abs(T)*2])),('+ yesterday strain',dict(extra=[(strain-12.5)/2])),('+ debt',dict(extra=[debt/60-1.2])),('+ consistency',dict(extra=[(np.nan_to_num(cons,nan=40)-40)/10])),('+ blood oxygen',dict(extra=[(ox-94)/2])),
 ('HRV steeper above (extra slope)',dict(h=lambda v:v+.5*np.maximum(v,0))),('HRV steeper below',dict(h=lambda v:v+.5*np.minimum(v,0))),('less shrink',dict(lam=.2)),('more shrink',dict(lam=3))]
k=int(sys.argv[1]); 
for j in jobs[k::4]: go(j[0],**j[1])
