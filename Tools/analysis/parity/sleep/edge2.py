from edge import *
def rule(i,fl=.012,R=10,sh=.4,lim=120,w=10,after=0):
    """First: from the app's own start, back while each 5 minutes stays mostly still. The sleep opens with R still half-minutes and closes with R still ones."""
    q=BASE[i];t,mv,h=ARR[i];st=mv<fl;o=int(np.searchsorted(t,q['fell']));z=int(np.searchsorted(t,q['out']))
    lo=o
    while lo>0 and o-lo<lim and t[lo]-t[lo-1]<=60 and st[lo-1:lo-1+w].mean()>=sh: lo-=1
    hi=z
    while hi<len(t) and hi-z<lim and t[hi]-t[hi-1]<=60 and st[max(0,hi-w+1):hi+1].mean()>=sh: hi+=1
    runs=[];k=lo
    # a still run may begin before lo / end after hi: take whole runs touching the stretch
    while k<hi:
        if not st[k]: k+=1; continue
        a=k
        while a>0 and st[a-1] and k==lo: a-=1
        b=k
        while b<len(st) and st[b] and t[b]-t[b-1]<=60: b+=1
        if b==k: b=k+1
        if b-a>=R: runs.append((a,b))
        k=b
    if not runs: return o,z
    return runs[0][0],runs[-1][1]
def run(p):
    r=[]
    for i in IX: s,e=rule(i,*p);t=ARR[i][0];r.append(((t[s]-d[i]['a'])/60,(t[e-1]+30-d[i]['b'])/60))
    return p,np.array(r)
if __name__=='__main__':
    P=[(f,R,s) for f in(.009,.012,.016,.022) for R in(6,8,10,12,16) for s in(.3,.4,.5,.6,.7)]
    with ProcessPoolExecutor(4) as X: Q=list(X.map(run,P,chunksize=6))
    A=lambda v:'nights %.1f naps %.1f worst %.0f within 1 min %d of %d'%(abs(v[isn]).mean(),abs(v[~isn]).mean(),abs(v).max(),(abs(v)<=1).sum(),len(v))
    for c,nm in((0,'START'),(1,'WAKE')):
        for p,r in sorted(Q,key=lambda q:abs(q[1][:,c]).mean())[:5]: print(nm,p,A(r[:,c]))
    r=dict(Q)[(.012,10,.5)]
    print('plain choice (.012, 5 min, half still)'); print('start',A(r[:,0]));print('wake ',A(r[:,1]))
    for v,i in zip(r,IX):
        if abs(v).max()>1.5: print('  ',d[i]['day'],'nap' if d[i]['nap'] else '','start %+.1f wake %+.1f'%tuple(v))
