import json,csv,math,itertools,datetime as dt,statistics as s
TZ=dt.timezone(dt.timedelta(hours=3)); ref=dt.datetime(2001,1,1,tzinfo=dt.timezone.utc)
N=json.load(open('bk21/band/nights.json'))
W={}
for r in csv.DictReader(open('wh20/physiological_cycles.csv')):
    if r['Recovery score %'] and r['Wake onset']: W[r['Wake onset'][:10]]=r
rows=[]
for i,x in enumerate(N):
    d=(ref+dt.timedelta(seconds=x['outOfBed'])).astimezone(TZ).strftime('%Y-%m-%d'); w=W.get(d)
    past=N[max(0,i-30):i]
    if not w or len(past)<3: continue
    ln=[math.log(p['rmssd']) for p in past]; rh=[p['restingHR'] for p in past]; rr=[p['respiratoryRate'] for p in past]
    rows.append(dict(d=d,rec=float(w['Recovery score %']),sp=float(w['Sleep performance %']),
      h=(math.log(x['rmssd'])-s.mean(ln),s.stdev(ln)),r=(x['restingHR']-s.mean(rh),s.stdev(rh)),b=(x['respiratoryRate']-s.mean(rr),s.stdev(rr))))
def score(r,w,fl=(0.15,2,0.3)):
    hz=r['h'][0]/max(r['h'][1],fl[0]); rz=r['r'][0]/max(r['r'][1],fl[1]); bz=r['b'][0]/max(r['b'][1],fl[2])
    return min(99,max(1,round(55+20*(w[0]*hz-w[1]*rz+w[2]*(r['sp']-70)/15-w[3]*bz))))
std=(0.3,0.3,0.5,0.3)
def mae(w,fl=(0.15,2,0.3),ex=None): return s.mean(abs(score(r,w,fl)-r['rec']) for j,r in enumerate(rows) if j!=ex)
print('days',len(rows),'standard',round(mae(std),2))
for r in rows: print(r['d'],r['rec'],score(r,std))
G=list(itertools.product([0.2,0.3,0.4,0.5],[0.1,0.2,0.3,0.4],[0.4,0.5,0.6,0.7],[0,0.1,0.2,0.3]))
lo=[abs(score(rows[k],min(G,key=lambda w:mae(w,ex=k)))-rows[k]['rec']) for k in range(len(rows))]
print('LOO weights',round(s.mean(lo),2),'best all',min(G,key=mae),round(mae(min(G,key=mae)),2))
for bw in (0,0.1,0.2,0.3):
    print('breathing weight',bw,round(mae((0.3,0.3,0.5,bw)),2))
for bf in (0.3,0.5,0.8):
    print('breathing floor',bf,round(mae(std,(0.15,2,bf)),2))
print('---- shapes')
def z(r,w=std,fl=(0.15,2,0.3)):
    return w[0]*r['h'][0]/max(r['h'][1],fl[0])-w[1]*r['r'][0]/max(r['r'][1],fl[1])+w[2]*(r['sp']-70)/15-w[3]*r['b'][0]/max(r['b'][1],fl[2])
def lin(r,p): return min(99,max(1,round(p[0]+p[1]*z(r))))
def logi(r,p): return min(99,max(1,round(100/(1+math.exp(-(p[0]+p[1]*z(r)))))))
for name,f,G2 in (('linear',lin,list(itertools.product(range(48,66),range(16,36)))),('logistic',logi,list(itertools.product([x/20 for x in range(-6,8)],[x/20 for x in range(14,50)])))):
    mm=lambda p,ex=None: s.mean(abs(f(r,p)-r['rec']) for j,r in enumerate(rows) if j!=ex)
    b=min(G2,key=mm)
    lo=[abs(f(rows[k],min(G2,key=lambda p:mm(p,k)))-rows[k]['rec']) for k in range(len(rows))]
    print(name,'best',b,round(mm(b),2),'LOO',round(s.mean(lo),2), 'per day',[f(r,b) for r in rows][-4:])
