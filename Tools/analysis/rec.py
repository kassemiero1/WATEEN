import sys,math,itertools,statistics as stt; sys.path.insert(0,'.')
from lib import *
S,C=whoop(); C=sorted(C,key=lambda c:c['start'])
rows=[]
for i,c in enumerate(C):
    prev=C[max(0,i-30):i]
    if len(prev)<3: continue
    ln=[math.log(p['hrv']) for p in prev]; rh=[p['rhr'] for p in prev]; rr=[p['rr'] for p in prev]
    z=lambda v,xs,fl:(v-mean(xs))/max(sd(xs),fl)
    rows.append(dict(d=dt.datetime.fromtimestamp(c['start'],TZ).strftime('%m-%d'),rec=c['rec'],hz=z(math.log(c['hrv']),ln,0.15),rz=z(c['rhr'],rh,2),bz=z(c['rr'],rr,0.3),sp=c['perf']))
def score(r,w):
    v=55+20*(w[0]*r['hz']-w[1]*r['rz']+w[2]*(r['sp']-70)/15-w[3]*r['bz']); return min(99,max(1,round(v)))
std=(0.30,0.30,0.50,0.30)
print('days',len(rows))
for r in rows: print(r['d'],'whoop',r['rec'],'wateen formula',score(r,std))
print('standard weights MAE',round(stt.mean(abs(score(r,std)-r['rec']) for r in rows),2))
G=list(itertools.product([0.2,0.3,0.4,0.5,0.6],[0.0,0.1,0.2,0.3,0.4],[0.3,0.4,0.5,0.6,0.7],[0.0,0.1,0.2,0.3,0.4]))
m=lambda w,ex=None: stt.mean(abs(score(r,w)-r['rec']) for j,r in enumerate(rows) if j!=ex)
b=min(G,key=m); print('best',b,round(m(b),2))
lo=[abs(score(rows[k],min(G,key=lambda w:m(w,k)))-rows[k]['rec']) for k in range(len(rows))]
print('LOO fitted',round(stt.mean(lo),2),' standard',round(m(std),2))
print('---- mapping shapes')
def zc(r,w=std): return w[0]*r['hz']-w[1]*r['rz']+w[2]*(r['sp']-70)/15-w[3]*r['bz']
for r in rows: print(r['d'], r['rec'], round(zc(r),2))
def lin(r,p): return min(99,max(1,round(p[0]+p[1]*zc(r))))
def logi(r,p): return min(99,max(1,round(100/(1+math.exp(-(p[1]*zc(r)+p[0]))))))
for name,f,G2 in (('linear',lin,list(itertools.product(range(45,66,1),range(14,33,1)))),('logistic',logi,list(itertools.product([x/20 for x in range(-10,11)],[x/20 for x in range(10,50)])))):
    mm=lambda p,ex=None: stt.mean(abs(f(r,p)-r['rec']) for j,r in enumerate(rows) if j!=ex)
    b=min(G2,key=mm)
    lo=[abs(f(rows[k],min(G2,key=lambda p:mm(p,k)))-rows[k]['rec']) for k in range(len(rows))]
    print(name,'best',b,round(mm(b),2),'LOO',round(stt.mean(lo),2))
