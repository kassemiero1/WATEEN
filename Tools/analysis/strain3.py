import io,contextlib,sys,statistics as stt,math; sys.path.insert(0,'.')
with contextlib.redirect_stdout(io.StringIO()):
    from strain2 import *
def loo(b,f0):
    dd=[];ww=[]
    for i in range(len(ALL)):
        tr=ALL[:i]+ALL[i+1:]; e,k,c=fitkc(tr,b,f0)
        s,h=ALL[i]; err=abs(k*math.log(1+T(h,b,f0)/c)-s)
        (dd if i<len(DYh) else ww).append(err)
    return stt.mean(dd),stt.mean(ww),stt.mean(dd+ww)
for b,f0 in ((1.92,0),(1.92,0.2),(1.92,0.25),(1.92,0.3),(1.92,0.35),(3.0,0.25),(3.0,0.3)):
    d,w,a=loo(b,f0); print(f'b {b} floor {f0}: held-out days {d:.2f} workouts {w:.2f} all {a:.2f}')
