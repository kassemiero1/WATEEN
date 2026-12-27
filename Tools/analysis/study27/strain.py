import sys; sys.path.insert(0,'..')
from wateen import *; import numpy as np; from scipy.optimize import least_squares
band=Band(); N=load_nights(band); S,C,A=whoop(); rhr=lambda t:(lambda P:P[-1]['rhr'] if P else 63)([n for n in N if n['off']<=t+3600 and n['rhr']])
rhr28=lambda t:(lambda P:mean(P) if P else 63)([n['rhr'] for n in N if n['off']<=t+3600 and n['rhr']])
days_=[];acts=[]
for c in C:
    if not c['end'] or not c['strain']: continue
    e=band.cut(c['start'],c['end']); h=np.array([x['bpm'] for x in e if x['bpm']]); cov=len(h)*30/(c['end']-c['start'])
    if cov>.93: days_.append((day(c['off'] or c['end'])[5:],h,c['strain'],rhr(c['off'] or c['start']),rhr28(c['off'] or c['start']),cov))
for a in A:
    e=band.cut(a['on'],a['off']); h=np.array([x['bpm'] for x in e if x['bpm']])
    if len(h)*30/(a['off']-a['on'])>.85: acts.append((f(a['on']),h,a['strain'],rhr(a['on']),rhr28(a['on']),1))
print(len(days_),'days',len(acts),'activities')
Z=days_+acts; y=np.array([z[2] for z in Z]); isd=np.array([True]*len(days_)+[False]*len(acts)); dl=np.array([z[0] for z in days_]+['']*len(acts))
def res(h,r,mx): return np.clip((h-r)/(mx-r),0,1)
def ban(z,mx,fl,k,ref): x=res(z[1],z[ref],mx); x=x[x>=fl]; return .5*(x*.64*np.exp(k*x)).sum()
def expo(z,mx,fl,k,ref): x=res(z[1],z[ref],mx); x=x[x>=fl]; return .5*np.exp(k*(x-.5)).sum()
def report(nm,load,curve,q0,te=None):
    T=np.array([load(z) for z in Z]); w=np.where(isd,1,1.)
    fit=lambda m:least_squares(lambda q:(curve(q,T[m])-y[m]),q0,loss='soft_l1',f_scale=.5).x
    q=fit(np.ones(len(y),bool)); loo=np.array([curve(fit(np.arange(len(y))!=i),T[i:i+1])[0]-y[i] for i in range(len(y))])
    late=np.array([d>'12-20' for d in dl]); late2=late|np.array([not i and z[0]>'12-20' for i,z in zip(isd,Z)]); o=curve(fit(~late2),T)-y
    print('%-50s days LOO %.2f acts LOO %.2f | after 20 Dec: days %.2f acts %.2f'%(nm,abs(loo[isd]).mean(),abs(loo[~isd]).mean(),abs(o[late2&isd]).mean(),abs(o[late2&~isd]).mean()),np.round(q,3)); return loo
lg=lambda q,T:q[0]*np.log1p(T/abs(q[1])); lo=lambda q,T:q[0]+q[1]*np.log1p(T*abs(q[2]))
if __name__=='__main__':
    T=np.array([ban(z,195,.25,1.92,3) for z in Z]); e=3.1*np.log1p(T/3)-y; print('shipped  days %.2f bias %.2f  acts %.2f bias %.2f'%(abs(e[isd]).mean(),e[isd].mean(),abs(e[~isd]).mean(),e[~isd].mean())); print('  ',' '.join('%s:%+.1f'%z for z in zip(dl,e[isd])))
    for ref in (3,4):
        for mx in (190,195,202):
            for fl in (.25,.3,.35): report('Banister max%d floor%.2f rest%s'%(mx,fl,'28d' if ref==4 else 'night'),lambda z:ban(z,mx,fl,1.92,ref),lg,[3.1,3])
    for ref in (3,4):
        for mx in (190,195,202):
            for fl in (.25,.31,.35):
                for k in (4,5.99): 
                    if ref==4 or fl==.31: report('exp k%.1f max%d floor%.2f rest%s'%(k,mx,fl,'28d' if ref==4 else 'night'),lambda z:expo(z,mx,fl,k,ref),lo,[3.7,3,.03])
