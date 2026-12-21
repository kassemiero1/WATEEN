import sys; sys.path.insert(0,'.')
from stage import *
E=epochs(); S,C=whoop()
def run(P=None, verbose=False):
    errs=[]
    for s in S:
        if s['nap'] or s['on']<E[0]['t']: continue
        night=[e for e in E if s['on']<=e['t']<s['off']]
        if len(night)<300: continue
        day=[e for e in E if s['on']-6*3600<=e['t']<s['off']]
        med=pct([e['bpm'] for e in day if e['bpm']],50)
        st=stage(night,med,P)
        m=[st.count(k)/2 for k in range(4)]
        w=[s['awake'],s['light'],s['deep'],s['rem']]
        errs.append([a-b for a,b in zip(m,w)])
        if verbose: print(dt.datetime.fromtimestamp(s['on'],TZ).strftime('%m-%d'),'W/L/D/R wateen',[round(v) for v in m],'whoop',[round(v) for v in w])
    import statistics as stt
    mae=[stt.mean(abs(e[k]) for e in errs) for k in range(4)]; bias=[stt.mean(e[k] for e in errs) for k in range(4)]
    return mae,bias,len(errs)
if __name__=='__main__':
    mae,bias,n=run(verbose=True); print('n',n,'MAE W/L/D/R',[round(v,1) for v in mae],'bias',[round(v,1) for v in bias])
