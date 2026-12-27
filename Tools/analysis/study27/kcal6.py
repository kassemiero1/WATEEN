import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): exec(open('kcal3.py').read())
b0=HB['orig']
def ef(f): f=np.clip(f,0,1); return np.minimum(1,1.72*np.clip((f-.3)/.1,0,1)*f**2.5)
u0=np.median([d[3] for d in D_]); print('usual range',min(d[3] for d in D_),max(d[3] for d in D_), 'mx',mx)
for m,h,u,k,a in W_:
    f=(h-u)/(mx-u); full=b0*m+per*ef(f).sum()*.5; one=ef((a-u)/(mx-u))*per*m
    print('%3.0f min band avg %.0f sd %.0f whoop avg %.0f kcal %.0f | minute by minute %.0f | from average %.0f ratio %.2f'%(m,h.mean(),h.std(),a,k,full,b0*m+one,(k-b0*m)/max(one,1e-9)))
