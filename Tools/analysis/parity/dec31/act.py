# every WHOOP activity against what the band recorded, and Wateen's finds that WHOOP doesn't have
import csv,datetime as D,numpy as np
R=np.load('trial/raw.npy'); T=R[:,0]; H=R[:,1]; stp=R[:,2]; mv=R[:,5]
P=lambda q:D.datetime.strptime(q,'%Y-%m-%d %H:%M:%S').replace(tzinfo=D.timezone.utc).timestamp()-10800
F=lambda t:D.datetime.fromtimestamp(t+10800,D.timezone.utc).strftime('%m-%d %H:%M')
W=[(P(r['Workout start time']),P(r['Workout end time'])+1,r['Activity name'],float(r['Activity Strain']),float(r['Average HR (bpm)']),float(r['Max HR (bpm)']),r) for r in csv.DictReader(open('wh/workouts.csv'))]; W.sort()
det=[[float(x) for x in l.split(',')[1:]] for l in open('trial/new.csv') if l.startswith('W')]
def desc(a,b):
    i,j=np.searchsorted(T,[a,b]); h=H[i:j]; h=h[~np.isnan(h)]
    if len(h)<60: return 'no band data'
    s=stp[i:j]; s=s[~np.isnan(s)]; m=mv[i:j]; k=len(h)//60; q=h[:k*60].reshape(k,60).mean(1)
    return 'cov %.2f avg %5.1f max %3d min-min %3d first %3d last %3d steps/min %4.0f move %.3f'%(len(h)/(b-a),h.mean(),h.max(),q.min(),q[0],q[-1],np.diff(s).clip(0,10).sum()/(b-a)*60,np.nanmean(m))
if __name__=='__main__':
    for a,b,nm,s,av,mx,r in W:
        hit=[d for d in det if min(b,d[1])-max(a,d[0])>.3*min(b-a,d[1]-d[0])]
        print(F(a),'%3.0f min %-12s strain %4.1f'%((b-a)/60,nm[:12],s),desc(a,b),'| found' if hit else '| MISSED',[(F(d[0])[6:],F(d[1])[6:],d[2]) for d in hit])
    print('EXTRA')
    for d in det:
        if not any(min(b,d[1])-max(a,d[0])>.3*min(b-a,d[1]-d[0]) for a,b,*_ in W): print(F(d[0]),'%3.0f min strain %.1f'%((d[1]-d[0])/60,d[2]),desc(d[0],d[1]))
