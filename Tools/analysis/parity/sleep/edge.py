from bench import *
from concurrent.futures import ProcessPoolExecutor
BASE={i:analyze(ep[i],1/3 if d[i]['nap'] else 3.) for i in ep}
IX=[i for i in ep if ok(BASE[i],d[i])]; isn=np.array([not d[i]['nap'] for i in IX])
ARR={i:(np.array([e.t for e in ep[i]]),np.array([e.mv if e.mv is not None else 9. for e in ep[i]]),np.array([e.bpm if e.bpm is not None else np.nan for e in ep[i]])) for i in IX}
def edges(i,fl,sh,run,lim,back=True,fwd=True,w=10):
    """fl: movement that counts as still; sh: share of each 5 minutes that must be still; run: still half-minutes the sleep must open with; lim: furthest, half-minutes."""
    q=BASE[i]; t,mv,h=ARR[i]; still=mv<fl; o=int(np.searchsorted(t,q['fell'])); z=int(np.searchsorted(t,q['out'])); s,e=o,z
    if back:
        j=o; best=o
        while j>0 and o-j<lim and t[j]-t[j-1]<=60:
            j-=1
            if still[j:j+w].mean()<sh: break
            if still[j:j+run].all(): best=j
        s=best
    if fwd:
        j=z; best=z
        while j<len(t) and j-z<lim and t[j]-t[j-1]<=60:
            if still[max(0,j-w+1):j+1].mean()<sh: break
            j+=1
            if still[j-run:j].all(): best=j
        e=best
    return s,e
def run(p):
    r=[]
    for i in IX:
        s,e=edges(i,*p); t=ARR[i][0]; r.append(((t[s]-d[i]['a'])/60,(t[e-1]+30-d[i]['b'])/60))
    return p,np.array(r)
if __name__=='__main__':
    T=np.array([((BASE[i]['fell']-d[i]['a'])/60,(BASE[i]['out']-d[i]['b'])/60) for i in IX])
    P=[(f,s,r,l) for f in(.009,.012,.016,.022) for s in(.4,.5,.6,.7,.8) for r in(2,4,8) for l in(40,80,120)]
    with ProcessPoolExecutor(4) as X: R=list(X.map(run,P,chunksize=12))
    A=lambda v:'nights %.1f naps %.1f worst %.0f'%(abs(v[isn]).mean(),abs(v[~isn]).mean(),abs(v).max())
    print('today start',A(T[:,0]),'| wake',A(T[:,1]))
    for c,nm in((0,'START'),(1,'WAKE')):
        for p,r in sorted(R,key=lambda q:abs(q[1][:,c]).mean())[:6]: print(nm,p,A(r[:,c]),'lean %+.1f'%r[:,c].mean())
        M=np.array([abs(r[:,c]) for p,r in R]); n=M.shape[1]; g=np.random.default_rng(0); o=np.argsort([d[i]['a'] for i in IX]); M=M[:,o]; b=abs(T[o,c])
        e=np.array([M[np.delete(M,i,1).mean(1).argmin(),i] for i in range(n)]); q=b-e; f=np.array([M[M[:,:i].mean(1).argmin(),i] for i in range(12,n)])
        print(' setting chosen without the sleep: %.1f -> %.1f (gain 95%% %.1f..%.1f), earlier only %.1f -> %.1f; over all settings %.1f to %.1f'%(b.mean(),e.mean(),*np.percentile([q[g.integers(0,n,n)].mean() for _ in range(4000)],[2.5,97.5]),b[12:].mean(),f.mean(),M.mean(1).min(),M.mean(1).max()))
        r=sorted(R,key=lambda q:abs(q[1][:,c]).mean())[0][1]; print('  now  ',*('%+.0f'%v for v in T[:,c])); print('  new  ',*('%+.0f'%v for v in r[:,c]))
