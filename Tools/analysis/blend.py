import io,contextlib,sys,statistics as stt; sys.path.insert(0,'.')
from full import *
E=epochs(); S,C=whoop()
R=[]
for s in S:
    if s['nap'] or s['on']<E[0]['t']+3600: continue
    e=[x for x in E if s['on']-8*3600<=x['t']<s['off']+2*3600]
    r=analyze(e)
    if not r or abs(r['inbed']-s['on'])>3*3600: continue
    st=r['st']; on=0
    for i in range(len(st)):
        if all(v for v in st[i:i+20]): on=i; break
    st=st[max(0,on-10):]
    A=sum(1 for v in st if v)/2
    R.append(dict(s=s,A=A,deep=st.count(2)/2,rem=st.count(3)/2,light=st.count(1)/2,st=st,r=r))
def fit(xs,ys):
    mx,my=stt.mean(xs),stt.mean(ys); b=sum((x-mx)*(y-my) for x,y in zip(xs,ys))/sum((x-mx)**2 for x in xs); return my-b*mx,b
print('nights',len(R))
for k in ('deep','rem','light'):
    print(k,'current MAE',round(stt.mean(abs(o[k]-o['s'][k]) for o in R),1))
    for w in (0,0.25,0.5,0.75):
        e=[]
        for i,o in enumerate(R):
            tr=[t for j,t in enumerate(R) if j!=i]
            # regression trained on WHOOP's own asleep->stage (all WHOOP nights except this one), applied to Wateen's asleep
            a,b=fit([t['s']['asleep'] for t in tr],[t['s'][k] for t in tr])
            reg=a+b*o['A']
            # signal deviation: wateen's share vs its usual share
            e.append(abs((1-w)*reg+w*o[k]-o['s'][k]))
        print('   blend w',w,'held-out MAE',round(stt.mean(e),1))
print('--- combos, light = asleep - deep - rem')
for wd in (0,0.25,0.5):
    for wr in (0,0.25):
        ed=[];er=[];el=[]
        for i,o in enumerate(R):
            tr=[t for j,t in enumerate(R) if j!=i]
            ad,bd=fit([t['s']['asleep'] for t in tr],[t['s']['deep'] for t in tr]); ar,br=fit([t['s']['asleep'] for t in tr],[t['s']['rem'] for t in tr])
            d=(1-wd)*(ad+bd*o['A'])+wd*o['deep']; r=(1-wr)*(ar+br*o['A'])+wr*o['rem']; l=o['A']-d-r
            ed.append(abs(d-o['s']['deep'])); er.append(abs(r-o['s']['rem'])); el.append(abs(l-o['s']['light']))
        print(f'deep w {wd} rem w {wr}: deep {stt.mean(ed):.1f} rem {stt.mean(er):.1f} light {stt.mean(el):.1f} total {stt.mean(ed)+stt.mean(er)+stt.mean(el):.1f}')
print('current total', round(sum(stt.mean(abs(o[k]-o['s'][k]) for o in R) for k in ('deep','rem','light')),1))
a,b=fit([o['s']['asleep'] for o in R],[o['s']['deep'] for o in R]); print('deep fit all',a,b)
a,b=fit([o['s']['asleep'] for o in R],[o['s']['rem'] for o in R]); print('rem fit all',a,b)
