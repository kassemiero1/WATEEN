from rec31d import *
g=np.random.default_rng(5); I=np.arange(S0,n)
D_cons={r['time'][5:10]:float(r['wateen']) for r in csv.DictReader(open('im/det_new.csv')) if r['metric']=='Sleep consistency'}
co=np.array([D_cons.get(d,c) for d,c in zip(day,cons)])      # the band's own consistency, WHOOP's where a night is missing
def shipped(X0,s,I=I,fw=False,win=30,W4=(.3,.3,.3,.5)):
    """Wateen's formula as it is: weights fixed, only the middle learned, from other (or earlier) mornings"""
    z=np.full(n,np.nan)
    for i in range(3,n):
        h=X0[max(0,i-win):i,:3]; q=[(X0[i,j]-h[:,j].mean())/max(h[:,j].std(ddof=1),FL[j]) for j in range(3)]; z[i]=W4[0]*q[0]-W4[1]*q[1]-W4[2]*q[2]+W4[3]*(s[i]-70)/15
    G=np.linspace(-1,1.7,136); P=sig(G[:,None]+.9*z[None,I]); A=abs(P-y[I])
    out=[]
    for k,i in enumerate(I):
        m=(I<i) if fw else (I!=i)
        if m.sum()<8: continue
        a=A[:,m].mean(1); out.append(P[int(np.median(np.nonzero(a<=a.min()+1e-9)[0])),k]-y[i])
    return np.array(out)
def show(nm,b,e,extra=''):
    d=abs(b)-abs(e); ci=np.percentile(d[g.integers(0,len(d),(4000,len(d)))].mean(1),[2.5,97.5]); print('%-46s %.2f -> %.2f  gain %+.2f (%.2f..%.2f) worst %.0f -> %.0f, within 5: %d -> %d of %d %s'%(nm,abs(b).mean(),abs(e).mean(),d.mean(),*ci,abs(b).max(),abs(e).max(),(abs(b)<=5.5).sum(),(abs(e)<=5.5).sum(),len(d),extra))
if __name__=='__main__':
    B4=O[:,3]
    for nm,X0,s0,c0 in(('WHOOP inputs',W,sp,cons),('band inputs',O,B4,co)):
        for fw in(False,True):
            b=shipped(X0,s0,fw=fw); e=shipped(X0,s0-.19*(c0-60),fw=fw); show(nm+(', earlier only' if fw else ', left-out'),b,e)
            nul=np.array([abs(b).mean()-abs(shipped(X0,s0-.19*(c0[g.permutation(n)]-60),fw=fw)).mean() for _ in range(1000)]); print('     shuffled consistency does as well: %.1f %% of 1000'%(100*(nul>=abs(b).mean()-abs(e).mean()).mean()))
        b=shipped(X0,s0); e=shipped(X0,s0-.19*(c0-60)); d=abs(b)-abs(e); o=np.argsort(-d); print('     gain per morning',{day[I[i]]:round(d[i],1) for i in o}); print('     without its 3 best mornings %+.2f, without its 5 best %+.2f, without 3 worst %+.2f'%(np.delete(d,o[:3]).mean(),np.delete(d,o[:5]).mean(),np.delete(d,o[-3:]).mean()))
        h=len(I)//2; print('     first half %+.2f second half %+.2f'%(d[:h].mean(),d[h:].mean()))
        for w in(0,.05,.1,.15,.19,.25,.3,.4,.5): print('     consistency taken out x%.2f: left-out %.2f earlier-only %.2f'%(w,abs(shipped(X0,s0-w*(c0-60))).mean(),abs(shipped(X0,s0-w*(c0-60),fw=True)).mean()))
        for k,v,w in(('efficiency',X['eff'],.37),('minus efficiency',-X['eff'],.37),('need',X['need']/6,.19),('awake',X['awake'],.19),('yesterday strain',np.nan_to_num(prev,nan=12)*8,.19)): show('  control: taking out '+k,b,shipped(X0,s0-w*(v-v.mean())))
        for win in(7,10,14,21,30): print('     usual over %d nights: today %.2f / %.2f, consistency out %.2f / %.2f'%(win,abs(shipped(X0,s0,win=win)).mean(),abs(shipped(X0,s0,win=win,fw=True)).mean(),abs(shipped(X0,s0-.19*(c0-60),win=win)).mean(),abs(shipped(X0,s0-.19*(c0-60),win=win,fw=True)).mean()))
