from chain2 import *
cs={(r['Sleep onset']):r['Sleep consistency %'] for r in csv.DictReader(open(WH+'/sleeps.csv'))}
for s in S_:
    v=cs.get(dt.datetime.fromtimestamp(s['on'],TZ).strftime('%Y-%m-%d %H:%M:%S')); s['cons']=float(v) if v else None
w=(0.3446,0.2226,0.5570,0.2132); B=482/60
for nm,k in [('committed now',dict(gap=30,cons=0,sleepf=0)),('+40 h gap',dict(cons=0,sleepf=0)),('+consistency',dict(sleepf=0)),('+sleep score',dict())]:
    print(nm,run(M2(band,N,days,base=B,w=w,**k),('need','reg','perf','rec') if nm!='+40 h gap' else ())[0])
