"""Formulas frozen on nights to 24 Dec 2026, then scored once on 25-27 Dec (WHOOP's own inputs)."""
import csv,numpy as np
S=__import__('os').environ['WATEEN_DATA']+'/wh/'
g=lambda r,k: float(r[k]) if r[k] else np.nan
C=sorted(csv.DictReader(open(S+'physiological_cycles.csv')),key=lambda r:r['Cycle start time']); SL=list(csv.DictReader(open(S+'sleeps.csv')))
N=[r for r in C if r['Recovery score %']]
hrv=[np.log(g(r,'Heart rate variability (ms)')) for r in N]; rhr=[g(r,'Resting heart rate (bpm)') for r in N]; rr=[g(r,'Respiratory rate (rpm)') for r in N]
sig=lambda x:100/(1+np.exp(-x)); m=np.log(70); EW=[]
for v in hrv: EW.append(v-m); m+=.2*(v-m)
f=lambda s:9.57*s**-.28*np.exp(.156*s)
def z(x,i,fl): P=np.array(x[max(0,i-30):i]); return (x[i]-P.mean())/max(P.std(ddof=1),fl)
res=[]
for i in range(len(N)-3,len(N)):
    r=N[i]; q=N[i-1]; k=C.index(r); st=g(C[k-1],'Day Strain'); prevC=C[k-1]['Cycle start time']
    naps=sum(g(s,'Asleep duration (min)') for s in SL if s['Nap']=='true' and s['Cycle start time']==prevC)
    short=max(0,g(q,'Sleep need (min)')-g(q,'Asleep duration (min)')); share=g(q,'Asleep duration (min)')/g(q,'Sleep need (min)')
    debt=min(127,short*(9/14 if share>.57 else .5)); need=453.63+18.21+f(st)+debt-naps
    debt0=min(127,.8*short); need0=471.8+11.4+.967*np.exp(.2486*st)+debt0-naps
    a=g(r,'Asleep duration (min)'); cns=g(r,'Sleep consistency %'); eff=g(r,'Sleep efficiency %')
    pf=lambda nd:78.826/(1+np.exp(-8.022*(min(1,a/nd)-.413)))+.153*(cns-40)
    pf0=lambda nd:71/(1+np.exp(-8.35*(min(1,a/nd)-.449)))+.19*cns+.37*eff-33.8
    W=g(r,'Sleep need (min)'); wp=g(r,'Sleep performance %'); wr=g(r,'Recovery score %')
    new=lambda p:sig(.66+.61*6*EW[i]+.59*(p-70)/15); old=lambda p:sig(.35+.9*(.3*z(hrv,i,.15)-.3*z(rhr,i,2)+.5*(p-70)/15-.3*z(rr,i,.3)))
    row=[r['Cycle start time'][5:10],W,need0,need,wp,pf0(W),pf(W),wr,old(wp),new(wp),old(pf0(need0)),new(pf(need))]; res.append(row)
    print(row[0],'need W %d old %d new %d | sleep W %d old %.0f new %.0f | recovery W %d old %.0f new %.0f | chained old %.0f new %.0f'%tuple(row[1:]),'| strain',st,'naps',naps,'debt W',g(r,'Sleep debt (min)'),'new',round(debt),'old',round(debt0),'hrv',r['Heart rate variability (ms)'])
A=np.array([r[1:] for r in res])
print('average miss  need old %.1f new %.1f | sleep old %.1f new %.1f | recovery old %.1f new %.1f | chained old %.1f new %.1f'%tuple(abs(A[:,a]-A[:,b]).mean() for a,b in ((1,0),(2,0),(4,3),(5,3),(7,6),(8,6),(9,6),(10,6))))
