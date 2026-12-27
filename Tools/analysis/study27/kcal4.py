import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): exec(open('kcal3.py').read())
b0=HB['orig']
for p,kk,cap in((2.5,1.72,0),(2,1.15,1),(2,1.17,1),(2,1.2,1),(2,1.25,1)):
    def a(h,u): f=np.clip((h-u)/(mx-u),0,1); g=np.clip((f-.3)/.1,0,1); x=kk*per*g*f**p; return (np.minimum(per,x) if cap else x).sum()*.5
    e=np.array([(b0*d[1]+a(d[2],d[3])/c-d[4])/d[4] for d,c in zip(D_,cov)]); w=np.array([b0*m+a(h,u)-k for m,h,u,k,_ in W_])
    print(p,kk,'days %.2f%% bias %+.2f%% | workouts %.0f kcal bias %+.0f'%(100*abs(e).mean(),100*e.mean(),abs(w).mean(),w.mean()))
