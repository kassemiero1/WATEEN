from rec31f import *
print('days',day[-4:],'score',y[-4:],'n',n, 'band nights',has.sum())
new=[i for i,d in enumerate(day) if d in('12-31','01-01')]
def one(o,src):
    X0,sb,sw,win=opt(*o); k=('all',0) if win==30 else ('win',win); Zw=feats(np.c_[W[:,:3],sw],*k); Zb=feats(np.c_[X0[:,:3],sb],*k) if src=='band' else Zw
    return [round(float(sig(Zb[i]@fit(Zw[S0:i],y[S0:i],.5))),1) for i in new]
print('WHOOP recovery',y[new])
for src in('band','whoop'):
  for o in((0,0,0,30),(1,0,0,30),(1,0,0,14)): r=one(o,src); print(src,'inputs; consistency out',o[0],'usual nights',o[3],r,'miss %.1f'%np.mean(abs(np.array(r)-y[new])))
T=route(*opt(1,0,0,30)),route(*opt(1,0,0,14)),route(*opt(1,0,0,30),fw=True),route(*opt(1,0,0,14),fw=True)
print('whole set left-out 30: %.2f, 14: %.2f (n %d); earlier-only 30: %.2f, 14: %.2f (n %d)'%(abs(T[0]).mean(),abs(T[1]).mean(),len(T[0]),abs(T[2]).mean(),abs(T[3]).mean(),len(T[2])))
