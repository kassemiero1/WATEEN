import csv,numpy as np,datetime as D
exec(open('holes2.py').read().split("t=np.array(t)")[0])
st=[];last=0
for l in open('trial/raw.csv'):
    v=l.split(',')[2]; last=int(v) if v else last; st.append(last)
t=np.array(t);m=np.array(m);st=np.array(st); lo=t[0]//60; n=t[-1]//60-lo+1
c=np.bincount(t//60-lo,minlength=n); s=np.bincount(t//60-lo,weights=m,minlength=n); fl=np.where(c>=30,s/np.maximum(c,1)>.5,False)
d=np.diff(st,prepend=st[0]); d=np.where(d<0,0,np.minimum(d,240)); cst=np.r_[0,np.cumsum(np.bincount(t//60-lo,weights=d,minlength=n))]
wa=np.zeros(n,bool)
for a,b,_ in W: wa[max(0,int(a//60-lo)):max(0,int(b//60-lo))]=1
cs=np.r_[0,np.cumsum(wa)]; f2=fl[:-1]&fl[1:]
for lim in (1e9,100,50,30,10):
  o=[]
  for g in (30,60,120,180,240,300,360,480):
    i=np.arange(2,n-g-2); i=i[f2[i-1]&f2[i+g]&(cst[i+g]-cst[i]<=lim)]; sh=(cs[i+g]-cs[i])/g; o.append('%d: %.3f bad %.1f%% n%d'%(g,sh.mean(),100*(sh<.8).mean(),len(i)))
  print('steps up to',lim,' | '.join(o))
i=np.searchsorted(t,D.datetime(2026,12,28,8,3,tzinfo=D.timezone.utc).timestamp()); 
k=np.where(np.diff(t)>10000)[0]; print([(D.datetime.fromtimestamp(t[x]+Z,D.timezone.utc).strftime('%d %H:%M'),st[x+1]-st[x]) for x in k])
