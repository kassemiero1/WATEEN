from rec27 import *
c=lambda *a:np.column_stack(a); p=(perf-70)/15
G=lambda k:np.array([g(r,k) for r in R])
asl,need,debt,deep,rem,light,eff,cons,awake=[G(k) for k in('Asleep duration (min)','Sleep need (min)','Sleep debt (min)','Deep (SWS) duration (min)','REM duration (min)','Light sleep duration (min)','Sleep efficiency %','Sleep consistency %','Awake duration (min)')]
z=lambda x:(x-np.nanmean(x))/np.nanstd(x)
def b(x,w,sd=False,fl=0,a=None):
    o=np.full(n,np.nan)
    for i in range(3,n):
        P=x[max(0,i-w):i]
        if a: k=a**np.arange(len(P))[::-1]; m=(k*P).sum()/k.sum(); s=np.sqrt((k*(P-m)**2).sum()/k.sum())
        else: m=P.mean(); s=P.std(ddof=1)
        o[i]=(x[i]-m)/(max(s,fl) if sd else 1)
    return o
H=b(hrv,99,a=.9)/.17
print('--- what stands for sleep'); 
sm=dict(perf=perf,asleep=asl,share=np.minimum(1,asl/need),share15=np.minimum(1.5,asl/need),capasleep=np.minimum(asl,420),restor=deep+rem,deep=deep,rem=rem,log_asleep=np.log(asl),perfcap=np.minimum(perf,75))
for k,x in sm.items(): print('%-10s'%k,'loo %.2f'%score(c(H,z(x)),.3))
print('--- residual of HRV+perf against everything (n=22)')
X=c(H,p); ok=~np.isnan(H); q=ridge(X[ok],L[ok],.3); r=L-np.c_[np.ones(n),X]@q
idx=np.arange(n); cand=dict(night=idx,strainY=strain,rhrz=b(rhr,30),rhr=rhr,rr=rr,rrz=b(rr,30),temp=temp,tempz=b(temp,30),ox=ox,asl=asl,need=need,debt=debt,deep=deep,rem=rem,light=light,eff=eff,cons=cons,awake=awake,hrv_lin=np.exp(hrv),hrvprev=np.r_[np.nan,hrv[:-1]],recprev=np.r_[np.nan,rec[:-1]],perfprev=np.r_[np.nan,perf[:-1]],hrvsd=np.array([np.nan]*3+[hrv[max(0,i-14):i].std(ddof=1) for i in range(3,n)]),H2=H*H,p2=p*p,Hp=H*p,perf_base=b(perf,30))
o=[]
for k,x in cand.items():
    m=ok&~np.isnan(x)&~np.isnan(r); o.append((abs(np.corrcoef(x[m],r[m])[0,1]),k,np.corrcoef(x[m],r[m])[0,1],score(c(H,p,z(x)),.3)))
for a in sorted(o)[::-1][:12]: print('%s r %.2f  loo with it %.2f'%(a[1],a[2],a[3]))
print('residuals (points)',' '.join('%s:%+.0f'%(D[i],sig(L[i])-sig(L[i]-r[i])) for i in range(n) if ok[i]))
print('--- z-scored by own spread'); 
for w in(7,14,30):
  for fl in(.05,.1,.15,.2): print(w,fl,'%.2f'%score(c(b(hrv,w,True,fl),p),.3),end=' | ')
print()
for w in(14,30): print('linear hrv z',w,'%.2f'%score(c(b(np.exp(hrv),w,True,5),p),.3))
