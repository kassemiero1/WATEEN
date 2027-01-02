import json,sys
N={0:'AWAKE',1:'LIGHT',2:'DEEP',3:'REM'}; E=978307200
def fix(o):
    if isinstance(o,list): return [fix(x) for x in o]
    if isinstance(o,dict):
        r={}
        for k,v in o.items():
            if k=='minutes' and isinstance(v,list): v={N[v[i]]:v[i+1] for i in range(0,len(v),2)}
            elif k=='stages' and v and isinstance(v[0],int): v=[N[x] for x in v]
            elif isinstance(v,(int,float)) and 7e8<v<9e8: v=v+E
            else: v=fix(v)
            r[k]=v
        return r
    return o
for a in ('nights','days','whoop-import'):
    b={'nights':'n','days':'d','whoop-import':'w_bk'}[a]
    json.dump(fix(json.load(open(f'bk/band/{a}.json'))),open(f'trial/{b}.json','w'))
for f,keys in (('d',('recovery','strain','kcal','steps')),('n',('rmssd','restingHR','respiratoryRate','skinTemp'))):
    x=json.load(open(f'trial/{f}.json'))
    for r in x:
        for k in keys: r.setdefault(k,None)
    json.dump(x,open(f'trial/{f}.json','w'))
