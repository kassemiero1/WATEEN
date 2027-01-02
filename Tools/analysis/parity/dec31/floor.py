import csv,statistics as st,math,json,datetime as D
R=list(csv.DictReader(open('im/det_new.csv'))); 
print('%-30s %4s %8s %8s | to 27 Dec n miss | 28 Dec on n miss lean worst'%('metric','n','miss','guess'))
for m in dict.fromkeys(r['metric'] for r in R):
    x=[r for r in R if r['metric']==m]; w=[float(r['whoop']) for r in x]; e=[float(r['difference']) for r in x]
    g=[abs(st.median(w[:i]+w[i+1:])-w[i]) for i in range(len(w))] if len(w)>2 else [0]
    a=[v for v,r in zip(e,x) if r['time']<'2026-12-28']; b=[v for v,r in zip(e,x) if r['time']>='2026-12-28']
    f=lambda q:'%2d %7.2f'%(len(q),st.mean(map(abs,q))) if q else '-'
    print('%-30s %4d %8.2f %8.2f | %s | %s %s'%(m,len(x),st.mean(map(abs,e)),st.mean(g),f(a),f(b),'%+.2f %.2f'%(st.mean(b),max(map(abs,b))) if b else ''))
T=lambda s:D.datetime.strptime(s,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-10800
N=json.load(open('trial/n.json')); o=[]
for r in csv.DictReader(open('wh/physiological_cycles.csv')):
    if not r['Wake onset']: continue
    n=next((n for n in N if n.get('source')!='whoop' and min(n['outOfBed'],T(r['Wake onset']))-max(n['inBed'],T(r['Sleep onset']))>3600),None)
    if n and n.get('oxygen') and r['Blood oxygen %']: o.append((r['Wake onset'][:10],n['oxygen']-float(r['Blood oxygen %'])))
e=[v for _,v in o]; print('oxygen saved by the app',len(e),'miss %.2f lean %+.2f rmse %.2f worst %.2f'%(st.mean(map(abs,e)),st.mean(e),math.sqrt(st.mean(v*v for v in e)),max(map(abs,e))),[(d,round(v,2)) for d,v in o[-4:]])
d={D.datetime.fromtimestamp(x['day']+10800,D.timezone.utc).strftime('%m-%d'):x for x in json.load(open('trial/d.json'))}
s=[];k=[];q=[]
for r in csv.DictReader(open('wh/physiological_cycles.csv')):
    if not r['Wake onset']: continue
    x=d.get(r['Wake onset'][5:10]); 
    if not x or x.get('source')=='whoop': continue
    if x['recovery'] is not None: s.append(x['recovery']-float(r['Recovery score %']))
    if x['strain'] is not None and r['Day Strain']: k.append(x['strain']-float(r['Day Strain']))
print('what the phone had saved: recovery n %d miss %.2f, strain n %d miss %.2f'%(len(s),st.mean(map(abs,s)),len(k),st.mean(map(abs,k))))
