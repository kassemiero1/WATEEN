import io,contextlib,sys,json,statistics as s; sys.path.insert(0,"s20")
with contextlib.redirect_stdout(io.StringIO()):
    from respg import est, out
    import ideas
REF=978307200; N=ideas.N; orig=[x['respiratoryRate'] for x in N]
newr={}
for o in out:
    t0=o['night'][0]['t']; j=min(range(len(N)),key=lambda j:abs(N[j]['inBed']+REF-t0))
    if abs(N[j]['inBed']+REF-t0)<4*3600: newr[j]=est(o['night'],o['st'],half=2,thr=3)-0.5
SP=json.load(open('s20/sp_wateen.json'))
def run(br,sp):
    for j in range(len(N)): N[j]['respiratoryRate']=orig[j]
    if br=='new':
        for j,v in newr.items(): N[j]['respiratoryRate']=v
    R=ideas.feats('band'); res=[]
    for r in R:
        d=r['d'][5:]
        if sp!='whoop':
            if d not in SP: continue
            r=dict(r,sp=SP[d][sp])
        res.append((d,int(r['rec']),ideas.cur(ideas.blend(r))))
    return res
for br in ('old','new'):
    for sp in ('whoop','now','repo'):
        res=run(br,sp); print(f'breathing {br:3s} sleep {sp:5s} days {len(res)} avg miss {s.mean(abs(a-b) for _,a,b in res):.2f}  ',' '.join(f'{d}:{a}/{b}' for d,a,b in res if d>='12-16'))
import itertools,math
for j in range(len(N)): N[j]['respiratoryRate']=orig[j]
for j,v in newr.items(): N[j]['respiratoryRate']=v
R=[dict(r,sp=SP[r['d'][5:]]['repo']) for r in ideas.feats('band') if r['d'][5:] in SP]
def sc(r,w,mid=0.35): 
    z=w[0]*r['hz']-w[1]*r['rz']+w[2]*(r['sp']-70)/15-w[3]*r['bz']
    return min(99,max(1,round(100/(1+math.exp(-(mid+0.9*z))))))
G=[(a,b,c,d,m) for a in (0.2,0.3,0.4,0.5) for b in (0,0.1,0.2,0.3) for c in (0.3,0.5,0.7) for d in (0.1,0.2,0.3) for m in (0.2,0.35,0.5)]
M=lambda w,ex=None: s.mean(abs(sc(r,w[:4],w[4])-r['rec']) for k,r in enumerate(R) if k!=ex)
best=min(G,key=M); lo=[abs(sc(R[k],*(lambda w:(w[:4],w[4]))(min(G,key=lambda w:M(w,k))))-R[k]['rec']) for k in range(len(R))]
print('standard',round(M((0.3,0.3,0.5,0.3,0.35)),2),'best',best,round(M(best),2),'held-out',round(s.mean(lo),2))
