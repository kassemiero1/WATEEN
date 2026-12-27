import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): exec(open('c2run.py').read())
from rec27 import D as WD
sg=lambda x:min(99,max(1,100/(1+math.exp(-x))))
opts={
 'shipped form, tuned weights':None,
 'shipped form, standard weights':lambda z,p,r:recovery(z,round(p),(.3,.3,.5,.3)),
 'HRV ew + sleep':lambda z,p,r:sg(.53+.64*z['ew']+.57*(p-70)/15),
 'HRV z14 + sleep':lambda z,p,r:sg(.55+.61*z['h14']+.59*(p-70)/15),
 'HRV z30 + sleep':lambda z,p,r:sg(.58+.58*z['h']+.59*(p-70)/15),
 'HRV ew + sleep without cons':lambda z,p,r:sg(.53+.62*z['ew']+.58*(p-.13*((r or 40)-40)-70)/15),
 'half and half (tuned + ew)':lambda z,p,r:(recovery(z,round(p),w)+sg(.53+.64*z['ew']+.57*(p-70)/15))/2,
}
R={}
for nm,fn in opts.items():
    t,rows=run(M2(band,N,days,base=B,w=w,sleepf=0,rec=fn)); d=[(r['d'],r['rec']-r['w']['rec']) for r in rows if r['rec'] is not None]; R[nm]=d
    x=np.array([a for _,a in d]); print('%-32s %.2f rms %.2f bias %+.1f worst %.0f | last 8 %.2f'%(nm,abs(x).mean(),(x**2).mean()**.5,x.mean(),abs(x).max(),abs(x[-8:]).mean()),' '.join('%+.0f'%a for a in x))
# what each input's band error costs, using shipped tuned form
wd={dt.datetime.fromtimestamp(c['off'],TZ).strftime('%m-%d'):c for c in C if c['off']}
_,rows=run(M2(band,N,days,base=B,w=w,sleepf=0))
rows=[r for r in rows if r['z']]
X=np.array([[1,r['z']['h'],r['z']['r'],r['z']['b'],r['z']['ew'],r['z']['h14'],(r['perf']-70)/15] for r in rows]); y=np.array([r['w']['rec'] for r in rows]); L=np.log(y/(100-y))
def loo(cols,lam=.5,prior=None):
    A=X[:,cols]; o=[]
    for i in range(len(y)):
        m=np.arange(len(y))!=i; P=np.eye(len(cols))*lam; P[0,0]=1e-6; o.append(sg(A[i]@np.linalg.solve(A[m].T@A[m]+P,A[m].T@L[m]))-y[i])
    q=np.linalg.solve(A.T@A+np.eye(len(cols))*lam,A.T@L); return '%.2f'%abs(np.array(o)).mean(),np.round(q,2)
for nm,cols in [('refit h,sleep',[0,1,6]),('refit ew,sleep',[0,4,6]),('refit h14,sleep',[0,5,6]),('refit h,r,b,sleep',[0,1,2,3,6]),('refit ew,r,b,sleep',[0,4,2,3,6]),('ew,r,sleep',[0,4,2,6]),('h,b,sleep',[0,1,3,6])]: print(nm,*loo(cols))
