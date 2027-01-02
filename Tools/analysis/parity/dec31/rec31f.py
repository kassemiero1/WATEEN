from rec31e import *
import json
lo=json.load(open('im/low.json')); ok=has.copy(); ok[:S0]=False; I=np.arange(S0,n); T_=np.nonzero(ok)[0]
B=O.copy(); B90=O.copy()
for i,t in enumerate(day):
    if t in lo: B90[i,1]=lo[t][0]
def route(Xb,sb,sw,win,fw=False,l=.5):
    """learn on WHOOP's inputs from the other (earlier) mornings, score the band's morning"""
    k=('all',0) if win==30 else ('win',win); Zw=feats(np.c_[W[:,:3],sw],*k); Zb=feats(np.c_[Xb[:,:3],sb],*k); out=[]
    for i in T_:
        J=I[I<i] if fw else np.setdiff1d(I,[i])
        if len(J)<8: continue
        out.append(sig(Zb[i]@fit(Zw[J],y[J],l))-y[i])
    return np.array(out)
def opt(cons_out,rhr90,score1,win):
    sb=O[:,3].copy(); sw=sp.copy(); X0=B90 if rhr90 else B
    if score1: sb=sb-1.1
    if cons_out: sb=sb-.19*(co-60); sw=sw-.19*(cons-60)
    return X0,sb,sw,win
if __name__=='__main__':
    b,bf=route(*opt(0,0,0,30)),route(*opt(0,0,0,30),fw=True); print('mornings',len(b),len(bf))
    for a in itertools.product((0,1),(0,1),(0,1),(30,14)):
        e,ef=route(*opt(*a)),route(*opt(*a),fw=True); print('consistency out %d  resting 90%% %d  score -1.1 %d  usual %d nights | left-out %.2f worst %.0f | earlier only %.2f'%(*a,abs(e).mean(),abs(e).max(),abs(ef).mean()))
    show('all: cons, rest, score',b,route(*opt(1,1,1,30))); show('   earlier only',bf,route(*opt(1,1,1,30),fw=True))
    show('cons+rest, 14 nights',b,route(*opt(1,1,0,14))); show('   earlier only',bf,route(*opt(1,1,0,14),fw=True))
    for j,m in enumerate(('HRV','RHR','breathing','sleep score')):
        X0,sb,sw,w=opt(1,1,0,14); X0=X0.copy(); 
        if j<3: X0[:,j]=W[:,j]
        else: sb=sw
        print('   with WHOOP\'s own',m,'%.2f'%abs(route(X0,sb,sw,w)).mean())
