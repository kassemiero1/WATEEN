import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): exec(open('c2rec.py').read())
CC=[c for c in sorted(C,key=lambda c:c['start']) if c['rec'] is not None]
perfw={f(s['off']):s['perf'] for s in S_ if not s['nap']}
resp={}
for r in csv.DictReader(open(WH+'/physiological_cycles.csv')):
    if r['Wake onset']: resp[r['Wake onset'][5:10]]=float(r['Respiratory rate (rpm)'])
def feats(seq,i):
    P=seq[max(0,i-30):i]; n=seq[i]; q=lambda k,fl,g=lambda x:x:(g(n[k])-mean([g(p[k]) for p in P]))/max(sd([g(p[k]) for p in P]),fl)
    v=[math.log(p['hrv']) for p in seq[:i]]; w_=[.9**(len(v)-1-k) for k in range(len(v))]
    return dict(h=q('hrv',.15,math.log),r=q('rhr',2),b=q('resp',.3),ew=(math.log(n['hrv'])-sum(a*b for a,b in zip(v,w_))/sum(w_))/.17,s=(n['perf']-70)/15)
seq=[dict(d=f(c['off']),hrv=c['hrv'],rhr=c['rhr'],resp=resp[f(c['off'])],perf=perfw[f(c['off'])],rec=c['rec']) for c in CC]
WF={seq[i]['d']:(feats(seq,i),seq[i]['rec']) for i in range(3,len(seq))}
BF={r['d']:(dict(h=r['z']['h'],r=r['z']['r'],b=r['z']['b'],ew=r['z']['ew'],s=(round(r['perf'])-70)/15),r['w']['rec']) for r in rows}
S0=dict(h=.3,ew=.27,r=.3,b=.3,s=.5); sg_={'r':-1,'b':-1}
def run2(cols,lam,lam0,free,walk=False):
    pri=np.array([.35]+[.9*S0[c]*sg_.get(c,1) for c in cols]); o=[];ow=[]
    X=lambda q:np.array([1]+[q[c] for c in cols])
    for d,(q,y0) in BF.items():
        tr=[(X(a),math.log(b/(100-b))) for k,(a,b) in WF.items() if (k<d if walk else k!=d)]
        if walk and len(tr)<6: continue
        A=np.array([a for a,_ in tr]); L_=np.array([l for _,l in tr]); P=np.eye(len(pri))*lam; P[0,0]=lam0 if free else 1e9
        th=np.linalg.solve(A.T@A+P,A.T@L_+P@pri); o.append(sg(X(q)@th)-y0)
        if d in WF: ow.append(sg(X(WF[d][0])@th)-y0)
    o=np.array(o); return '%.2f rms %.2f bias %+.1f'%(abs(o).mean(),(o**2).mean()**.5,o.mean()),'WHOOP inputs %.2f'%abs(np.array(ow)).mean(),o,th
if __name__=='__main__':
  for walk in(False,True):
    print('walk-forward' if walk else 'leave one night out')
    for cols in(['h','r','b','s'],['h','s'],['ew','s'],['ew','r','b','s'],['h','r','s']):
      for lam in(1,4,10):
        for free in(False,True):
            a,b,o,th=run2(cols,lam,2,free,walk); print('  %-14s prior %2d level %-5s %s | %s'%(','.join(cols),lam,'free' if free else 'fixed',a,b),np.round(th,2) if not walk else '')
