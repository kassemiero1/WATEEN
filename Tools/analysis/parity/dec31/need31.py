import csv,datetime as D,numpy as np
P=lambda s:D.datetime.strptime(s,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-10800
c=[r for r in csv.DictReader(open('wh/physiological_cycles.csv'))]; k=list(c[0]); f=lambda s:next(x for x in k if s in x)
c=sorted([r for r in c if r['Wake onset']],key=lambda r:r['Wake onset'])
naps=[(P(r['Sleep onset']),P(r['Wake onset']),float(r['Asleep duration (min)'])) for r in csv.DictReader(open('wh/sleeps.csv')) if r['Nap'].lower()=='true']
v={float(l.split(',')[0]):l.strip().split(',') for l in open('trial/new.csv') if l[0].isdigit()}
F=lambda x:float(x) if x not in('null','','None') else 0
E=[];prev=None
for r in c:
    w=P(r['Wake onset']); t=next((q for q in v if abs(q-w)<5400),None); nd,db=F(r[f('Sleep need')]),F(r[f('Sleep debt')])
    if t and nd:
        x=v[t]; s0=F(prev[f('Day Strain')]) if prev else 0; a=P(prev['Wake onset']) if prev else 0
        wn=sum(m for p,q,m in naps if a<p<w); pr=next((v[q] for q in v if prev and abs(q-a)<5400),None)
        E.append((r['Wake onset'][5:10],F(x[2])-nd,F(x[8])-db,(F(pr[1]) if pr else np.nan)-s0,F(x[9])-wn,wn,nd))
        # x: need 2, debt 8, nap 9
    prev=r
for e in E: print('%s need %+.0f | debt %+.0f | strain the day before %+.1f | nap credit %+.0f (WHOOP naps %.0f) of %.0f'%e)
a=np.array([e[1:5] for e in E]); print('median',np.median(abs(a[:,0])),'without the three worst',np.sort(abs(a[:,0]))[:-3].mean().round(1))
