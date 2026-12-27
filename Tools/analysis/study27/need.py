"""Sleep need and debt, from WHOOP's own numbers only (nights to 24 Dec)."""
import csv,datetime as dt,numpy as np
S=__import__('os').environ['WATEEN_DATA']+'/wh/'
p=lambda s: dt.datetime.strptime(s,'%Y-%m-%d %H:%M:%S')
sl=sorted(csv.DictReader(open(S+'sleeps.csv')),key=lambda r:r['Sleep onset'])
cy={r['Cycle start time']:r for r in csv.DictReader(open(S+'physiological_cycles.csv'))}
rows=[]
order=sorted(cy)
for i,r in enumerate(sl):
    cs=r['Cycle start time']; nap=r['Nap']=='true'
    # strain of the cycle that ended when this one began
    k=order.index(cs); prev=cy[order[k-1]] if k else None
    st=float(prev['Day Strain']) if prev and prev['Day Strain'] else None
    naps=sum(float(q['Asleep duration (min)']) for q in sl if q['Nap']=='true' and prev and q['Cycle start time']==prev['Cycle start time']) if not nap else None
    need,debt=float(r['Sleep need (min)']),float(r['Sleep debt (min)'])
    rows.append((r['Sleep onset'][5:16],nap,need,debt,st,naps,float(r['Asleep duration (min)']),float(r['Sleep performance %'])))
    if not nap: print(r['Sleep onset'][5:16],'need',need,'debt',debt,'strain',st,'naps',naps,'asleep',rows[-1][6],'| base+strain =',need-debt+(naps or 0))
print()
prevmain=None
for i,x in enumerate(rows):
    if x[1]:
        nd=rows[i-1]; print('nap',x[0],'need',x[2],'debt',x[3],'need-debt',x[2]-x[3],'| night before need',prevmain[2],'asleep',prevmain[6],'short',prevmain[2]-prevmain[6])
    else:
        if prevmain:
            sh=prevmain[2]-prevmain[6]; naps=x[5] or 0
            print('   night',x[0],'debt',x[3],'prev short',sh,'ratio %.3f'%(x[3]/sh if sh>0 else 0),'prev perf',prevmain[7],'naps',naps)
        prevmain=x
print('\n==== base + strain')
from scipy.optimize import least_squares
P=[(x[0],x[4],x[2]-x[3]+(x[5] or 0)) for x in rows if not x[1] and x[4]]
P=P[1:]                                     # 2 Dec: first night, WHOOP's default base
s=np.array([p[1] for p in P]); y=np.array([p[2] for p in P]); late=np.array([p[0]>='12-13' for p in P])
forms={'a*exp(b s) (Wateen shape)':(lambda q,s:q[0]*np.exp(q[1]*s),[1,.2]),
 'power a*(s/10)^b':(lambda q,s:q[0]*(s/10)**q[1],[12,3]),
 'whoop-formulas, nothing fitted':(lambda q,s:9.57*s**-.28*np.exp(.156*s),[]),
 'quadratic a*s^2':(lambda q,s:q[0]*s**2,[.1]),
 'line above s0':(lambda q,s:q[0]*np.maximum(0,s-q[1]),[7,8])}
for n,(f,q0) in forms.items():
    r=lambda q,s=s,y=y,l=late:(y-(q[0]+q[1]*l+f(q[2:],s)))
    o=least_squares(lambda q:r(q),[465,18]+q0,loss='soft_l1',f_scale=1)
    loo=[]
    for i in range(len(s)):
        m=np.arange(len(s))!=i
        oo=least_squares(lambda q:r(q,s[m],y[m],late[m]),[465,18]+q0,loss='soft_l1'); loo.append(abs(r(oo.x,s[i:i+1],y[i:i+1],late[i:i+1])[0]))
    print('%-34s miss %.2f held-out %.2f worst %.1f'%(n,np.mean(abs(r(o.x))),np.mean(loo),max(loo)),np.round(o.x,4))
def cur(s): return .967*np.exp(.2486*s)
for b in (465,483): print('Wateen now, base',b, np.round(y-(b+cur(s)),1))
print('\n==== debt rule')
M=[x for x in rows if not x[1]]
for a,b in zip(M,M[1:]):
    pass
D=[(a[2]-a[6],a[6]/a[2],b[3]) for a,b in zip(M,M[1:]) if a[0]!='12-24']
for sh,ra,d in sorted(D,key=lambda z:-z[1]):
    if sh>0: print('share %.3f short %3d debt %3d   9/14: %.0f  1/2: %.0f'%(ra,sh,d,sh*9/14,sh/2))
