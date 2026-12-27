import io,contextlib
with contextlib.redirect_stdout(io.StringIO()): exec(open('kcal2.py').read())
HB=dict(orig=(66.473+13.7516*83+5.0033*176-6.755*18)/1440,revised=(88.362+13.397*83+4.799*176-5.677*18)/1440,mifflin=bmr); print({k:round(v,3) for k,v in HB.items()},'per %.1f'%per)
n=len(Y); mins=np.array([d[1] for d in D_]); nw=len(YW); wm=np.array([w[0] for w in W_])
def Q(h,u,thr,p,soft): 
    f=np.clip((h-u)/(mx-u),0,1); g=np.clip((f-thr+soft/2)/soft,0,1) if soft else (f>=thr); return (g*f**p).sum()*.5
grid=[(t,p,s) for t in(.25,.28,.31,.33,.35,.38) for p in(1,1.5,2,2.5,3) for s in(0,.1)]
QD={g:np.array([Q(d[2],d[3],*g) for d in D_]) for g in grid}; QW={g:np.array([Q(w[1],w[2],*g) for w in W_]) for g in grid}
cov=np.array([len(d[2])*.5/d[1] for d in D_])
for nm,b0 in HB.items():
    out=[]
    for g in grid:
        q=QD[g]/cov; k=lambda m:((Y-b0*mins)[m]*q[m]/Y[m]**2).sum()/(q[m]**2/Y[m]**2).sum()
        e=[abs(b0*mins[i]+k(np.arange(n)!=i)*q[i]-Y[i])/Y[i] for i in range(n)]; K=k(np.ones(n,bool)); w=b0*wm+K*QW[g]-YW
        out.append((100*np.mean(e),g,round(K,1),round(K/per,2),'workouts miss %.0f kcal bias %+.0f'%(abs(w).mean(),w.mean())))
    print(nm); [print('  %.2f%%'%o[0],*o[1:]) for o in sorted(out)[:5]]
    ne=[]
    for i in range(n):
        m=np.arange(n)!=i; best=min((np.mean(abs(b0*mins[m]+(kk:=((Y-b0*mins)[m]*(QD[g]/cov)[m]/Y[m]**2).sum()/(((QD[g]/cov)[m])**2/Y[m]**2).sum())*(QD[g]/cov)[m]-Y[m])/Y[m]),g,kk) for g in grid)
        ne.append(100*(b0*mins[i]+best[2]*(QD[best[1]]/cov)[i]-Y[i])/Y[i])
    print('  everything chosen on other days: %.2f%%'%abs(np.array(ne)).mean(),np.round(ne,1))
# fit on workouts only -> days (as the app calibrates) and on days before 20 Dec -> after
b0=HB['orig']; g=(.31,2,0)
for g in((.31,2,0),(.35,2,0),(.33,2,0),(.33,2,.1),(.31,2,.1)):
    k=np.median((YW-b0*wm)/QW[g]); e=(b0*mins+k*QD[g]/cov-Y)/Y; print(g,'k from workouts %.1f -> days %.1f%% bias %+.1f'%(k,100*abs(e).mean(),100*e.mean()))
