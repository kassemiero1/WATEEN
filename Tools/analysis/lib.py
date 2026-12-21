import glob,struct,math,csv,datetime as dt,collections,pickle,os
TZ=dt.timezone(dt.timedelta(hours=3))
B=(__import__('os').environ.get('WATEEN_DATA','data').rstrip('/')+'/')
BK=os.environ.get('BK','bk21'); WH=os.environ.get('WH','wh20')
def decode(b):
    out=[];i=0
    while i<len(b):
        n=b[i];i+=1
        if n<16 or i+n>len(b):break
        r=b[i:i+n];i+=n
        rc=r[5]
        if 6+rc*2+10>n: continue
        rr=[struct.unpack_from('<H',r,6+2*k)[0] for k in range(rc)]
        o=6+rc*2
        steps=struct.unpack_from('<H',r,o)[0];o+=2
        act=r[o];o+=1
        tmp=struct.unpack_from('<h',r,o)[0];o+=2
        motion=r[o];o+=1
        acc=struct.unpack_from('<f',r,o)[0]
        t=struct.unpack_from('<I',r,0)[0]
        out.append(dict(t=t,bpm=r[4] or None,rr=rr,steps=None if steps==0xFFFF else steps,temp=None if tmp==-32768 else tmp/100,
                        motion=None if motion==0xFF else motion,acc=None if math.isnan(acc) else acc))
    return out
def epochs():
    p=B+'s20/epochs_'+BK+'.pkl'
    if os.path.exists(p): return pickle.load(open(p,'rb'))
    recs={}
    for f in sorted(glob.glob(B+BK+'/band/records-*.bin')):
        for r in decode(open(f,'rb').read()):
            k=r['t']
            if k in recs and recs[k]['motion'] is not None and r['motion'] is None: continue
            recs[k]=r
    R=sorted(recs.values(),key=lambda r:r['t'])
    # steps increments
    inc=collections.Counter(); last=lt=lc=None
    for r in R:
        s=r['steps']
        if s is None: continue
        if last is None: last,lt,lc=s,r['t'],r['t']; continue
        rise=s-last
        if rise<0: rise = s+65536-last if (last>60000 and s<5536) else s
        if rise>0:
            gap=r['t']-lt
            since=min(gap,7200) if gap>60 else min(60,max(1,r['t']-lc))
            inc[r['t']//30*30]+=min(rise,int(4*since)); lc=r['t']
        last,lt=s,r['t']
    g=collections.defaultdict(list)
    for r in R: g[r['t']//30*30].append(r)
    E=[]
    for k in sorted(g):
        x=g[k]; hr=[r['bpm'] for r in x if r['bpm']]; acc=[r['acc'] for r in x if r['acc'] is not None]
        tm=[r['temp'] for r in x if r['temp'] is not None]; ms=[r['motion'] for r in x if r['motion'] is not None]
        mode=None
        if ms:
            c=collections.Counter(ms); mode=max(c,key=lambda m:c[m])
        E.append(dict(t=k,bpm=sum(hr)/len(hr) if hr else None,rr=[v for r in x for v in r['rr']],mv=sum(acc)/len(acc) if acc else None,
                      steps=inc.get(k,0),temp=sum(tm)/len(tm) if tm else None,motion=mode,peak=max(hr) if hr else None,n=len(x)))
    pickle.dump(E,open(p,'wb')); return E
def pct(x,p):
    if not x: return None
    s=sorted(x); i=min(len(s)-1,max(0,int(round(p/100*(len(s)-1))))); return s[i]
def mean(x): return sum(x)/len(x) if x else None
def sd(x):
    if len(x)<2: return None
    m=mean(x); return (sum((v-m)**2 for v in x)/(len(x)-1))**0.5
def clean(rr):
    out=[]
    for v in rr:
        if not 300<=v<=2000: continue
        if out and abs(v-out[-1])/out[-1]>0.2: continue
        out.append(v)
    return out
def rmssd(rr):
    c=clean(rr)
    if len(c)<20: return None
    d=[(b-a)**2 for a,b in zip(c,c[1:])]; return (sum(d)/len(d))**0.5
def whoop():
    p=lambda s: dt.datetime.strptime(s,'%Y-%m-%d %H:%M:%S').replace(tzinfo=TZ)
    S=[]
    for r in csv.DictReader(open(B+WH+'/sleeps.csv')):
        S.append(dict(on=p(r['Sleep onset']).timestamp(),off=p(r['Wake onset']).timestamp(),nap=r['Nap']=='true',
            asleep=float(r['Asleep duration (min)']),inbed=float(r['In bed duration (min)']),light=float(r['Light sleep duration (min)']),deep=float(r['Deep (SWS) duration (min)']),
            rem=float(r['REM duration (min)']),awake=float(r['Awake duration (min)']),rr=float(r['Respiratory rate (rpm)'] or 0)))
    C=[]
    for r in csv.DictReader(open(B+WH+'/physiological_cycles.csv')):
        if not r['Recovery score %']: continue
        C.append(dict(start=p(r['Cycle start time']).timestamp(),rec=float(r['Recovery score %']),rhr=float(r['Resting heart rate (bpm)']),hrv=float(r['Heart rate variability (ms)']),
            temp=float(r['Skin temp (celsius)']),strain=float(r['Day Strain']) if r['Day Strain'] else None,kcal=float(r['Energy burned (cal)']) if r['Energy burned (cal)'] else None,
            perf=float(r['Sleep performance %']),need=float(r['Sleep need (min)']),debt=float(r['Sleep debt (min)']),rr=float(r['Respiratory rate (rpm)']),
            on=p(r['Sleep onset']).timestamp(),off=p(r['Wake onset']).timestamp(),asleep=float(r['Asleep duration (min)']),end=p(r['Cycle end time']).timestamp() if r['Cycle end time'] else None))
    return S,C
