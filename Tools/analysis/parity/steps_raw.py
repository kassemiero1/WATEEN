import os
import numpy as np,datetime as D,csv
S=os.environ['DATA']+'/'
f=lambda x:float(x) if x else np.nan
R=np.array([[f(x) for x in l.rstrip('\n').split(',')] for l in open(S+'trial/raw.csv')]); np.save(S+'trial/raw.npy',R)
t,h,s,a,m,g,k,n=R.T
print('records',len(t),'with steps %.3f'%np.mean(~np.isnan(s)),'activity values',np.unique(a[~np.isnan(a)])[:12],'motion',np.unique(m[~np.isnan(m)],return_counts=True))
i=np.where(~np.isnan(s))[0]; d=np.diff(s[i]); dt=np.diff(t[i]); print('step jumps',np.unique(d[(d>0)&(d<60)],return_counts=True)); print('drops',[(int(x),int(y),int(z)) for x,y,z in zip(s[i][:-1][d<0],s[i][1:][d<0],dt[d<0])][:25])
def capped(cap,per=True):
    tot={}; last=None; lt=None; lc=None
    for q in i:
        v=s[q]; T=t[q]
        if last is not None:
            r=v-last
            if r<0: r=v+65536-last if last>60000 and v<5536 else v
            if r>0:
                gap=T-lt; since=min(gap,7200) if gap>60 else min(60,max(1,T-(lc or lt))); y=min(r,int(cap*since)); day=D.datetime.fromtimestamp(T+int(os.environ['ZONE_SECONDS']),D.timezone.utc).strftime('%m-%d'); A=tot.setdefault(day,[0,0,0]); A[0]+=y; A[1]+=r; A[2]+=r-y if gap>60 else 0; lc=T
        else: lc=T
        last=v; lt=T
    return tot
c=capped(4); 
for d_,v in c.items():
    q=np.array([D.datetime.fromtimestamp(x+int(os.environ['ZONE_SECONDS']),D.timezone.utc).strftime('%m-%d') for x in t[::600]])==d_; print(d_,'kept %d raw rise %d'%(v[0],v[1]),'band seconds on file %.0f %%'%(100*q.sum()*600/86400))
