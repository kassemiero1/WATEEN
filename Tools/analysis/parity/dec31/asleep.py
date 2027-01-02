# Can the last minutes alone tell asleep from awake? WHOOP's onset..wake is the truth. Chosen on 1-15 Dec, scored once on 16-30 Dec.
import csv,itertools,json,sys,datetime as D,numpy as np
from act import R,T,H,P,F
t0=int(T[0]//30); k=(T//30).astype(int)-t0; n=k[-1]+1
def mean(x):
    ok=~np.isnan(x); c=np.bincount(k[ok],x[ok],n); w=np.bincount(k[ok],minlength=n); return np.where(w>0,c/np.maximum(w,1),np.nan)
hr=mean(H); mv=mean(R[:,5]); mo=R[:,4]
cnt=np.stack([np.bincount(k[mo==i],minlength=n) for i in range(4)]); flag=np.where(cnt.sum(0)>0,cnt.argmax(0),-1)
have=~np.isnan(hr); t=(np.arange(n)+t0)*30.
S=[(P(r['Sleep onset']),P(r['Wake onset']),r['Nap']=='true') for r in csv.DictReader(open('wh/sleeps.csv'))]; S.sort()
truth=np.zeros(n,bool)
for a,b,_ in S: truth|=(t>=a)&(t<b)
covered=(t>=P('2026-12-02 00:00:00'))&(t<P('2026-12-30 14:40:00'))
split=P('2026-12-15 14:00:00')
# resting HR of the nights before (what the app knows), median of the last 14
N=sorted((x for x in json.load(open('trial/n.json')) if x.get('restingHR')),key=lambda x:x['outOfBed'])
ne=np.array([x['outOfBed'] for x in N]); nr=np.array([x['restingHR'] for x in N])
rest=np.array([np.median(nr[max(0,j-14):j]) if j>=3 else 62. for j in np.searchsorted(ne,t)])
def roll(x,m): # causal sum of last m
    c=np.cumsum(np.r_[0,x.astype(float)]); i=np.arange(1,n+1); return c[i]-c[np.maximum(0,i-m)]
still=np.where(flag>=0,(flag==1)|(flag==2),True)&(np.nan_to_num(mv,nan=1)<.03)&have
slp=(flag==2)&(np.nan_to_num(mv,nan=1)<.03)
def rule(x,inM,inP,outM,outP,need=.7):
    a,ha=roll(x&have,inM*2),roll(have,inM*2); b,hb=roll(x&have,outM*2),roll(have,outM*2)
    go=(ha>=need*inM*2)&(a>=inP*ha); stop=(hb>=need*outM*2)&(b<=outP*hb)
    s=np.zeros(n,bool); u=np.zeros(n,bool); cur=False; since=0
    for i in range(n):
        if have[i]: since=0
        else: since+=1
        if since>40: cur=False; u[i]=True
        elif cur and stop[i]: cur=False
        elif not cur and go[i]: cur=True
        s[i]=cur
    return s,u
def score(s,u,m):
    q=m&covered&have&~u
    fa=(s&~truth&q).sum()/120; fn=(~s&truth&q).sum()/120
    return fa,fn,q.sum()/120,(truth&q).sum()/120
early=t<split
if __name__=='__main__':
    print('asleep hours',truth[covered&have].sum()/120)
    res=[]
    for nm,base in (('still',still),('sleepflag',slp)):
        for d in (None,8,12,16,20):
            x=base if d is None else base&(hr<=rest+d)
            for inM,inP,outM,outP in itertools.product((8,12,16,20),(.8,.9,.97),(6,10,15),(.2,.35,.5)):
                s,u=rule(x,inM,inP,outM,outP); a=score(s,u,early); res.append((a[0]+a[1],nm,d,inM,inP,outM,outP,a))
    res.sort(key=lambda r:r[0])
    for r in res[:8]: print(r)
