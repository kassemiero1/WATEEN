from edge2 import *
g=np.random.default_rng(0); o=np.argsort([d[i]['a'] for i in IX]); IY=[IX[k] for k in o]; iso=isn[o]; n=len(IY)
E_=[rule(i,.012,10,.5) for i in IY]; Y=np.array([d[i]['awake'] for i in IY]); S_=np.array([d[i]['asleep'] for i in IY])
W_=[]
for i,(a,b) in zip(IY,E_): t,mv,h=ARR[i];h=np.where(np.isnan(h[a:b]),np.nanmedian(h[a:b]),h[a:b]);W_.append((mv[a:b],h-np.median(h)))
def aw(m,k,k2,mode):
    v=[]
    for mv,h in W_:
        z=(mv>m)&(h>k)
        if k2 is not None:
            z=z.copy()
            for q in range(1,len(z)):
                if z[q-1] and not z[q] and h[q]>k2: z[q]=True
            if mode=='both':
                for q in range(len(z)-2,-1,-1):
                    if z[q+1] and not z[q] and h[q]>k2: z[q]=True
        v.append(z.sum()/2)
    return np.array(v)
bed=np.array([(b-a)/2 for a,b in E_]); C={(m,k,k2,mo):aw(m,k,k2,mo) for m in(.02,.03,.04,.05,.06) for k in(-99,0,2,4,6) for k2,mo in[(None,'')]+[(q,z) for q in(4,6,8,10,12,14) for z in('after','both')]}
K=list(C);A1=np.array([abs(C[k]-Y) for k in K]);A2=np.array([abs(bed-C[k]-S_) for k in K])
for k in np.argsort(A1.mean(1))[:10]: print(K[k],'awake %.1f nights %.1f lean %+.1f | asleep %.1f nights %.1f'%(A1[k].mean(),A1[k][iso].mean(),(C[K[k]]-Y).mean(),A2[k].mean(),A2[k][iso].mean()))
print('without the follow-on:',min((A1[j].mean(),str(K[j])) for j in range(len(K)) if K[j][2] is None))
def nest(ks):
    for lab,F in(('left out',[(i,np.delete(np.arange(n),i)) for i in range(n)]),('earlier only',[(i,np.arange(i)) for i in range(12,n)])):
        p=[ks[A1[ks][:,tr].mean(1).argmin()] for i,tr in F]; j=[i for i,_ in F]; e=np.array([A1[a,i] for a,i in zip(p,j)]); f=np.array([A2[a,i] for a,i in zip(p,j)]); w=iso[j]; print('  ',lab,'awake %.1f nights %.1f | asleep %.1f nights %.1f worst %.0f'%(e.mean(),e[w].mean(),f.mean(),f[w].mean(),f.max()))
print('chosen fairly, movement only');nest(np.array([j for j in range(len(K)) if K[j][2] is None]));print('chosen fairly, with follow-on');nest(np.arange(len(K)))
