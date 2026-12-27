import io,contextlib
with contextlib.redirect_stdout(io.StringIO()):
    from strain2 import *
use(w=28)
for mx in (190,194,195,198):
    T=np.array([expo(z,mx,.31,5.99,4) for z in Z]); e=3.76+8.53*np.log1p(.0106*T)-y
    print('other wearer\'s curve, nothing fitted, max %d: days %.2f (bias %+.2f) acts %.2f (bias %+.2f)'%(mx,abs(e[isd]).mean(),e[isd].mean(),abs(e[~isd]).mean(),e[~isd].mean()))
b=np.random.default_rng(2); T=np.array([ban(z,195,.25,1.92,3) for z in Z]); old=[]
use(w=1); T0=np.array([ban(z,195,.25,1.92,4) for z in Z]); eo=abs(3.1*np.log1p(T0/3)-y); use(w=28); en=abs(report('new',lambda z:expo(z,195,.31,4,4),lo,[3.4,5,.03]))
for nm,m in(('days',isd),('acts',~isd)): d=(eo-en)[m]; bs=[b.choice(d,len(d)).mean() for _ in range(5000)]; print(nm,'shipped %.2f new held-out %.2f gain %.2f [90%% %.2f..%.2f] better on %d of %d'%(eo[m].mean(),en[m].mean(),d.mean(),*np.percentile(bs,[5,95]),(d>0).sum(),len(d)))
