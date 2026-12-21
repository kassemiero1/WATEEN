import json,csv,math,itertools,datetime as dt,statistics as s
TZ=dt.timezone(dt.timedelta(hours=3)); ref=dt.datetime(2001,1,1,tzinfo=dt.timezone.utc)
N=json.load(open('bk21/band/nights.json'))
W={r['Wake onset'][:10]:r for r in csv.DictReader(open('wh20/physiological_cycles.csv')) if r['Wake onset']}
def nights(src):
    out=[]
    for x in N:
        d=(ref+dt.timedelta(seconds=x['outOfBed'])).astimezone(TZ).strftime('%Y-%m-%d'); w=W.get(d)
        if src=='band': out.append((d,x['rmssd'],x['restingHR'],x['respiratoryRate'],w))
        elif src=='bandHRVwhoop' and w: out.append((d,float(w['Heart rate variability (ms)']),x['restingHR'],x['respiratoryRate'],w))
        elif src=='bandRESPwhoop' and w: out.append((d,x['rmssd'],x['restingHR'],float(w['Respiratory rate (rpm)']),w))
        elif w: out.append((d,float(w['Heart rate variability (ms)']),float(w['Resting heart rate (bpm)']),float(w['Respiratory rate (rpm)']),w))
    return out
def feats(src):
    L=nights(src); rows=[]
    for i,(d,h,r,b,w) in enumerate(L):
        past=L[max(0,i-30):i]
        if not w or not w['Recovery score %'] or len(past)<3: continue
        ln=[math.log(p[1]) for p in past]; rh=[p[2] for p in past]; rr=[p[3] for p in past]
        m7=s.median([p[1] for p in past[-7:]]); m30=s.median([p[1] for p in past])
        rows.append(dict(d=d,rec=float(w['Recovery score %']),sp=float(w['Sleep performance %']),
          hz=(math.log(h)-s.mean(ln))/max(s.stdev(ln),0.15),rz=(r-s.mean(rh))/max(s.stdev(rh),2),
          bz=(b-s.mean(rr))/max(s.stdev(rr),0.3),a=math.log(h/m7),b=math.log(h/m30)))
    return rows
cur=lambda z: min(99,max(1,round(100/(1+math.exp(-(0.35+0.9*z))))))
def blend(r,k7=0,m=None,bw=0.3,up=1.0):
    bz=r['bz'] if m is None else max(0,r['bz']-m)
    hz=r['hz']+k7*(r['a']-r['b'])/0.15
    hz=hz*up if hz>0 else hz
    return 0.3*hz-0.3*r['rz']+0.5*(r['sp']-70)/15-bw*bz
def mae(rows,**p): return s.mean(abs(cur(blend(r,**p))-r['rec']) for r in rows)
def loo(rows,grid):
    e=[]
    for k in range(len(rows)):
        tr=rows[:k]+rows[k+1:]; best=min(grid,key=lambda p:mae(tr,**p)); e.append(abs(cur(blend(rows[k],**best))-rows[k]['rec']))
    return s.mean(e)
if __name__=='__main__':
    G7=[dict(k7=k) for k in (0,0.1,0.2,0.3,0.4,0.5,0.7,1.0)]
    GM=[dict(m=m) for m in (None,0,0.5,1.0,1.5,2.0)]
    GB=[dict(m=m,bw=bw) for m in (None,0,0.5,1,1.5) for bw in (0.2,0.3,0.4,0.6)]
    GU=[dict(up=u) for u in (0.8,1.0,1.2,1.4,1.6)]
    GA=[dict(k7=k,m=m) for k in (0,0.2,0.4,0.7) for m in (None,0,0.5,1.0,1.5)]
    for src in ('band','bandHRVwhoop','bandRESPwhoop','whoop'):
        R=feats(src)
        print(f'\n== inputs: {src}  days {len(R)}  current {mae(R):.2f}')
        for name,G in (('7-vs-30 HRV',G7),('breathing one-sided',GM),('breathing margin+weight',GB),('faster rise above',GU),('7v30 + breathing',GA)):
            best=min(G,key=lambda p:mae(R,**p))
            d20=[cur(blend(r,**best)) for r in R if r['d']=='2026-12-20']
            print(f'  {name:24s} fit-all {mae(R,**best):.2f} {best}  held-out {loo(R,G):.2f}  20Dec {d20}')
