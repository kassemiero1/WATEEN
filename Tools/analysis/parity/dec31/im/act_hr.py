exec(open('avghr.py').read().split('H={}')[0])
# average heart rate of an activity: which window and which average?
A=[]
for k,a,b,y,r in sp:
    if k!='act': continue
    b=b+1; i,j=np.searchsorted(t,[a,b]); x=h[i:j]
    if np.isfinite(x).sum()/(b-a)<.98: continue
    A.append((a,b,y,r))
A.sort(); print(len(A)); Y=np.array([q[2] for q in A])
def get(a,b): i,j=np.searchsorted(t,[a,b]); x=h[i:j]; return x[np.isfinite(x)]
def rep(nm,p):
    p=np.array(p); e=p-Y; k=np.sum(p*Y)/np.sum(p*p); lo=np.array([p[i]*np.sum(np.delete(p*Y,i))/np.sum(np.delete(p*p,i))-Y[i] for i in range(len(Y))]); print('%-34s miss %.2f lean %+.2f spread %.2f | scaled x%.4f left-out %.2f worst %.2f | last 4 %s'%(nm,abs(e).mean(),e.mean(),e.std(),k,abs(lo).mean(),abs(lo).max(),lo[-4:].round(1)))
X=[get(a,b) for a,b,*_ in A]
rep('mean',[x.mean() for x in X]); rep('median',[np.median(x) for x in X]); rep('harmonic',[len(x)/np.sum(1/x) for x in X])
for p in(20,30,40): rep('percentile %d'%p,[np.percentile(x,p) for x in X])
for L in(-300,-180,-120,-60,60,120): rep('window moved %d s'%L,[get(a+L,b+L).mean() for a,b,*_ in A])
for w in(60,300,600): rep('with %d s before and after'%w,[get(a-w,b+w).mean() for a,b,*_ in A])
for cut in(1,2): rep('without last %d min'%cut,[get(a,b-60*cut).mean() for a,b,*_ in A])
rep('mean - 0.1 max',[x.mean()-.1*x.max() for x in X]); rep('mean less 0.25 SD',[x.mean()-.25*x.std() for x in X])
def bt(a,b): i,j=np.searchsorted(t,[a,b]); return beats(i,j)
rep('from beat gaps',[60000/bt(a,b).mean() for a,b,*_ in A]); rep('beats counted / time',[len(bt(a,b))/(b-a)*60 for a,b,*_ in A])
m=np.array([x.mean() for x in X]); sd=np.array([x.std() for x in X]); rat=Y/m
for k,v in(('mean',m),('sd',sd),('length',[b-a for a,b,*_ in A]),('date',np.arange(len(Y))),('beat share',[len(bt(a,b))/x.sum()*60 for (a,b,*_),x in zip(A,X)]),('max',[x.max() for x in X]),('zone0 share',[float(q[3]['HR Zone 1 %'] or 0) for q in A])): print('   ratio vs %-10s %+.2f'%(k,np.corrcoef(rat,v)[0,1]))
print(rat.round(3)); print([ (sum(float(q[3]['HR Zone %d %%'%z]) for z in range(1,6))) for q in A])
