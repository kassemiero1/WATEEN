import pickle,numpy as np,warnings; warnings.filterwarnings('ignore')
import sleepecg,datetime as D
from sleepecg import load_classifier,stage
from sleepecg.io.sleep_readers import SleepRecord
d=pickle.load(open('d.pkl','rb'))
def beats(x,a,b):
    t=[]; last=None
    for s in sorted(x['rr']):
        if not a<=s<b: continue
        for g in x['rr'][s]:
            if last is None or s-last>4: last=float(s)
            else:
                n=last+g/1000
                last = n if abs(n-s)<3 else float(s)
            t.append(last)
    t=np.unique(np.array(t)); return t[np.r_[True,np.diff(t)>.25]]
res={}
for name in('wrn-gru-mesa','wrn-gru-mesa-weighted','ws-gru-mesa'):
    c=load_classifier(name,'SleepECG'); print(name,c.stages_mode,c.feature_extraction_params if name.startswith('ws') else '')
    for i,x in enumerate(d):
        if x['cov']<.9: continue
        a,b=x['a'],x['b']; t=beats(x,a-1800,b+600); o=t-a
        r=SleepRecord(sleep_stage_duration=30,heartbeat_times=t-(a-1800),recording_start_time=D.datetime.fromtimestamp(a-1800+10800,D.timezone.utc).time(),subject_data=None)
        p=stage(c,r,return_mode='prob'); res[name,i]=p[60:60+int((b-a)//30)]
pickle.dump(res,open('ecg.pkl','wb'))
