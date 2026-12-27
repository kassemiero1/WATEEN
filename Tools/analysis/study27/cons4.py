src=open('cons.py').read().split("def ev(")[0]; exec(src)
v=V['all']
def feats(i,K):
    e=main[i][1]; a=v[e-1440:e]; q=[]
    for k in range(1,K+1):
        b=v[e-1440*(k+1):e-1440*k]; q.append(200*(a==b).mean()-100 if b.any() else np.nan)
    return q
def pred(i,K,d):
    q=np.array(feats(i,K)); w=d**np.arange(K); ok=~np.isnan(q); return (w[ok]*q[ok]).sum()/w[ok].sum()
from itertools import product
res=[]
for K,d in product((3,4,5,6,7),(1,.9,.8,.7,.6,.5)):
    x=np.array([pred(i,K,d) for i in idx]); l=[]
    for k in range(len(x)):
        m=np.arange(len(x))!=k; b,a=np.polyfit(x[m],y[m],1); l.append(a+b*x[k]-y[k])
    b,a=np.polyfit(x,y,1); z=(x*y).sum()/(x*x).sum(); res.append((abs(np.array(l)).mean(),K,d,round(a,1),round(b,3),'through zero x%.2f miss %.2f'%(z,abs(z*x-y).mean())))
for r in sorted(res)[:8]: print(r)
# nested: choose K,d,a,b without the night
l=[]
for k in range(len(y)):
    m=np.arange(len(y))!=k; best=None
    for K,d in product((3,4,5,6,7),(1,.9,.8,.7,.6,.5)):
        x=np.array([pred(i,K,d) for i in idx]); b,a=np.polyfit(x[m],y[m],1); s=abs(a+b*x[m]-y[m]).mean()
        if best is None or s<best[0]: best=(s,a+b*x[k])
    l.append(best[1]-y[k])
print('nested held-out %.2f'%abs(np.array(l)).mean(),np.round(l,1))
