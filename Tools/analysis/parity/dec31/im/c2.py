exec(open('avghr.py').read().split('H={}')[0])
for kind in('day','act'):
    R=[]
    for k,a,b,y,r in sp:
        if k!=kind: continue
        i,j=np.searchsorted(t,[a,b]); x=h[i:j]; x=x[~np.isnan(x)]
        if len(x)/(b-a)<.9: continue
        ep=[x[q:q+30].mean() for q in range(0,len(x)-29,30)]; R.append((D.datetime.fromtimestamp(a+10800,D.timezone.utc).strftime('%m-%d %H:%M'),y,x.mean()*29/30-y,len(ep)/np.sum(1/np.array(ep))-y))
    R.sort(); e=np.array([q[2] for q in R]); f=np.array([q[3] for q in R]); new=np.array([q[0]>='12-29 05' for q in R])
    for nm,m in(('to 27 Dec',~new),('NEW',new)): 
        if m.any(): print(kind,nm,'n',m.sum(),'app-like %.2f  x29/30 %.2f lean %+.2f within .5/1: %d/%d'%(abs(f[m]).mean(),abs(e[m]).mean(),e[m].mean(),(abs(e[m])<=.5).sum(),(abs(e[m])<=1).sum()))
    print([(q[0],q[1],round(q[2],1),round(q[3],1)) for q in R[-4:]])
