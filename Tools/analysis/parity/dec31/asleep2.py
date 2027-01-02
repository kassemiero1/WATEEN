from asleep import *
# locked before looking at the second half: still, heart rate within 20 of the usual resting rate, 12 min 80% to fall asleep, 10 min 50% to wake
x=still&(hr<=rest+20); s,u=rule(x,12,.8,10,.5)
for nm,m in (('chosen on',early),('held out',~early)):
    fa,fn,tot,sl=score(s,u,m); print(nm,'hours %.0f asleep %.0f | says asleep while awake %.1f h, awake while asleep %.1f h, right %.1f%%'%(tot,sl,fa,fn,100*(1-(fa+fn)/tot)))
    on=[];off=[];miss=[]
    for a,b,nap in S:
        i,j=np.searchsorted(t,[a,b]); 
        if not(i<n and j<n) or not (m[i] and covered[i]) or have[i:j].mean()<.8: continue
        y=s[i:j]
        if not y.any(): miss.append(F(a)); continue
        on.append(np.argmax(y)/2); e=j+(np.argmax(~s[j:j+400])); off.append((e-j)/2 if s[j-1] else -(np.argmax(s[:j][::-1]))/2)
    print('  sleeps',len(on),'never seen',miss,'| noticed after min: median %.0f worst %.0f | wake noticed after: median %.0f worst %.0f'%(np.median(on),max(on),np.median(off),max(off)))
    d=np.flatnonzero(np.diff(s.astype(int))==1)+1; ep=[]
    for i in d:
        if not m[i] or not covered[i]: continue
        j=i+np.argmax(~s[i:]); 
        if not truth[i:j].any(): ep.append((F(t[i]),(j-i)//2))
    print('  false spells',ep)
