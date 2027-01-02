import csv,sys,numpy as np
np.set_printoptions(linewidth=200,suppress=True,precision=2)
C=sorted((c for c in csv.DictReader(open('wh/physiological_cycles.csv')) if c['Recovery score %']),key=lambda c:c['Wake onset'])
A=sorted(csv.DictReader(open('wh/physiological_cycles.csv')),key=lambda c:c['Cycle start time'])
f=lambda k:np.array([float(c[k]) if c[k] else np.nan for c in C]); y=f('Recovery score %');day=[c['Wake onset'][5:10] for c in C]; n=len(y)
hrv,rhr,br,sp=f('Heart rate variability (ms)'),f('Resting heart rate (bpm)'),f('Respiratory rate (rpm)'),f('Sleep performance %')
st={c['Cycle start time']:float(c['Day Strain'] or 'nan') for c in A}; ks=[c['Cycle start time'] for c in A]
prev=np.array([st[ks[ks.index(c['Cycle start time'])-1]] if ks.index(c['Cycle start time']) else np.nan for c in C])
X=dict(lnhrv=np.log(hrv),rhr=rhr,br=br,sp=sp,temp=f('Skin temp (celsius)'),o2=f('Blood oxygen %'),asleep=f('Asleep duration (min)'),deep=f('Deep (SWS) duration (min)'),rem=f('REM duration (min)'),light=f('Light sleep duration (min)'),eff=f('Sleep efficiency %'),cons=f('Sleep consistency %'),debt=f('Sleep debt (min)'),need=f('Sleep need (min)'),prev=prev,awake=f('Awake duration (min)'),t=np.arange(n)*1.)
L=np.log(np.clip(y,1,99)/(100-np.clip(y,1,99))); sig=lambda v:100/(1+np.exp(-v))
if __name__=='__main__':
    for i in range(n): print(day[i],int(y[i]),'hrv',int(hrv[i]),'rhr',int(rhr[i]),'br',br[i],'sp',int(sp[i]),'temp',X['temp'][i],'o2',X['o2'][i],'asleep',int(X['asleep'][i]),'prev',prev[i])
    print('\nrank correlation with recovery'); r=lambda v:np.argsort(np.argsort(v))
    for k,v in X.items():
        m=~np.isnan(v); print('%-7s %+.2f'%(k,np.corrcoef(r(v[m]),r(y[m]))[0,1]))
    # how much noise-free structure: fit all-in linear on logit and look at leftovers
    Z=np.c_[np.ones(n),X['lnhrv'],rhr,br,sp]; Z[:,1:]=(Z[:,1:]-Z[:,1:].mean(0))/Z[:,1:].std(0)
    c=np.linalg.lstsq(Z,L,rcond=None)[0]; e=L-Z@c; print('line on logit',c,'miss %.2f'%abs(sig(Z@c)-y).mean())
    for k,v in X.items():
        m=~np.isnan(v); print('  leftover vs %-7s %+.2f'%(k,np.corrcoef(v[m],e[m])[0,1]))
