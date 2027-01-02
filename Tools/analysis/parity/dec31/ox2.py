import struct,csv,datetime as dt,glob,collections,statistics as st
import os; R=os.environ["DATA"]+"/"
S={}
past=open(R+"bk/band/oxygen-past.bin","rb").read()
for i in range(0,len(past),6):
    u,m,v=struct.unpack_from("<IBB",past,i); S[u]=v
for f in sorted(glob.glob(R+"bk/band/records-*.bin"))[-10:]:
    d=open(f,"rb").read(); i=0
    while i<len(d):
        n=d[i]; r=i+1; i=r+n
        if n<16 or i>len(d): break
        o=r+6+d[r+5]*2+10
        if o<r+n and d[o]: S[struct.unpack_from("<I",d,r)[0]]=d[o]
T=sorted(S)
def ts(x,z):
    h=int(z[3:6]); return dt.datetime.fromisoformat(x).replace(tzinfo=dt.timezone(dt.timedelta(hours=h,minutes=int(z[7:9])))).timestamp()
rows=[]
for r in csv.DictReader(open(R+"wh/physiological_cycles.csv")):
    if not r["Blood oxygen %"] or not r["Sleep onset"]: continue
    a,b=ts(r["Sleep onset"],r["Cycle timezone"]),ts(r["Wake onset"],r["Cycle timezone"])
    if a<T[0]-3600: continue
    x=[(t,S[t]) for t in T if a<=t<=b]
    v=[(t,q) for t,q in x if 70<=q<=100]
    if len(v)<30: print(r["Wake onset"][:10],"few",len(x),len(v)); continue
    B=[];
    for t,q in v:
        if B and t-B[-1][-1][0]<120: B[-1].append((t,q))
        else: B.append([(t,q)])
    bm=[st.median(q for _,q in k) for k in B]; be=[st.mean(q for _,q in k) for k in B]
    q=[q for _,q in v]; q90=[z for z in q if z>=85]
    rows.append((r["Wake onset"][:10],float(r["Blood oxygen %"]),len(v),len(B),len(x),(b-a)/3600,dict(mean=st.mean(q),med=st.median(q),burstmed=st.mean(bm),medburst=st.median(bm),burstmean=st.mean(be),mean85=st.mean(q90),tmean=st.mean(sorted(q)[len(q)//10:len(q)-len(q)//10]))))
rows.sort()
K=list(rows[0][6])
print("night      whoop  n  bursts flags h  ",*K)
for r in rows: print(r[0],f"{r[1]:.2f} {r[2]:5} {r[3]:3} {r[4]-r[2]:4} {r[5]:.1f} "," ".join(f"{r[6][k]:6.2f}" for k in K))
def corr(a,b):
    ma,mb=st.mean(a),st.mean(b); return sum((x-ma)*(y-mb) for x,y in zip(a,b))/(sum((x-ma)**2 for x in a)*sum((y-mb)**2 for y in b))**.5
for nm,g in(("all",rows),("first half",rows[:len(rows)//2]),("second half",rows[len(rows)//2:])):
    w=[r[1] for r in g]; print(nm,len(g),"constant95",round(st.mean(abs(x-st.mean(w)) for x in w),2))
    for k in K:
        e=[r[6][k]-r[1] for r in g]; print("  ",k,"miss",round(st.mean(map(abs,e)),2),"bias",round(st.mean(e),2),"worst",round(max(map(abs,e)),2),"r",round(corr([r[6][k] for r in g],w),2))
