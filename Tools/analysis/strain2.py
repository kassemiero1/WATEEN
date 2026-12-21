import io,contextlib,sys,statistics as stt,math,itertools,csv; sys.path.insert(0,'.')
with contextlib.redirect_stdout(io.StringIO()):
    from strain import *
p=lambda s: dt.datetime.strptime(s,'%Y-%m-%d %H:%M:%S').replace(tzinfo=TZ).timestamp()
WK=[]
for r in csv.DictReader(open(B+'wh19/workouts.csv')):
    s,e=p(r['Workout start time']),p(r['Workout end time'])
    ep=[x for x in E if s<=x['t']<e]
    if len(ep)<(e-s)/30*0.85: continue
    WK.append((float(r['Activity Strain']),ep))
DY=[(c['strain'],e) for c,e in rows]
print(len(DY),'days',len(WK),'workouts')
rest,mx=64,195
def hrrs(e): return [max(0,min(1,(x['bpm']-rest)/(mx-rest))) for x in e if x['bpm']]
DYh=[(s,hrrs(e)) for s,e in DY]; WKh=[(s,hrrs(e)) for s,e in WK]
def T(h,b,f0):
    return sum(0.5*x*0.64*math.exp(b*x) for x in h if x>f0)
def fitkc(items,b,f0):
    best=None
    for k in [x/10 for x in range(15,60,1)]:
        for c in [0.5,1,2,3,5,8,12,20,30,50]:
            err=stt.mean(abs(k*math.log(1+T(h,b,f0)/c)-s) for s,h in items)
            if best is None or err<best[0]: best=(err,k,c)
    return best
ALL=DYh+WKh
for b in (1.92,2.5,3.0,3.5,4.0):
    for f0 in (0,0.1,0.2,0.3):
        e,k,c=fitkc(ALL,b,f0)
        dd=stt.mean(abs(k*math.log(1+T(h,b,f0)/c)-s) for s,h in DYh); ww=stt.mean(abs(k*math.log(1+T(h,b,f0)/c)-s) for s,h in WKh)
        print(f'b {b} floor {f0}: k {k} c {c} all {e:.2f} days {dd:.2f} workouts {ww:.2f}')
