import datetime as D
exec(open("vit3.py").read().split("def show(")[0])
def H(sel,e):
    w=[]
    for a in range(0,len(e)-9,10):
        j=[k for k in range(a,a+10) if sel[k]]
        if len(j)<8: continue
        r=rmssd([z for k in j for z in e[k].rr])
        if r: w.append(np.log(r))
    return np.exp(np.mean(w)) if w else np.nan
low=np.array([np.sort(h[~a])[:int(.9*(~a).sum())].mean() for h,a,*_ in Q])
days=[d[i]['day'][:5] for i in IY]; dev=np.arange(n-1)
print('nights',n,'new:',days[-1:])
for nm,p,t in(('RHR median (today)',base,y),('RHR lowest 90%',low,y),('HRV today',hb,v),*[('HRV steady<%.2f'%s0,np.array([H(~a&(s<s0),e) for h,a,s,e,m in Q]),v) for s0 in(1.5,2,3)]):
    e=p-t; f=np.exp(np.mean(np.log(t[dev]/p[dev]))); b=np.polyfit(np.log(p[dev]),np.log(t[dev]),1); q=np.exp(np.polyval(b,np.log(p)))-t
    print('%-20s earlier miss %.2f lean %+.2f | NEW %s miss %.2f | scaled x%.3f earlier %.2f NEW %s | stretched (slope %.2f) earlier %.2f NEW %s'%(nm,abs(e[dev]).mean(),e[dev].mean(),e[-1:].round(2),abs(e[-1:]).mean(),f,abs(p*f-t)[dev].mean(),(p*f-t)[-1:].round(2),b[0],abs(q[dev]).mean(),q[-1:].round(2)))
g=np.random.default_rng(1); q=abs(base-y)-abs(low-y); print('RHR gain %.2f, 95%% %.2f..%.2f, nights better %d worse %d'%(q.mean(),*np.percentile([q[g.integers(0,n,n)].mean() for _ in range(5000)],[2.5,97.5]),(q>0).sum(),(q<0).sum()))
import json; json.dump({k:float(x) for k,x in zip([D.datetime.fromtimestamp(d[i]['b']+10800,D.timezone.utc).strftime('%Y-%m-%d') for i in IY],low)},open('low.json','w'))
