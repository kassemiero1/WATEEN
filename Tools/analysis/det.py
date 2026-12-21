import sys,csv,datetime as dt; sys.path.insert(0,'.')
from lib import *
E=epochs(); S,C=whoop()
sleep=[(s['on'],s['off']) for s in S]
aw=[e for e in E if not any(a<=e['t']<b for a,b in sleep)]
rest=64; mx=195
W=[]
p=lambda s: dt.datetime.strptime(s,'%Y-%m-%d %H:%M:%S').replace(tzinfo=TZ).timestamp()
for r in csv.DictReader(open(B+WH+'/workouts.csv')):
    W.append((p(r['Workout start time']),p(r['Workout end time']),r['Activity name'],r['Activity Strain'],r['Max HR (bpm)'],r['Average HR (bpm)']))
def detect(e,frac=0.5,dipmax=6,minm=12,join=480):
    th=rest+frac*(mx-rest); bouts=[]; i=0
    while i<len(e):
        if not (e[i]['bpm'] and e[i]['bpm']>=th): i+=1; continue
        j=i; lh=i; dip=0
        while j+1<len(e):
            n=e[j+1]
            if n['t']-e[j]['t']>180: break
            if (n['bpm'] or 0)>=th: lh=j+1; dip=0
            else:
                dip+=1
                if dip>dipmax: break
            j+=1
        if bouts and e[i]['t']-(e[bouts[-1][1]]['t']+30)<=join: bouts[-1]=(bouts[-1][0],lh)
        else: bouts.append((i,lh))
        i=lh+1
    out=[]
    for a,b in bouts:
        bt=e[a:b+1]; s=bt[0]['t']; en=bt[-1]['t']+30; m=(en-s)/60
        if m<minm: continue
        hr=[x['bpm'] for x in bt if x['bpm']]
        hi=sum(1 for x in bt if x['bpm'] and x['bpm']>=th)/len(bt)
        out.append((s,en,m,sum(hr)/len(hr),max(hr),sum(x['steps'] for x in bt),hi))
    return out
f=lambda t: dt.datetime.fromtimestamp(t,TZ).strftime('%m-%d %H:%M')
if __name__=='__main__':
    D=detect(aw)
    print('WATEEN')
    for s,e2,m,a,mxh,st,hi in D:
        hit=[w for w in W if w[0]<e2 and w[1]>s]
        print(f(s),f(e2)[6:],f'{m:5.1f}m avg{a:5.0f} max{mxh:4.0f} steps{st:5d} high{hi:4.0%}','<- WHOOP '+' '.join(f(w[0])[6:]+'-'+f(w[1])[6:] for w in hit) if hit else '')
    print('WHOOP')
    for w in W:
        hit=[d for d in D if d[0]<w[1] and d[1]>w[0]]
        print(f(w[0]),f(w[1])[6:],w[2],'strain',w[3],'max',w[4],'avg',w[5],'' if hit else '  <== Wateen missed')
