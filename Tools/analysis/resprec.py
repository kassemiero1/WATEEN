import io,contextlib,sys,json,math,statistics as s,datetime as dt; sys.path.insert(0,"s20")
with contextlib.redirect_stdout(io.StringIO()):
    from respg import est, out
    import ideas
REF=978307200
N=ideas.N
newr={}
for o in out:
    t0=o['night'][0]['t']; v=est(o['night'],o['st'],half=2,thr=3)
    j=min(range(len(N)),key=lambda j:abs(N[j]['inBed']+REF-t0))
    if abs(N[j]['inBed']+REF-t0)<4*3600: newr[j]=v
print('matched',len(newr),'of',len(out))
orig=[x['respiratoryRate'] for x in N]
for j,x in enumerate(N):
    d=(ideas.ref+dt.timedelta(seconds=x['outOfBed'])).astimezone(ideas.TZ).strftime('%m-%d')
    w=ideas.W.get('2026-'+d)
    print(d,'old',round(orig[j],2),'new',round(newr[j],2) if j in newr else '(kept)','WHOOP',w['Respiratory rate (rpm)'] if w else '-')
R0=ideas.feats('band')
for j,v in newr.items(): N[j]['respiratoryRate']=v
R1=ideas.feats('band')
for nm,R in (('old breathing',R0),('new breathing',R1)):
    print(nm,'avg miss',round(ideas.mae(R),2),' per day',[ (r['d'][5:],int(r['rec']),ideas.cur(ideas.blend(r))) for r in R if r['d']>='2026-12-16'])
print('--- with each method shifted onto WHOOP level (one fixed number)')
for nm,vals,sh in (('old +0.35',{j:orig[j] for j in newr},0.35),('new -0.52',newr,-0.52)):
    for j in range(len(N)): N[j]['respiratoryRate']=orig[j]
    for j,v in vals.items(): N[j]['respiratoryRate']=v+sh
    R=ideas.feats('band')
    print(nm,'avg miss',round(ideas.mae(R),2),[ (r['d'][5:],int(r['rec']),ideas.cur(ideas.blend(r))) for r in R if r['d']>='2026-12-16'])
for j in range(len(N)): N[j]['respiratoryRate']=orig[j]
R=ideas.feats('bandRESPwhoop'); print('WHOOP breathing (ceiling)',round(ideas.mae(R),2))
