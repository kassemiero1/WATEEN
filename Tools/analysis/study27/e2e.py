"""Whole chain on the band's own data, nights to 24 Dec: shipped vs proposed."""
import sys; sys.path.insert(0,'..')
from wateen import *
f2=lambda s:9.57*s**-.28*math.exp(.156*s)
class New(Model):
    def __init__(s,*a,q=(.56,.5,.6),needrule=True,sleep=True,recov=True,**k): super().__init__(*a,**k); s.q=q; s.nr,s.sl,s.rc=needrule,sleep,recov
    def fs(s,x): return f2(max(.5,x))/60 if x else 0
    def score(s,i):
        n=s.N[i]; old=super().score(i)
        upto=[j for j in range(i+1) if j==i or (s.N[j]['off']<=n['on'] and day(s.N[j]['off'])!=day(n['off']))]
        kept=[upto[k] for k in night_naps([s.N[j] for j in upto],s.split)]; dropped=[s.N[j] for j in upto if j not in kept]; before=[s.N[j] for j in kept if j!=i]
        def gap(a,b):
            cuts=[d for d in dropped if d['on']>=a-1800 and d['off']<=b]; out=[]; x=a
            for d in cuts: out+=s.naps(x,d['on'])+[(d['fell'],d['fell']+60*d['asleep'])]; x=d['off']+1800
            return out+s.naps(x,b)
        prev=before[-1] if before and n['on']-before[-1]['off']<30*3600 else None
        debt=0; cap=127/60
        if prev:
            pw=before[-5]['off'] if len(before)>4 else None
            for k in range(max(0,len(before)-4),len(before)):
                c=before[k]; a=(before[k-1]['off'] if k else c['on']-16*3600)+1800; sx=s.strain(pw or c['on']-12*3600)
                nd=max(1,s.base+s.fs(sx)+debt-sum(y-x for x,y in gap(a,c['on']))/3600); short=max(0,nd-c['asleep']/60)
                debt=min(cap,short*(9/14 if c['asleep']/60/nd>.57 else .5)); pw=c['off']
        st=s.strain(midnight(n['off'])-43200); a=(prev['off'] if prev else n['on']-16*3600)+1800
        need=max(1,s.base+s.fs(st)+debt-sum(y-x for x,y in gap(a,n['on']))/3600)*60 if s.nr else old['need']
        reg=old['reg'];share=min(1,n['asleep']/need)
        perf=78.826/(1+math.exp(-8.022*(share-.413)))+.153*((40 if reg is None else reg)-40) if s.sl else min(100,max(0,71/(1+math.exp(-8.35*(share-.449)))+.19*(45 if reg is None else reg)+.37*n['eff']*100-33.8))
        P=s.N[:i][-14:]; rec=None
        if len(P)>=3 and n['hrv']:
            v=[math.log(p['hrv']) for p in P]; z=(math.log(n['hrv'])-mean(v))/max(sd(v),.15); rec=min(99,max(1,round(100/(1+math.exp(-(s.q[0]+s.q[1]*z+s.q[2]*(perf-70)/15))))))
            if not s.rc: rec=recovery(old['z'],round(perf),s.w)
        return dict(need=need,debt=debt*60,perf=perf,rec=rec,reg=reg)
if __name__=='__main__':
    band=Band(); N=load_nights(band); days=load_days(); S,C,A=whoop()
    def run(M,show=0):
        e={k:[] for k in('need','perf','rec')}; line=[]
        for i,n in enumerate(N):
            s=next((s for s in S if not s['nap'] and abs(s['off']-n['off'])<3600),None); c=next((c for c in C if c['off'] and abs(c['off']-n['off'])<3600),None)
            if n['src'] or not s or not c: continue
            r=M.score(i); e['need'].append(r['need']-s['need']); e['perf'].append(r['perf']-s['perf'])
            if r['rec']: e['rec'].append(r['rec']-c['rec']); line.append('%s:%+d'%(day(n['off'])[5:],e['rec'][-1]))
        if show: print('    ',' '.join(line))
        return ['%.2f'%mean([abs(x) for x in v]) for v in e.values()]
    print('                         need  sleep%  recovery (17)')
    print('shipped                ',run(Model(band,N,days),1) if 0 else run(New(band,N,days,needrule=0,sleep=0,recov=0),1))
    for b in (453.6/60,471.8/60,462/60): print('need rule, base %.2f h  '%b,run(New(band,N,days,base=b,sleep=0,recov=0)))
    class Step(New):
        def score(s,i): s.base=(453.6 if day(s.N[i]['off'])<'2026-12-13' else 471.8)/60; return super().score(i)
    print('need rule, both bases  ',run(Step(band,N,days,sleep=0,recov=0)))
    print(' + sleep score         ',run(Step(band,N,days,recov=0)))
    print(' + recovery            ',run(Step(band,N,days),1))
    print('recovery change alone  ',run(New(band,N,days,needrule=0,sleep=0)))
