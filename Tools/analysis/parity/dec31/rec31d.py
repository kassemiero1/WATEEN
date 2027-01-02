from rec31b import *
share=np.minimum(1.1,X['asleep']/X['need'])*100; hrs=X['asleep']/60
print('sleep score vs share slept: r %.2f'%np.corrcoef(sp,share)[0,1])
cons=np.where(np.isnan(X['cons']),np.nanmean(X['cons']),X['cons'])
S_={'sleep score (today)':sp,'share of need slept':share,'share, at most 100':np.minimum(100,share),'hours asleep':hrs/8*100,'score less 0.19 consistency':sp-.19*(cons-60),'score less 0.35 consistency':sp-.35*(cons-60),'share x efficiency':share*X['eff']/95,'restorative hours':(X['deep']+X['rem'])/2.7,'asleep / 8 h base need':np.minimum(100,X['asleep']/482*100)}
def run(s,X0,kind,l,I=None):
    Z=feats(X0,*kind); v=(s-np.mean(s))/np.std(s)*np.std((sp-70)/15); Z=Z.copy(); Z[:,4]=v; return ev(Z,l,I)
I=np.arange(S0,n)
if __name__=='__main__':
  for nm,X0 in(('WHOOP signals',W),('band signals',np.c_[O[:,:3],W[:,3]])):
    for kind in(('all',0),('win',14)):
        b=run(sp,X0,kind,.5)
        for k,s in S_.items():
            e=run(s,X0,kind,.5); d=abs(b[0])-abs(e[0]); d2=abs(b[1])-abs(e[1])
            print('%-14s %-4s %-28s left-out %.2f earlier-only %.2f worst %4.1f gain %+.2f+-%.2f / %+.2f+-%.2f better %d worse %d'%(nm,kind[0],k,abs(e[0]).mean(),abs(e[1]).mean(),abs(e[0]).max(),d.mean(),1.96*d.std(ddof=1)/len(d)**.5,d2.mean(),1.96*d2.std(ddof=1)/len(d2)**.5,(d>.3).sum(),(d<-.3).sum()))
        print()
