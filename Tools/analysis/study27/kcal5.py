import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): exec(open('kcal3.py').read())
b0=HB['orig']
def eff(f,p): return np.clip((f-.3)/.1,0,1)*f**p
for p,kk in((2,1.17),(2.5,1.72)):
    r=[]
    for m,h,u,k,*_ in W_:
        f=np.clip((h.mean()-u)/(mx-u),0,1); x=np.minimum(1,kk*eff(f,p))*per*m; ob=k-b0*m
        if m>=10 and f>=.3 and x>20 and ob>0: r.append(ob/x)
    r=np.array(r); s=np.median(r)
    q=np.array([np.minimum(1,kk*eff(np.clip((d[2]-d[3])/(mx-d[3]),0,1),p)).sum()*.5*per for d in D_])/cov
    out=[]
    for sc in(1,s,1+(s-1)/2):
        e=(b0*mins+sc*q-Y)/Y; out.append('scale %.2f %.2f%% bias %+.1f'%(sc,100*abs(e).mean(),100*e.mean()))
    print(p,len(r),np.round(np.sort(r),2),out)
