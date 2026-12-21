import sys,math,statistics as s,io,contextlib,runpy,itertools
with contextlib.redirect_stdout(io.StringIO()):
    g=runpy.run_path('s20/rec21.py'); h=runpy.run_path('s20/rec.py')
W=[r for r in h['rows']]           # WHOOP inputs
V=g['rows']                        # Wateen inputs
cur=lambda z,a=0.35,b=0.9: min(99,max(1,round(100/(1+math.exp(-(a+b*z))))))
zW=lambda r,w: w[0]*r['hz']-w[1]*r['rz']+w[2]*(r['sp']-70)/15-w[3]*r['bz']
def zV(r,w):
    return w[0]*r['h'][0]/max(r['h'][1],0.15)-w[1]*r['r'][0]/max(r['r'][1],2)+w[2]*(r['sp']-70)/15-w[3]*r['b'][0]/max(r['b'][1],0.3)
G=list(itertools.product([0.2,0.3,0.4,0.5,0.6],[0.0,0.1,0.2,0.3],[0.3,0.4,0.5,0.6,0.7],[0.0,0.1,0.2,0.3]))
mW=lambda w,ex=None: s.mean(abs(cur(zW(r,w))-r['rec']) for j,r in enumerate(W) if j!=ex)
mV=lambda w,ex=None: s.mean(abs(cur(zV(r,w))-r['rec']) for j,r in enumerate(V) if j!=ex)
std=(0.3,0.3,0.5,0.3)
print('days',len(W),len(V))
print('standard: whoop',round(mW(std),2),'wateen',round(mV(std),2))
lo=[abs(cur(zW(W[k],min(G,key=lambda w:mW(w,k))))-W[k]['rec']) for k in range(len(W))]
print('fit on whoop inputs, LOO whoop',round(s.mean(lo),2),'best',min(G,key=mW),round(mW(min(G,key=mW)),2))
b=min(G,key=mW); print(' that best on wateen inputs',round(mV(b),2))
# fit weights on WHOOP inputs, test on Wateen inputs per day held out
lo2=[abs(cur(zV(V[k],min(G,key=lambda w:s.mean(abs(cur(zW(r,w))-r['rec']) for r in W if r['d']!=V[k]['d']))))-V[k]['rec']) for k in range(len(V))]
print('fit on whoop inputs (day held out), tested on wateen inputs',round(s.mean(lo2),2))
for w in ((0.4,0.1,0.6,0.2),(0.4,0.2,0.5,0.2),(0.35,0.2,0.5,0.25),(0.4,0.15,0.55,0.2)):
    print(w,'whoop',round(mW(w),2),'wateen',round(mV(w),2),'20Dec whoop-in',cur(zW(W[-1],w)),'wateen-in',cur(zV(V[-1],w)))
