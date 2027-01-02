import datetime as D
exec(open("vit3.py").read().split("def show(")[0])
def H(sel,e):
    w=[]
    for a in range(0,len(e)-9,10):
        j=[k for k in range(a,a+10) if sel[k]]
        if len(j)<8: continue
        r=rmssd([z for k in j for z in e[k].rr])
        if r: w.append(np.log(r))
    return np.exp(np.mean(w)) if w else np.nan
low=np.array([np.sort(h[~a])[:int(.9*(~a).sum())].mean() for h,a,*_ in Q])
import json,datetime as D
json.dump({D.datetime.fromtimestamp(d[i]['b']+10800,D.timezone.utc).strftime('%m-%d'):[float(l),float(b),float(yy)] for i,l,b,yy in zip(IY,low,base,y)},open('low.json','w'))
