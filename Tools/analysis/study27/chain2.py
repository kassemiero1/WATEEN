import sys; sys.path.insert(0,'..')
from wateen import *
import wateen as W
# The rule before 27 Dec 2026: overlap over union of last night's clock window and each night's before.
def _mask(a, b):
    st=dt.datetime.fromtimestamp(a,TZ); s0=st.hour*60+st.minute; return {(s0+k)%1440 for k in range(int(round((b-a)/60)))}
def regularity(n, prev):
    t=_mask(n['fell'],n['off']); return 100*mean([len(t&x)/len(t|x) for x in [_mask(p['fell'],p['off']) for p in prev]])
band=Band(); N=load_nights(band); days=load_days(); S_,C,A=whoop()
# the joined night
for i,n in enumerate(N):
    if day(n['off'])=='2026-12-27': N[i]={**n,**{k:v for k,v in analyze(band.cut(n['on']-5*3600,n['off']+1800)).items()}}
# strains by the new formula, whole tracking days
def usual(i): P=[p['rhr'] for p in N[:i] if p['rhr']][-30:]; return mean(P) if P else N[i]['rhr']
for i,n in enumerate(N):
    if n['src']: continue
    end=N[i+1]['fell'] if i+1<len(N) else n['off']+16*3600
    e=band.cut(n['fell'],end); d=days.get(day(n['off']))
    if d and len(e)>20: d['strain']=round(strain(load(e,usual(i),195)),1)
class M2(Model):
    """gap: hours a debt and its naps may span; cons, sleepf: new rules."""
    def __init__(s,*a,gap=40,cons=True,sleepf=True,rec=None,**k): super().__init__(*a,**k); s.gap,s.cons,s.sf,s.recf=gap,cons,sleepf,rec
    def score(s,i):
        n=s.N[i]; upto=[j for j in range(i+1) if j==i or (s.N[j]['off']<=n['on'] and day(s.N[j]['off'])!=day(n['off']))]
        kept=[upto[k] for k in night_naps([s.N[j] for j in upto],s.split)]; dropped=[s.N[j] for j in upto if j not in kept]; before=[s.N[j] for j in kept if j!=i]
        def gn(a,b):
            cuts=[d for d in dropped if d['on']>=a-1800 and d['off']<=b]; out=[]; x=a
            for d in cuts: out+=s.naps(x,d['on'])+[(d['fell'],d['fell']+60*d['asleep'])]; x=d['off']+1800
            return out+s.naps(x,b)
        near=lambda p,c:c['on']-p['off']<s.gap*3600
        chain=[]
        for p in reversed(before):
            if len(chain)==4 or not near(p,chain[-1] if chain else n): break
            chain.append(p)
        chain.reverse(); debt=0
        ix={id(b):k for k,b in enumerate(before)}
        for k,c in enumerate(chain):
            q=ix[id(c)]; pv=before[q-1] if q and near(before[q-1],c) else None
            sx=s.strain(pv['off'] if pv else c['on']-12*3600); a=(pv['off'] if pv else c['on']-16*3600)+1800
            debt=carried(max(1,s.base+(strain_h(sx) if sx else 0)+debt-sum(y-x for x,y in gn(a,c['on']))/3600),c['asleep']/60)
        pv=chain[-1] if chain else None; a=(pv['off'] if pv else n['on']-16*3600)+1800; naps=gn(a,n['on'])
        st=s.strain(pv['off'] if pv else midnight(n['off'])-43200)
        need=max(1,s.base+(strain_h(st) if st else 0)+debt-sum(y-x for x,y in naps)/3600)*60
        past=[s.N[j] for j in range(i)]
        if s.cons:
            sl=[(p['fell'],p['off']) for p in past[-8:]]+[(n['fell'],n['off'])]
            allp=[p for p in past if p['off']>n['off']-6*86400]; xs=[p for q in zip(allp,allp[1:]+[n]) for p in gn(q[0]['off']+1800,q[1]['on'])]
            reg=consistency(sl+xs,n['off'])
        else: reg=regularity(n,past[-4:]) if past else None
        q=min(1,n['asleep']/need)
        if s.sf: perf=78.2/(1+math.exp(-8.2*(q-.411)))+.125*((40 if reg is None else reg)-40)+.25*(n['eff']*100-96)
        else: perf=71/(1+math.exp(-8.35*(q-.449)))+.19*(45 if reg is None else reg)+.37*n['eff']*100-33.8
        perf=min(100,max(0,perf)); rec=None; P=past[-30:]
        if len(P)>=3 and n['hrv']:
            zz=lambda v,x,fl:(v-mean(x))/max(sd(x),fl)
            z=dict(h=zz(math.log(n['hrv']),[math.log(p['hrv']) for p in P],.15),r=zz(n['rhr'],[p['rhr'] for p in P],2),b=zz(n['resp'],[p['resp'] for p in P if p['resp']],.3) if n['resp'] else 0)
            v=[math.log(p['hrv']) for p in past[-14:]]; z['h14']=(math.log(n['hrv'])-mean(v))/max(sd(v),.15)
            v=[math.log(p['hrv']) for p in past]; w=[.9**(len(v)-1-k) for k in range(len(v))]; z['ew']=(math.log(n['hrv'])-sum(a*b for a,b in zip(v,w))/sum(w))/.17
            rec=recovery(z,round(perf),s.w) if not s.recf else s.recf(z,perf,reg)
        else: z=None
        return dict(need=need,debt=debt*60,nap=sum(y-x for x,y in naps)/60,reg=reg,perf=perf,rec=rec,z=z,eff=n['eff']*100)
def consistency(sleeps,off,K=4,d=.7):
    e=int(off//60); v=np.zeros(1440*(K+1),bool); o=e-1440*(K+1)
    for a,b in sleeps:
        a,b=max(0,int(a//60)-o),min(len(v),int(b//60)-o)
        if b>a: v[a:b]=1
    t=v[-1440:]; w=[];x=[]
    for k in range(1,K+1):
        p=v[1440*(K-k):1440*(K-k+1)]
        if p.any(): x.append(200*(t==p).mean()-100); w.append(d**(k-1))
    return min(100,max(0,5+.757*np.dot(x,w)/sum(w))) if w else None
import numpy as np
f=lambda t:dt.datetime.fromtimestamp(t,TZ).strftime('%m-%d')
def run(M,show=()):
    e={k:[] for k in('need','reg','perf','rec')}; rows=[]
    for i,n in enumerate(N):
        s=next((s for s in S_ if not s['nap'] and abs(s['off']-n['off'])<3600),None); c=next((c for c in C if c['off'] and abs(c['off']-n['off'])<3600),None)
        if n['src'] or not s or not c: continue
        r=M.score(i); r['d']=f(n['off']); r['w']=dict(need=s['need'],reg=s.get('cons'),perf=s['perf'],rec=c['rec']); rows.append(r)
        for k in e:
            if r[k] is not None and r['w'][k] is not None: e[k].append((r['d'],r[k]-r['w'][k]))
    for k in show: print('   ',k,' '.join('%s:%+.0f'%x for x in e[k]))
    late=lambda v:[x for d,x in v if d>='12-20']
    return ' '.join('%s %.2f (rms %.1f, from 20 Dec %.2f)'%(k,mean([abs(x) for _,x in v]),mean([x*x for _,x in v])**.5,mean([abs(x) for x in late(v)])) for k,v in e.items() if v),rows
