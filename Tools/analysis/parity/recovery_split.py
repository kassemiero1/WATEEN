# Which input causes each recovery miss? Wateen's own formula, fed its inputs or WHOOP's, one at a time.
import os
import csv,numpy as np,datetime as D
from scipy.optimize import minimize_scalar
S=os.environ['DATA']+'/'
P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-int(os.environ['ZONE_SECONDS'])
C=sorted(csv.DictReader(open(S+'wh/physiological_cycles.csv')),key=lambda c:c['Cycle start time'])
rows=[l.split(',') for l in open(S+'trial/base456.csv').read().split()]; own={float(r[0]):r for r in rows if r[0][0] not in 'WCN'}
br={}
for l in open(S+'trial/baseline.csv'):
    r=l.strip().split(',')
    if r[0]=='N': br[float(r[4])]=float(r[13])
W=[];O=[];y=[];act=[];dt=[]
for c in C:
    if not c['Wake onset'] or not c['Recovery score %']: continue
    t=P(c['Wake onset']); k=[q for q in own if abs(q-t)<5400]
    if not k: continue
    r=own[k[0]]; b=min(br,key=lambda q:abs(q-k[0]))
    W.append([float(c['Heart rate variability (ms)']),float(c['Resting heart rate (bpm)']),float(c['Respiratory rate (rpm)']),float(c['Sleep performance %'])])
    O.append([float(r[6]),float(r[7]),br[b],float(r[3])]); y.append(float(c['Recovery score %'])); act.append(float(r[4]) if r[4]!='null' else np.nan); dt.append(c['Wake onset'][5:10])
W=np.array(W);O=np.array(O);y=np.array(y);act=np.array(act)
def z(X,i,B):
    f=(.15,2,.3); h=B[max(0,i-30):i]; v=[]
    for j in range(3):
        c=np.log(h[:,j]) if j==0 else h[:,j]; x=np.log(X[i,j]) if j==0 else X[i,j]; v.append((x-c.mean())/max(c.std(ddof=1),f[j]))
    return .30*v[0]-.30*v[1]-.30*v[2]+.50*(X[i,3]-70)/15
I=np.arange(3,len(y)); L=lambda v,m:np.clip(100/(1+np.exp(-(m+.9*v))),1,99)
def ev(X,B): v=np.array([z(X,i,B) for i in I]); m=minimize_scalar(lambda m:np.mean(np.abs(L(v,m)-y[I])),bounds=(-.8,1.5),method='bounded').x; return L(v,m)-y[I],m
n=['HRV','resting HR','breathing','sleep %']
e0,m0=ev(O,O); print('app itself miss %.1f (n %d); my copy on its inputs %.1f'%(np.nanmean(abs(act-y)),np.isfinite(act).sum(),abs(e0).mean()))
ew,_=ev(W,W); print('same formula on WHOOP\'s own inputs: %.1f -> left over = formula, not band'%abs(ew).mean())
for j in range(4):
    X=O.copy(); X[:,j]=W[:,j]; e,_=ev(X,X); print('only',n[j],'from WHOOP: %.1f'%abs(e).mean())
print('largest misses: day, app miss, copy miss, with WHOOP inputs, input gaps')
for a in sorted(range(len(I)),key=lambda a:-abs(act[I[a]]-y[I[a]]) if np.isfinite(act[I[a]]) else 0)[:7]: i=I[a]; print(dt[i],round(act[i]-y[i]),round(e0[a]),round(ew[a]),dict(zip(n,np.round(O[i]-W[i],1))),'baseline nights',i)
early=I<10; print('miss with under 10 nights of history %.1f, after %.1f; WHOOP inputs %.1f / %.1f'%(abs(e0[early]).mean(),abs(e0[~early]).mean(),abs(ew[early]).mean(),abs(ew[~early]).mean()))
print('miss when WHOOP is 34-66 (steep middle) %.1f, elsewhere %.1f'%(abs(e0[(y[I]>=34)&(y[I]<=66)]).mean(),abs(e0[(y[I]<34)|(y[I]>66)]).mean()))
