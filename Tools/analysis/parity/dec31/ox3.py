exec(open("ox2.py").read().split("rows=[]")[0])
import json,bisect
N=json.load(open(R+"trial/n.json")); 
W=[]
for r in csv.DictReader(open(R+"wh/physiological_cycles.csv")):
    if r["Blood oxygen %"] and r["Sleep onset"]: W.append((ts(r["Sleep onset"],r["Cycle timezone"]),ts(r["Wake onset"],r["Cycle timezone"]),float(r["Blood oxygen %"]),r["Wake onset"][:10]))
print({k:(v if not isinstance(v,(list,dict)) else type(v)) for k,v in N[-1].items()})
def t(x): return x if isinstance(x,(int,float)) else dt.datetime.fromisoformat(x.replace("Z","+00:00")).timestamp()
out=[]
for n in N:
    a,b=t(n.get("fellAsleep") or n["inBed"]),t(n.get("wokeUp") or n["outOfBed"])
    m=[w for w in W if min(b,w[1])-max(a,w[0])>.5*(w[1]-w[0])]
    if not m: continue
    q=[S[k] for k in T[bisect.bisect_left(T,a):bisect.bisect_right(T,b)] if 70<=S[k]<=100]
    if len(q)<30: print(m[0][3],"few",len(q)); continue
    out.append((m[0][3],m[0][2],st.mean(q),len(q)))
out.sort()
for o in out: print(o[0],o[1],round(o[2],2),round(o[2]-o[1],2),o[3])
for nm,g in(("all",out),("1st",out[:len(out)//2]),("2nd",out[len(out)//2:])): 
    e=[o[2]-o[1] for o in g]; print(nm,len(g),"miss",round(st.mean(map(abs,e)),2),"bias",round(st.mean(e),2),"within1",sum(abs(x)<=1 for x in e),"worst",round(max(map(abs,e)),2))
print("same side of 95:",sum((o[1]>=95)==(o[2]>=95) for o in out),"rounded same or 1 off",sum(abs(round(o[1])-round(o[2]))<=1 for o in out))
