# Do band signals tell anything about a night's deep/REM beyond total sleep? Leave one night out, and early nights -> late nights.
import os
import csv,numpy as np,datetime as D
S=os.environ['DATA']+'/'; Z=int(os.environ['ZONE_SECONDS'])
P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-Z
R=np.load(S+'trial/raw.npy'); T=R[:,0]; X=[];Y=[];A=[]
for x in sorted(csv.DictReader(open(S+'wh/sleeps.csv')),key=lambda x:x['Sleep onset']):
    a,b=P(x['Sleep onset']),P(x['Wake onset']); q=R[(T>=a)&(T<b)]
    if len(q)<.9*(b-a) or float(x['Asleep duration (min)'])<60: continue
    k=(q[:,0]//30).astype(int); u,i=np.unique(k,return_index=True); h=np.add.reduceat(np.nan_to_num(q[:,1],nan=np.nanmean(q[:,1])),i)/np.diff(np.append(i,len(k)))
    s=np.convolve(h,np.ones(11)/11,'valid'); sw=np.array([h[j:j+11].std() for j in range(len(h)-10)]); med=np.median(h)
    mv=np.add.reduceat(np.nan_to_num(q[:,5]),i)/np.diff(np.append(i,len(k)))
    X.append([(sw<1.5).mean(),sw.mean(),(s<med-2).mean(),np.percentile(h,90)-np.percentile(h,10),(mv>.03).mean(),s.min()-med])
    A.append(float(x['Asleep duration (min)'])); Y.append([float(x['Deep (SWS) duration (min)']),float(x['REM duration (min)'])])
X=np.array(X);A=np.array(A);Y=np.array(Y); n=len(A); print('sleeps (nights and naps)',n)
def fit(M,y,l): 
    m,s=M.mean(0),M.std(0)+1e-9; Q=(M-m)/s; c=np.linalg.solve(Q.T@Q+l*np.eye(Q.shape[1]),Q.T@(y-y.mean())); return lambda N:(N-m)/s@c+y.mean()
for j,nm in enumerate(('Deep','REM')):
    y=Y[:,j]; line=np.array([fit(np.delete(A[:,None],i,0),np.delete(y,i),1e-6)(A[i:i+1,None])[0] for i in range(n)])
    M=np.c_[A,X*A[:,None]]; sig=np.array([fit(np.delete(M,i,0),np.delete(y,i),3)(M[i:i+1])[0] for i in range(n)])
    c=n*2//3; l2=fit(A[:c,None],y[:c],1e-6)(A[c:,None]); s2=fit(M[:c],y[:c],3)(M[c:])
    d=abs(line-y)-abs(sig-y); g=np.random.default_rng(0); b=[d[g.integers(0,n,n)].mean() for _ in range(4000)]
    print(nm,'left out: line %.1f, with signals %.1f, gain %.1f (95%% %.1f..%.1f) | earlier->later %d nights: line %.1f, signals %.1f'%(abs(line-y).mean(),abs(sig-y).mean(),d.mean(),*np.percentile(b,[2.5,97.5]),n-c,abs(l2-y[c:]).mean(),abs(s2-y[c:]).mean()))
