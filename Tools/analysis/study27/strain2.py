from strain import *
R=[(n['off'],n['rhr']) for n in N if n['rhr']]
def ref(t,w=None,al=None,med=False):
    P=[v for o,v in R if o<=t+3600]
    if not P: return 63
    if al: 
        m=P[0]
        for v in P[1:]: m+=al*(v-m)
        return m
    P=P[-w:]; return stt.median(P) if med else mean(P)
tt=[]
for c in C:
    if not c['end'] or not c['strain']: continue
    e=band.cut(c['start'],c['end']); h=[x for x in e if x['bpm']]
    if len(h)*30/(c['end']-c['start'])>.93: tt.append(c['off'] or c['start'])
for a in A:
    e=[x for x in band.cut(a['on'],a['off']) if x['bpm']]
    if len(e)*30/(a['off']-a['on'])>.85: tt.append(a['on'])
assert len(tt)==len(Z)
import strain
def use(**k):
    global Z
    for i,z in enumerate(Z): Z[i]=z[:4]+(ref(tt[i],**k),)+z[5:]
def T_(k,fl,mx=195): return lambda z:expo(z,mx,fl,k,4)
print('which resting heart rate (exp k4 floor .31, max 195 from age)')
for nm,k in (('last night',dict(w=1)),('last 3',dict(w=3)),('last 7',dict(w=7)),('last 14',dict(w=14)),('last 28',dict(w=28)),('median 28',dict(w=28,med=True)),('running .1',dict(al=.1)),('running .2',dict(al=.2))): use(**k); strain.Z=Z; report(nm,T_(4,.31),lo,[3.4,5,.03])
use(w=28); strain.Z=Z
print('curves through zero (no strain without load)')
for k in (3,4,5,6):
    for fl in (.28,.31): report('exp k%d floor %.2f, a ln(1+T/b)'%(k,fl),T_(k,fl),lg,[4,3])
print('smooth floor instead of a hard one')
for c0,wd in ((.31,.03),(.33,.04),(.36,.05)):
    def g(z,c0=c0,wd=wd): x=res(z[1],z[4],195); return .5*(np.exp(4*(x-.5))/(1+np.exp(-(x-c0)/wd))).sum()
    report('soft %.2f/%.2f a ln(1+T/b)'%(c0,wd),g,lg,[4,3])
T=np.array([ban(z,195,.25,1.92,4) for z in Z]); e=3.1*np.log1p(T/3)-y; print('shipped curve, only the resting rate changed: days %.2f acts %.2f'%(abs(e[isd]).mean(),abs(e[~isd]).mean()),' '.join('%s:%+.1f'%z for z in zip(dl,e[isd])))
use(w=28); x=report('CHOSEN exp k4 floor .31',T_(4,.31),lo,[3.4,5,.03]); print(' '.join('%s:%+.1f'%z for z in zip(dl,x[isd]))); print('smallest load',min(T_(4,.31)(z) for z in Z))
