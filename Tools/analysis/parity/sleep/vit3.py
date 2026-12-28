from edge2 import *
IY=sorted([i for i in IX if not d[i]['nap']],key=lambda i:d[i]['a']); n=len(IY); y=np.array([d[i]['rhr'] for i in IY]);v=np.array([d[i]['hrv'] for i in IY]); g=np.random.default_rng(0)
Q=[]
for i in IY:
    a,b=rule(i);t,mv,h=ARR[i];h=h[a:b].copy();med=np.nanmedian(h);h[np.isnan(h)]=med;aw=(mv[a:b]>.03)&(h>med+2);s=np.array([np.std(h[max(0,j-7):j+8],ddof=1) for j in range(len(h))]);Q.append((h,aw,s,ep[i][a:b],mv[a:b]))
base=np.array([rhr(BASE[i]) for i in IY]);hb=np.array([hrv(BASE[i]) for i in IY])
def show(nm,p,t,b0):
    p=np.array(p);e=abs(p-t);q=abs(b0-t)-e;ci=np.percentile([q[g.integers(0,n,n)].mean() for _ in range(3000)],[2.5,97.5]);print('%-34s miss %.2f lean %+.2f worst %.1f | first 14 %.2f last 7 %.2f | gain 95%% %.2f..%.2f | scaled left out %.2f'%(nm,e.mean(),(p-t).mean(),e.max(),e[:14].mean(),e[14:].mean(),*ci,loofac(p,t)))
show('RHR today',base,y,base)
show('median asleep, new window',[np.median(h[~a]) for h,a,*_ in Q],y,base);show('mean asleep',[h[~a].mean() for h,a,*_ in Q],y,base)
for t in(.85,.9,.95): show('mean of lowest %d %%'%(100*t),[np.sort(h[~a])[:int(t*(~a).sum())].mean() for h,a,*_ in Q],y,base)
for t in(1.25,1.5,2,3): show('mean, steady < %.2f'%t,[h[~a&(s<t)].mean() for h,a,s,*_ in Q],y,base)
show('still half-minutes only',[h[m<.012].mean() for h,a,s,e,m in Q],y,base)
def rel(h,a,s): # deep and light: not REM guess
    return h[~a&(s<np.quantile(s,.8))].mean()
show('calmest 80 % by spread',[rel(h,a,s) for h,a,s,*_ in Q],y,base)
print();show('HRV today',hb,v,hb)
def H(sel,e): 
    w=[]
    for a in range(0,len(e)-9,10):
        j=[k for k in range(a,a+10) if sel[k]]
        if len(j)<8: continue
        r=rmssd([z for k in j for z in e[k].rr]); 
        if r: w.append(np.log(r))
    return np.exp(np.mean(w)) if w else np.nan
show('asleep, new window',[H(~a,e) for h,a,s,e,m in Q],v,hb)
for t in(1.25,1.5,2,2.5,3): show('steady < %.2f'%t,[H(~a&(s<t),e) for h,a,s,e,m in Q],v,hb)
for t in(.4,.6,.8): show('calmest %d %% by spread'%(100*t),[H(~a&(s<np.quantile(s,t)),e) for h,a,s,e,m in Q],v,hb)
