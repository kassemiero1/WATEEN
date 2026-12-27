import io,contextlib
with contextlib.redirect_stdout(io.StringIO()):
    from strain2 import *
rowsz={}
for r in csv.DictReader(open(WH+'/workouts.csv')):
    on=dt.datetime.strptime(r['Workout start time'],'%Y-%m-%d %H:%M:%S').replace(tzinfo=TZ).timestamp(); off=dt.datetime.strptime(r['Workout end time'],'%Y-%m-%d %H:%M:%S').replace(tzinfo=TZ).timestamp()
    rowsz[on]=(off,[float(r['HR Zone %d %%'%k]) for k in range(1,6)])
def z28(t): return ref(t,w=28)
print('zone share error per workout (points, zones 1-3+below), by assumed max heart rate')
for lab,rf in (('last night',lambda t:ref(t,w=1)),('28 nights',z28)):
    o=[]
    for mx in range(180,206,2):
        E=[]
        for on,(off,z) in rowsz.items():
            h=np.array([x['bpm'] for x in band.cut(on,off) if x['bpm']]); 
            if len(h)*30/(off-on)<.85: continue
            r=rf(on); x=(h-r)/(mx-r); mine=[100*np.mean((x>=a)&(x<b)) for a,b in ((.4,.6),(.6,.7),(.7,.8))]; E.append(sum(abs(m-w) for m,w in zip(mine,z[:3])))
        o.append('%d:%.0f'%(mx,np.mean(E)))
    print(lab,' '.join(o))
use(w=28); y0=y
for mx in (186,188,190,192,194): 
    T=np.array([expo(z,mx,.31,5.99,4) for z in Z]); e=3.76+8.53*np.log1p(.0106*T)-y; print('strain, outside curve, max',mx,'days %.2f acts %.2f'%(abs(e[isd]).mean(),abs(e[~isd]).mean()))
# choose max HR on strain only without the held-out day
from collections import Counter
P={mx:3.76+8.53*np.log1p(.0106*np.array([expo(z,mx,.31,5.99,4) for z in Z]))-y for mx in range(184,200)}
l=[];pk=[]
for i in range(len(y)):
    m=np.arange(len(y))!=i; mx=min(P,key=lambda k:abs(P[k][m]).mean()); pk.append(mx); l.append(abs(P[mx][i]))
l=np.array(l); print('only max heart rate fitted, held out: days %.2f acts %.2f'%(l[isd].mean(),l[~isd].mean()),Counter(pk))
top=sorted((max(x['bpm'] for x in band.cut(c['start'],c['end']) if x['bpm']) for c in C if c['end'] and band.cut(c['start'],c['end'])),reverse=True)[:3]; print('highest 30 s averages seen',np.round(top))
