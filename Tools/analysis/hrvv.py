import io,contextlib,sys,statistics as stt,math; sys.path.insert(0,'.')
with contextlib.redirect_stdout(io.StringIO()):
    from vitals import *
def win(night,st,keep,size=10):
    vals=[]
    for i in range(0,len(night)-size+1,size):
        seg=[j for j in range(i,i+size) if keep(j)]
        if len(seg)<size*0.8: continue
        v=rmssd([x for j in seg for x in night[j]['rr']])
        if v: vals.append(v)
    return vals
def variants(o):
    n,st=o['night'],o['st']; N=len(n)
    V={}
    V['pooled L+D (now)']=rmssd([v for x,k in zip(n,st) if k in (1,2) for v in x['rr']])
    V['pooled all asleep']=rmssd([v for x,k in zip(n,st) if k for v in x['rr']])
    V['pooled deep']=rmssd([v for x,k in zip(n,st) if k==2 for v in x['rr']])
    # last deep stretch >=5min
    runs=[];i=0
    while i<N:
        if st[i]==2:
            j=i
            while j<N and st[j]==2: j+=1
            if j-i>=10: runs.append((i,j))
            i=j
        else: i+=1
    V['last deep stretch']=rmssd([v for x in n[runs[-1][0]:runs[-1][1]] for v in x['rr']]) if runs else None
    w=win(n,st,lambda j: st[j] in (1,2))
    V['median 5-min L+D']=stt.median(w) if w else None
    V['mean 5-min L+D']=stt.mean(w) if w else None
    wl=[v for v in w]
    V['ln-mean 5-min L+D']=math.exp(stt.mean(math.log(v) for v in w)) if w else None
    V['pooled L+D 2nd half']=rmssd([v for idx,(x,k) in enumerate(zip(n,st)) if k in (1,2) and idx>=N/2 for v in x['rr']])
    V['pooled deep 2nd half']=rmssd([v for idx,(x,k) in enumerate(zip(n,st)) if k==2 and idx>=N/2 for v in x['rr']])
    return V
R=[(o,variants(o)) for o in out]
keys=list(R[0][1])
for k in keys:
    d=[v[k]-o['whrv'] for o,v in R if v[k]]
    print(f'{k:24s} n{len(d):3d} MAE {stt.mean(abs(x) for x in d):5.2f} bias {stt.mean(d):+5.2f}  19Dec {[round(v[k],1) for o,v in R if o["d"]=="12-19"][0]}')
print()
for o,v in R:
    a=v['pooled L+D (now)']; b=v['ln-mean 5-min L+D']
    print(o['d'],'whoop',o['whrv'],'now',round(a,1),'5-min',round(b,1),'better' if abs(b-o['whrv'])<abs(a-o['whrv']) else 'worse' if abs(b-o['whrv'])>abs(a-o['whrv']) else 'same')
# sensitivity: window sizes
for size in (6,10,20):
    for frac in (0.6,0.8,1.0):
        d=[]
        for o in out:
            n,st=o['night'],o['st']; vals=[]
            for i in range(0,len(n)-size+1,size):
                seg=[j for j in range(i,i+size) if st[j] in (1,2)]
                if len(seg)<size*frac: continue
                vv=rmssd([x for j in seg for x in n[j]['rr']])
                if vv: vals.append(vv)
            d.append(math.exp(stt.mean(math.log(x) for x in vals))-o['whrv'])
        print('window',size/2,'min, need',frac,'MAE',round(stt.mean(abs(x) for x in d),2),'bias',round(stt.mean(d),2))
