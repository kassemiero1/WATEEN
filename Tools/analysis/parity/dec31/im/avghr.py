# Which average of the band's own readings is WHOOP's "Average HR"? Local only, prints aggregates.
import csv,numpy as np,datetime as D
import os; S=os.environ['DATA']+'/'
t=[];h=[];rs=[]
for l in open(S+'trial/beats.csv'):
    a,b,c=l.rstrip('\n').split(','); t.append(int(a)); h.append(float(b) if b else np.nan); rs.append(c)
t=np.array(t);h=np.array(h)
def w(r,k):
    if not r[k]: return None
    z=r['Cycle timezone'].replace('UTC','') or '+00:00'; z='+00:00' if z=='Z' else z; return D.datetime.fromisoformat(r[k].replace(' ','T')+z).timestamp()
C=list(csv.DictReader(open(S+'wh/physiological_cycles.csv'))); W=list(csv.DictReader(open(S+'wh/workouts.csv')))
C.sort(key=lambda r:w(r,'Cycle start time')); sp=[]
for a,b in zip(C,C[1:]):
    if a['Average HR (bpm)']: sp.append(('day',w(a,'Cycle start time'),w(b,'Cycle start time'),float(a['Average HR (bpm)']),a))
for r in W:
    if r['Average HR (bpm)']: sp.append(('act',w(r,'Workout start time'),w(r,'Workout end time'),float(r['Average HR (bpm)']),r))
def beats(i,j): return np.array([float(x) for s in rs[i:j] if s for x in s.split()])
H={}
def run(kind):
    out={}
    for k,a,b,y,r in sp:
        if k!=kind: continue
        i,j=np.searchsorted(t,[a,b]); x=h[i:j]; x=x[~np.isnan(x)]
        if len(x)/(b-a)<.9: continue
        q=beats(i,j); mn=(t[i:j][~np.isnan(h[i:j])]//60); m=np.array([x[mn==u].mean() for u in np.unique(mn)]) if k=='act' else x.reshape(-1)[:len(x)//60*60].reshape(-1,60).mean(1)
        v={'mean':x.mean(),'median':np.median(x),'harmonic':len(x)/np.sum(1/x),'geometric':np.exp(np.log(x).mean()),'rr mean gap':60000/q.mean() if len(q)>50 else np.nan,'rr median gap':60000/np.median(q) if len(q)>50 else np.nan,
           'minute minimum':np.mean([x[c:c+60].min() for c in range(0,len(x)-59,60)]),'first10%cut':x[len(x)//10:].mean(),'mean of zero-filled':np.nansum(x)/(b-a),'2nd half':x[len(x)//2:].mean(),'0.96 mean':.96*x.mean(),'0.97 mean':.97*x.mean(),'mean-3':x.mean()-3,'mean-4':x.mean()-4,
           'lag 60s':h[max(0,i-60):j-60][~np.isnan(h[max(0,i-60):j-60])].mean(),'awake':0}
        for n,e in v.items(): out.setdefault(n,[]).append((e-y,y,x.mean(),len(q)/max(1,len(x)),x.std()))
    print('==',kind,'n',len(out['mean']))
    for n,e in out.items():
        e=np.array(e); print(f'{n:22} miss {np.nanmean(abs(e[:,0])):6.2f} lean {np.nanmean(e[:,0]):+6.2f} spread {np.nanstd(e[:,0]):5.2f}')
    e=np.array(out['mean']); print('gap vs mean HR r %.2f; vs spread of HR r %.2f; ratio whoop/mean %.3f +- %.3f'%(np.corrcoef(e[:,0],e[:,2])[0,1],np.corrcoef(e[:,0],e[:,4])[0,1],(e[:,1]/e[:,2]).mean(),(e[:,1]/e[:,2]).std()))
    A=np.c_[np.ones(len(e)),e[:,2]]; print('line whoop = a + b*mean',np.linalg.lstsq(A,e[:,1],rcond=None)[0].round(3),'residual',np.abs(A@np.linalg.lstsq(A,e[:,1],rcond=None)[0]-e[:,1]).mean().round(2)); 
run('day'); run('act')
