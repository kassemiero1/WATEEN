from app import *
d=pickle.load(open('d.pkl','rb')); ep={}
for i,v in pickle.load(open('ep.pkl','rb')).items():
    o=[]
    for t in v: e=E(); e.t,e.bpm,e.rr,e.mv,e.motion,e.temp=t; o.append(e)
    ep[i]=o
nights=[i for i in ep if not d[i]['nap']]; naps=[i for i in ep if d[i]['nap']]
W=lambda k,ix=nights: np.array([d[i][k] for i in ix],float)
def ok(n,x): return n is not None and min(n['out'],x['b'])-max(n['inb'],x['a'])>=.3*(x['b']-x['a'])
def loolean(p,t): e=p-t; n=len(e); return abs(np.array([e[i]-np.delete(e,i).mean() for i in range(n)])).mean()
def loofac(p,t): n=len(p); return abs(np.array([p[i]*np.delete(t,i).sum()/np.delete(p,i).sum()-t[i] for i in range(n)])).mean()
def fwd(p,t,s=7): return abs(np.array([p[i]*t[:i].sum()/p[:i].sum()-t[i] for i in range(s,len(p))])).mean()
